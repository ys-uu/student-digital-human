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

from fastapi import APIRouter, Header, HTTPException
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field, ValidationError

from ..security import CurrentUser, current_user
from ..services import chat_service

log = logging.getLogger(__name__)

router = APIRouter(prefix="/api/v1/ai", tags=["AI 流式对话"])


class ChatStreamRequest(BaseModel):
    """请求体，字段名对齐规范 17.5.1（驼峰）。"""
    content: str = Field(..., min_length=1, max_length=4000, description="用户消息内容")
    msgType: int = Field(1, ge=1, le=4, description="1 文本 2 语音 3 图片 4 文件")
    mediaUrl: str | None = Field(None, max_length=512, description="语音/图片/文件 URL")
    clientMsgId: str = Field(..., min_length=1, max_length=64, description="客户端幂等 ID")


@router.post("/chat/sessions/{session_id}/stream")
async def stream_chat(
    session_id: str,
    body: dict,
    authorization: str | None = Header(default=None),
):
    """返回 text/event-stream。"""
    # ---------- 1. 参数校验（先于鉴权，保证错误码语义正确）----------
    try:
        req = ChatStreamRequest.model_validate(body)
    except ValidationError as exc:
        # 规范 2.6：1001 = 参数校验失败
        detail = exc.errors()[0].get("msg", "参数校验失败") if exc.errors() else "参数校验失败"
        log.warning("SSE 参数校验失败 sessionId=%s detail=%s", session_id, detail)
        raise HTTPException(status_code=400, detail=f"参数校验失败：{detail}") from None

    if not req.content.strip():
        raise HTTPException(status_code=400, detail="参数校验失败：content 不能为空")

    # ---------- 2. 鉴权 ----------
    user: CurrentUser = current_user(authorization)

    # ---------- 3. 业务 ----------
    log.info("SSE 开始 sessionId=%s userId=%s msgType=%s clientMsgId=%s",
             session_id, user.user_id, req.msgType, req.clientMsgId)

    return StreamingResponse(
        chat_service.stream(
            session_id=session_id,
            user_content=req.content.strip(),
            msg_type=req.msgType,
            media_url=req.mediaUrl,
            client_msg_id=req.clientMsgId,
            user=user,
        ),
        media_type="text/event-stream; charset=utf-8",
        headers={
            "Cache-Control": "no-cache, no-transform",
            "Connection": "keep-alive",
            # 双保险：即使 Nginx 的 proxy_buffering 被人改回去，也不会缓冲
            "X-Accel-Buffering": "no",
        },
    )