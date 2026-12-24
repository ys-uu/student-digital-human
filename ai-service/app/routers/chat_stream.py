# -*- coding: utf-8 -*-
"""SSE 流式对话端点（规范 17.5.1）。

路径：POST /api/v1/ai/chat/sessions/{session_id}/stream
说明：会话由 Java 的 6.1 创建；本服务只负责流式生成 + 落库回调。

校验顺序刻意设计为「参数 → 鉴权 → 业务」：
FastAPI 会把 Depends 与 Body 一起解析，若把鉴权写成 Depends，
参数错误会先被鉴权拦截（表现为 503/401 而不是 422），排查时极具误导性。
"""
from __future__ import annotations

import logging
import re

import asyncio
import base64
import datetime

from fastapi import APIRouter, Header, HTTPException
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field, ValidationError

from ..security import CurrentUser, current_user
from ..services import chat_service
from ..config import settings

log = logging.getLogger(__name__)

router = APIRouter(prefix="/api/v1/ai", tags=["AI 流式对话"])

BUCKET = "documents"

_minio_reader = None


def _minio():
    """惰性构造 MinIO 只读读取器。

    复用 ingest 的 MinioReader（标准库 SigV4，零额外依赖），
    凭证与桶白名单直接取自环境变量，和入库流水线保持同一套配置。
    """
    global _minio_reader
    if _minio_reader is not None:
        return _minio_reader

    if not (settings.MINIO_INGEST_ACCESS_KEY and settings.MINIO_INGEST_SECRET_KEY):
        raise HTTPException(
            status_code=503,
            detail="图片搜题未启用：服务端缺少 MinIO 只读凭证"
                   "（MINIO_INGEST_ACCESS_KEY / MINIO_INGEST_SECRET_KEY）",
        )

    # ingest 包在 ai-service 根目录，与 app 平级
    from ingest.minio_reader import MinioReader

    allowed = {
        b.strip()
        for b in (settings.MINIO_INGEST_ALLOWED_BUCKETS or BUCKET).split(",")
        if b.strip()
    }
    _minio_reader = MinioReader(
        endpoint=settings.MINIO_ENDPOINT,
        access_key=settings.MINIO_INGEST_ACCESS_KEY,
        secret_key=settings.MINIO_INGEST_SECRET_KEY,
        region=settings.MINIO_REGION,
        timeout=30.0,
        max_bytes=10 * 1024 * 1024,
        allowed_buckets=allowed,
    )
    return _minio_reader


async def _image_data_url(object_key: str, session_id: str) -> str:
    """按 objectKey 从 MinIO 读出图片，转成可直接喂给视觉模型的 data URL。

    不再走 OCR：视觉模型（VISION_MODEL，需支持 image 输入）直接看图，
    公式、图形、排版都能保留，比先转文字再理解更准。

    为什么不用预签名 URL：URL 的 host 是浏览器视角（localhost:9000），
    容器内连不上；且 SigV4 把 Host 计入签名，改 host 会 403。
    这里用只读凭证在服务端直接取对象，与浏览器、签名彻底解耦。
    """
    reader = _minio()
    try:
        # MinioReader 是同步实现，放线程池里跑，避免阻塞事件循环
        image_bytes = await asyncio.to_thread(reader.get_object, BUCKET, object_key)
    except Exception as exc:  # noqa: BLE001
        log.warning("图片读取失败 sessionId=%s key=%s err=%s", session_id, object_key, exc)
        raise HTTPException(status_code=400, detail="图片读取失败，请重新上传") from None

    if not image_bytes:
        raise HTTPException(status_code=400, detail="图片内容为空，请重新上传")

    if len(image_bytes) > settings.VISION_MAX_IMAGE_BYTES:
        raise HTTPException(
            status_code=400,
            detail=f"图片过大，请压缩到 {settings.VISION_MAX_IMAGE_BYTES // 1024 // 1024}MB 以内再上传",
        )

    mime = _guess_mime(object_key, image_bytes)
    return f"data:{mime};base64,{base64.b64encode(image_bytes).decode()}"


def _sign_display_url(object_key: str) -> str:
    """给图片签一个 7 天有效的可显示地址，供历史消息里的图片气泡使用。

    前端正常会直接传 accessUrl；只有在它缺失时（比如老版本前端/重发历史）才走到这里。

    用标准库实现 SigV4 query 签名（与 ingest.minio_reader 同一套算法），
    不引入 minio SDK。签名的 Host 必须是**浏览器能访问的地址**
    （MINIO_PUBLIC_ENDPOINT），不能用容器内服务名，否则签名对但浏览器打不开。
    """
    if not object_key:
        return ""
    try:
        return _presign_get(BUCKET, object_key, settings.MINIO_PUBLIC_ENDPOINT, days=7)
    except Exception as exc:  # noqa: BLE001
        log.warning("签发图片显示地址失败 key=%s err=%s", object_key, exc)
        return ""


def _presign_get(bucket: str, object_key: str, endpoint: str, days: int = 7) -> str:
    """S3 SigV4 presigned GET URL（query 签名），标准库实现，无第三方依赖。"""
    import hashlib
    import hmac
    import urllib.parse
    from urllib.parse import urlparse

    access_key = settings.MINIO_INGEST_ACCESS_KEY
    secret_key = settings.MINIO_INGEST_SECRET_KEY
    if not access_key or not secret_key:
        return ""

    parsed = urlparse(endpoint)
    netloc = parsed.netloc
    scheme = parsed.scheme or "http"
    region = settings.MINIO_REGION
    service = "s3"

    now = datetime.datetime.now(datetime.timezone.utc)
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    date_stamp = now.strftime("%Y%m%d")
    credential_scope = f"{date_stamp}/{region}/{service}/aws4_request"

    canonical_uri = f"/{bucket}/" + urllib.parse.quote(object_key, safe="/~")
    query = {
        "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
        "X-Amz-Credential": f"{access_key}/{credential_scope}",
        "X-Amz-Date": amz_date,
        "X-Amz-Expires": str(days * 24 * 3600),
        "X-Amz-SignedHeaders": "host",
    }
    canonical_query = "&".join(
        f"{urllib.parse.quote(k, safe='-_.~')}={urllib.parse.quote(v, safe='-_.~')}"
        for k, v in sorted(query.items())
    )
    canonical_headers = f"host:{netloc}\n"
    payload_hash = "UNSIGNED-PAYLOAD"
    canonical_request = (
        f"GET\n{canonical_uri}\n{canonical_query}\n{canonical_headers}\nhost\n{payload_hash}"
    )
    string_to_sign = (
        "AWS4-HMAC-SHA256\n"
        f"{amz_date}\n"
        f"{credential_scope}\n"
        + hashlib.sha256(canonical_request.encode("utf-8")).hexdigest()
    )
    k = hmac.new(("AWS4" + secret_key).encode(), date_stamp.encode(), hashlib.sha256).digest()
    k = hmac.new(k, region.encode(), hashlib.sha256).digest()
    k = hmac.new(k, service.encode(), hashlib.sha256).digest()
    k = hmac.new(k, b"aws4_request", hashlib.sha256).digest()
    signature = hmac.new(k, string_to_sign.encode("utf-8"), hashlib.sha256).hexdigest()

    return f"{scheme}://{netloc}{canonical_uri}?{canonical_query}&X-Amz-Signature={signature}"


def _guess_mime(object_key: str, data: bytes) -> str:
    """按扩展名推断 MIME；拿不准时按文件头判断，最后兜底 image/png。"""
    lower = (object_key or "").lower()
    for ext, mime in (
        (".png", "image/png"),
        (".jpg", "image/jpeg"),
        (".jpeg", "image/jpeg"),
        (".gif", "image/gif"),
        (".webp", "image/webp"),
    ):
        if lower.endswith(ext):
            return mime
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return "image/png"
    if data[:2] == b"\xff\xd8":
        return "image/jpeg"
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        return "image/webp"
    if data[:3] == b"GIF":
        return "image/gif"
    return "image/png"


class ChatStreamRequest(BaseModel):
    """请求体，字段名对齐规范 17.5.1（驼峰）。"""
    # 图片搜题（msgType=3）时 content 允许为空——题目文字由 OCR 从图片里取
    content: str = Field("", max_length=4000, description="用户消息内容；图片搜题时可为空")
    msgType: int = Field(1, ge=1, le=4, description="1 文本 2 语音 3 图片 4 文件")
    mediaUrl: str | None = Field(None, max_length=512, description="语音/图片/文件 URL")
    # 图片搜题用：MinIO 对象键，服务端据此直读图片（与签名 URL 解耦）
    objectKey: str | None = Field(None, max_length=512, description="图片对象键，msgType=3 时必填")
    clientMsgId: str = Field(..., min_length=1, max_length=64, description="客户端幂等 ID")


@router.post("/chat/sessions/{session_id}/stream")
async def stream_chat(
    session_id: str,
    body: dict,
    authorization: str | None = Header(default=None),
    x_deepseek_key: str | None = Header(default=None, alias="X-DeepSeek-Key"),
):
    """返回 text/event-stream。"""
    # 调试用：记录收到的关键字段，便于区分「前端没传」与「后端没读到」
    log.info("SSE 收到 sessionId=%s keys=%s msgType=%s objectKey=%s mediaUrl=%s contentLen=%d",
             session_id,
             sorted(body.keys()) if isinstance(body, dict) else type(body).__name__,
             body.get("msgType") if isinstance(body, dict) else None,
             (body.get("objectKey") or "")[:40] if isinstance(body, dict) else None,
             (body.get("mediaUrl") or "")[:40] if isinstance(body, dict) else None,
             len(body.get("content") or "") if isinstance(body, dict) else 0)

    # ---------- 1. 参数校验（先于鉴权，保证错误码语义正确）----------
    try:
        req = ChatStreamRequest.model_validate(body)
    except ValidationError as exc:
        # 规范 2.6：1001 = 参数校验失败
        detail = exc.errors()[0].get("msg", "参数校验失败") if exc.errors() else "参数校验失败"
        log.warning("SSE 参数校验失败 sessionId=%s detail=%s", session_id, detail)
        raise HTTPException(status_code=400, detail=f"参数校验失败：{detail}") from None

    if not req.content.strip() and req.msgType != 3:
        raise HTTPException(status_code=400, detail="参数校验失败：content 不能为空")

    # ---------- 2. 鉴权（放在取图之前：不让未登录用户触达对象存储）----------
    user: CurrentUser = current_user(authorization)
    if x_deepseek_key is not None:
        if not re.fullmatch(r"sk-[A-Za-z0-9_-]{8,250}", x_deepseek_key):
            raise HTTPException(status_code=400, detail="DeepSeek API Key 格式有误，请在「形象与情绪」中重新设置")
    elif settings.LLM_API_KEY in ("", "offline-demo"):
        raise HTTPException(status_code=400, detail="请点击数字人头像，在「形象与情绪」中设置 DeepSeek API Key")

    # ---------- 3. 图片搜题：图片直接交给视觉模型 ----------
    # msgType=3 表示用户上传了题目图片：从 MinIO 取出图片转成 data URL，
    # 交给支持 image 输入的视觉模型直接看图作答（不再走 OCR）。
    content = req.content.strip()
    image_data_url: str | None = None
    # 落库的媒体地址：前端传的 accessUrl，缺省时服务端现签
    media_for_store = req.mediaUrl
    if req.msgType == 3:
        if not req.objectKey:
            raise HTTPException(
                status_code=400,
                detail="参数校验失败：图片消息必须带 objectKey",
            )
        image_data_url = await _image_data_url(req.objectKey, session_id)
        log.info("图片搜题：已加载图片 sessionId=%s key=%s dataUrlLen=%d",
                 session_id, req.objectKey, len(image_data_url))
        # 落库用：优先用浏览器传上来的可显示地址（7 天有效），
        # 否则根据 objectKey 现签一个，保证历史消息里的图片气泡能渲染
        if not media_for_store:
            media_for_store = _sign_display_url(req.objectKey)

    # ---------- 4. 业务 ----------
    log.info("SSE 开始 sessionId=%s userId=%s msgType=%s clientMsgId=%s",
             session_id, user.user_id, req.msgType, req.clientMsgId)

    return StreamingResponse(
        chat_service.stream(
            session_id=session_id,
            user_content=content,
            msg_type=req.msgType,
            media_url=media_for_store,
            client_msg_id=req.clientMsgId,
            user=user,
            image_data_url=image_data_url,
            api_key=x_deepseek_key,
        ),
        media_type="text/event-stream; charset=utf-8",
        headers={
            "Cache-Control": "no-cache, no-transform",
            "Connection": "keep-alive",
            # 双保险：即使 Nginx 的 proxy_buffering 被人改回去，也不会缓冲
            "X-Accel-Buffering": "no",
        },
    )
