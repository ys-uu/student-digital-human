# -*- coding: utf-8 -*-
"""Java 主服务内部接口客户端（规范 17.6.1 / 17.6.2）。

所有请求都带 X-Internal-Token；/internal 在 Nginx 侧对外返回 404，仅容器内网可达。
落库接口同时具备幂等语义：同一 clientMsgId 重复调用不应重复写入（由 Java 侧实现）。
"""
from __future__ import annotations

import logging
from dataclasses import dataclass

import httpx

from ..config import settings

log = logging.getLogger(__name__)


class JavaClientError(Exception):
    """Java 内部接口调用失败。"""

    def __init__(self, message: str, status: int | None = None):
        super().__init__(message)
        self.status = status


@dataclass
class ChatContext:
    """17.6.1 返回的会话上下文。"""
    user_id: str
    kb_id: str | None
    scene_type: int
    history: list[dict]      # [{"senderRole": 1, "msgType": 1, "content": "..."}]


def _headers() -> dict:
    return {"X-Internal-Token": settings.INTERNAL_TOKEN, "Content-Type": "application/json"}


def _limit_history(messages: list[dict]) -> list[dict]:
    """只保留最近 N 条历史，避免上下文过长挤爆 token 预算。"""
    if len(messages) <= settings.CONTEXT_MESSAGE_LIMIT:
        return messages
    return messages[-settings.CONTEXT_MESSAGE_LIMIT:]


async def fetch_context(session_id: str, user_id: str) -> ChatContext:
    """GET /internal/chat/sessions/{sid}/context?userId={uid}"""
    url = f"{settings.JAVA_BASE_URL}/internal/chat/sessions/{session_id}/context"
    try:
        async with httpx.AsyncClient(timeout=settings.JAVA_TIMEOUT_SEC) as client:
            resp = await client.get(url, params={"userId": user_id}, headers=_headers())
    except httpx.HTTPError as exc:
        log.error("拉取会话上下文失败 sessionId=%s userId=%s", session_id, user_id, exc_info=exc)
        raise JavaClientError("会话上下文获取失败") from exc

    if resp.status_code == 403:
        # 会话不属于该用户：必须拦在调用模型之前，避免越权消耗配额
        log.warning("会话归属校验失败 sessionId=%s userId=%s", session_id, user_id)
        raise JavaClientError("无权访问该会话", 403)
    if resp.status_code == 404:
        raise JavaClientError("会话不存在", 404)
    if resp.status_code >= 400:
        log.error("拉取上下文失败 sessionId=%s status=%s body=%s",
                  session_id, resp.status_code, resp.text[:300])
        raise JavaClientError("会话上下文获取失败", resp.status_code)

    body = resp.json()

    # Java 的业务异常（BusinessException）走全局处理器，HTTP 状态仍是 200，
    # 真正的错误在 body.code 里。必须识别，否则越权会被误当成成功。
    biz_code = body.get("code", 200)
    if biz_code != 200:
        if biz_code == 1004:
            log.warning("会话归属校验失败 sessionId=%s userId=%s", session_id, user_id)
            raise JavaClientError("无权访问该会话", 403)
        if biz_code == 1005:
            raise JavaClientError("会话不存在", 404)
        log.error("拉取上下文业务失败 sessionId=%s code=%s msg=%s",
                  session_id, biz_code, body.get("msg"))
        raise JavaClientError(f"会话上下文获取失败：{body.get('msg')}", biz_code)

    data = body.get("data") or {}
    return ChatContext(
        user_id=str(data.get("userId")),
        kb_id=str(data["kbId"]) if data.get("kbId") is not None else None,
        scene_type=int(data.get("sceneType") or 1),
        history=_limit_history(data.get("messages") or []),
    )


async def save_messages(
    *,
    session_id: str,
    user_content: str,
    msg_type: int,
    media_url: str | None,
    assistant_content: str,
    cited_sources: list[dict],
    reply_duration_ms: int,
    model_name: str,
    prompt_tokens: int,
    completion_tokens: int,
    total_tokens: int,
    status: int = 1,
    fail_reason: str | None = None,
    client_msg_id: str | None = None,
    guide_stage: int | None = None,
) -> dict:
    """POST /internal/chat/messages

    一次调用完成：写 2 条 chat_message + 更新会话计数 + 写 1 条 ai_usage_log。
    即使上游失败也要调用（status=0），保证失败同样留痕。
    """
    payload = {
        "sessionId": session_id,
        "userMessage": {"content": user_content, "msgType": msg_type, "mediaUrl": media_url},
        "assistantMessage": {
            "content": assistant_content,
            "citedSources": cited_sources,
            "replyDurationMs": reply_duration_ms,
            "guideStage": guide_stage,
        },
        "usage": {
            "modelName": model_name,
            "promptTokens": prompt_tokens,
            "completionTokens": completion_tokens,
            "totalTokens": total_tokens,
            "status": status,
            "failReason": fail_reason,
        },
        # 幂等键：Java 侧据此避免同一条消息因重试被写入两次
        "clientMsgId": client_msg_id,
    }
    url = f"{settings.JAVA_BASE_URL}/internal/chat/messages"
    try:
        async with httpx.AsyncClient(timeout=settings.JAVA_TIMEOUT_SEC) as client:
            resp = await client.post(url, json=payload, headers=_headers())
    except httpx.HTTPError as exc:
        log.error("消息落库失败 sessionId=%s", session_id, exc_info=exc)
        raise JavaClientError("消息落库失败") from exc

    if resp.status_code >= 400:
        log.error("消息落库失败 sessionId=%s status=%s body=%s",
                  session_id, resp.status_code, resp.text[:300])
        raise JavaClientError("消息落库失败", resp.status_code)

    body = resp.json()
    # 同 fetch_context：业务错误在 body.code 里，HTTP 仍是 200
    biz_code = body.get("code", 200)
    if biz_code != 200:
        log.error("消息落库业务失败 sessionId=%s code=%s msg=%s",
                  session_id, biz_code, body.get("msg"))
        raise JavaClientError(f"消息落库失败：{body.get('msg')}", biz_code)

    return body.get("data") or {}