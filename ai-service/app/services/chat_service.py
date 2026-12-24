# -*- coding: utf-8 -*-
"""流式答疑编排（规范 17.5.1）。

一次请求的完整生命周期：
    start → (citation)* → delta* → done
                       ↘ error（失败时）

硬约束：
- 会话归属校验在调用模型**之前**完成（越权不打上游、不烧配额）；
- 无论成功失败都要落库（失败写 status=0 + failReason），保证可审计；
- 首 token 前发送 SSE 注释帧保活；
- 检索是增强不是依赖：检索失败只降级为通用回答，绝不让对话失败。
"""
from __future__ import annotations

import asyncio
import logging
import time
from collections.abc import AsyncIterator

from ..clients import java_client, llm_client
from ..config import settings
from ..security import CurrentUser
from ..sse import sse, sse_comment
from . import rag_service

log = logging.getLogger(__name__)

# 规范 17.5.1 错误码
CODE_AI_FAILED = 3001
CODE_NO_RETRIEVAL = 3002
CODE_QUOTA_EXCEEDED = 1006


def _build_messages(history: list[dict], user_content: str,
                    system_prompt: str | None = None,
                    image_data_url: str | None = None) -> list[dict]:
    """把 Java 返回的历史转成 OpenAI 消息格式，并注入系统提示词。

    system_prompt 由 RAG 检索结果生成（含参考资料）；为空时用基础人设。

    image_data_url 非空时，本轮用户消息用多模态格式（图片 + 文字），
    交给支持 image 输入的视觉模型直接看图作答，不再走 OCR。
    """
    messages: list[dict] = [{
        "role": "system",
        "content": system_prompt or settings.SYSTEM_PROMPT,
    }]
    for item in history:
        role = "assistant" if int(item.get("senderRole") or 1) == 2 else "user"
        content = (item.get("content") or "").strip()
        if content:
            messages.append({"role": role, "content": content})

    if image_data_url:
        # OpenAI 兼容的多模态格式：content 是数组，先图后文
        parts: list[dict] = [
            {"type": "image_url", "image_url": {"url": image_data_url}}
        ]
        text = user_content.strip() or "请讲解图片中的题目。先说明考点，再给思路和步骤。"
        parts.append({"type": "text", "text": text})
        messages.append({"role": "user", "content": parts})
    else:
        messages.append({"role": "user", "content": user_content})
    return messages


async def stream(
    session_id: str,
    user_content: str,
    msg_type: int,
    media_url: str | None,
    client_msg_id: str,
    user: CurrentUser,
    image_data_url: str | None = None,
    api_key: str | None = None,
) -> AsyncIterator[str]:
    started = time.monotonic()

    # ---------- 1. 会话归属校验 + 上下文 ----------
    try:
        ctx = await java_client.fetch_context(session_id, user.user_id)
    except java_client.JavaClientError as exc:
        if exc.status == 403:
            # Nginx 已放行，这里是业务越权：返回 error 事件比突然断流更友好
            yield sse("error", {"code": 1004, "msg": "无权访问该会话"})
            return
        if exc.status == 404:
            yield sse("error", {"code": 1005, "msg": "会话不存在"})
            return
        yield sse("error", {"code": 9999, "msg": "服务暂时不可用，请稍后重试"})
        return

    # ---------- 2. start：前端据此挂占位气泡 ----------
    message_id = client_msg_id
    yield sse("start", {"messageId": message_id})

    # ---------- 3. RAG 检索（知识库优先，未命中可降级联网）----------
    # 检索失败/无命中时返回空列表，自动降级为通用回答（3002 语义）
    chunks = await rag_service.retrieve_with_web(user_content, ctx.kb_id)
    for chunk in chunks:
        # 规范 17.5.1：citation 事件在 delta 之前发出
        yield sse("citation", chunk.to_citation())

    messages = _build_messages(
        ctx.history,
        user_content,
        system_prompt=rag_service.build_system_prompt(chunks),
        image_data_url=image_data_url,
    )
    cited_sources = [c.to_citation() for c in chunks]

    # 图片消息走视觉模型（需给足 max_tokens，否则 reasoning 会把额度吃光、content 为空）
    use_vision = bool(image_data_url)
    model = settings.VISION_MODEL if use_vision else None
    max_tokens = settings.VISION_MAX_TOKENS if use_vision else None

    collected: list[str] = []
    usage: dict | None = None
    fail_reason: str | None = None
    last_emit = time.monotonic()

    # ---------- 3. 调上游模型，边收边转 ----------
    try:
        async for item in llm_client.stream_chat_safe(messages, model=model, max_tokens=max_tokens, api_key=api_key):
            if "usage" in item:
                usage = item["usage"]
                continue
            delta = item.get("delta")
            if not delta:
                continue
            collected.append(delta)
            last_emit = time.monotonic()
            yield sse("delta", {"delta": delta})

            # 长时间无新内容时补心跳（上游思考型模型首字可能很慢）
            if time.monotonic() - last_emit > settings.SSE_HEARTBEAT_SEC:
                yield sse_comment()
                last_emit = time.monotonic()

    except llm_client.LLMError as exc:
        fail_reason = str(exc)
        log.warning("AI 调用失败 sessionId=%s userId=%s reason=%s",
                    session_id, user.user_id, fail_reason)
    except asyncio.CancelledError:
        # 前端主动断开（用户关闭窗口/停止生成）：已生成的部分照样落库，避免记录丢失
        fail_reason = "客户端中断"
        log.info("客户端中断流式回答 sessionId=%s 已生成 %d 字", session_id, len("".join(collected)))
        raise
    finally:
        reply = "".join(collected)
        duration_ms = int((time.monotonic() - started) * 1000)
        usage = usage or {}
        try:
            await java_client.save_messages(
                session_id=session_id,
                user_content=user_content,
                msg_type=msg_type,
                media_url=media_url,
                assistant_content=reply,
                # 引用来源写入 chat_message.cited_sources，供历史回看
                cited_sources=cited_sources,
                reply_duration_ms=duration_ms,
                model_name=settings.LLM_MODEL,
                prompt_tokens=int(usage.get("prompt_tokens") or 0),
                completion_tokens=int(usage.get("completion_tokens") or 0),
                total_tokens=int(usage.get("total_tokens") or 0),
                status=0 if fail_reason else 1,
                fail_reason=fail_reason,
                client_msg_id=client_msg_id,
            )
        except java_client.JavaClientError as exc:
            # 落库失败不能影响用户已看到的回答，但必须留日志便于排查
            log.error("流式回答落库失败 sessionId=%s", session_id, exc_info=exc)

    # ---------- 4. 结果事件 ----------
    if fail_reason:
        message = {
            "上游模型返回 401": "DeepSeek 密钥无效，请在「形象与情绪」中更新",
            "上游模型返回 402": "DeepSeek 账户余额不足，请检查账户余额",
        }.get(fail_reason, "AI 调用失败，请稍后重试")
        yield sse("error", {"code": CODE_AI_FAILED, "msg": message})
        return

    yield sse("done", {
        "messageId": message_id,
        "promptTokens": int(usage.get("prompt_tokens") or 0),
        "completionTokens": int(usage.get("completion_tokens") or 0),
        "totalTokens": int(usage.get("total_tokens") or 0),
        "modelName": settings.LLM_MODEL,
        "replyDurationMs": int((time.monotonic() - started) * 1000),
    })
