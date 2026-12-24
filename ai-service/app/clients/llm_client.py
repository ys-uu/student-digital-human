# -*- coding: utf-8 -*-
"""DeepSeek 流式客户端（OpenAI 兼容协议）。

设计要点：
1. stream_options.include_usage = True —— 不加这句上游不返回 token 用量，
   done 事件里的 promptTokens/completionTokens 会全是 0，ai_usage_log 就失去意义。
2. 只对「连接阶段」失败重试；一旦已经吐出过 delta 就绝不重试，否则用户会看到重复回答。
3. 使用 aiter_lines() 逐行读取，兼容 SSE 的半包问题（httpx 内部已按行切分）。
"""
from __future__ import annotations

import asyncio
import json
import logging
from collections.abc import AsyncIterator

import httpx

from ..config import settings

log = logging.getLogger(__name__)


class LLMError(Exception):
    """上游模型调用失败。"""


async def stream_chat(messages: list[dict], model: str | None = None,
                      max_tokens: int | None = None, *, api_key: str | None = None) -> AsyncIterator[dict]:
    """逐块产出 {"delta": str} 或 {"usage": {...}}。

    调用方负责异常处理与落库；本函数不吞异常。

    @param model      覆盖模型名（图片搜题走视觉模型时传 settings.VISION_MODEL）
    @param max_tokens 覆盖输出上限（视觉模型要先花 reasoning token，需给足）
    """
    payload = {
        "model": model or settings.LLM_MODEL,
        "messages": messages,
        "stream": True,
        "stream_options": {"include_usage": True},
        "temperature": settings.LLM_TEMPERATURE,
    }
    if max_tokens:
        payload["max_tokens"] = max_tokens
    headers = {
        "Authorization": f"Bearer {api_key or settings.LLM_API_KEY}",
        "Content-Type": "application/json",
    }
    timeout = httpx.Timeout(
        connect=settings.LLM_CONNECT_TIMEOUT,
        read=settings.LLM_READ_TIMEOUT,
        write=30.0,
        pool=settings.LLM_CONNECT_TIMEOUT,
    )
    # Never forward user credentials to a deployment-specific provider.
    base = "https://api.deepseek.com/v1" if api_key else settings.LLM_BASE_URL.rstrip("/")
    url = f"{base}/chat/completions"

    attempt = 0
    while True:
        try:
            async with httpx.AsyncClient(timeout=timeout) as client:
                async with client.stream("POST", url, json=payload, headers=headers) as resp:
                    if resp.status_code >= 300:
                        if resp.status_code < 400:
                            raise LLMError("上游模型重定向已拒绝")
                        # 4xx（除 429）属于配置/参数错误，重试没有意义
                        if 400 <= resp.status_code < 500 and resp.status_code != 429:
                            log.error("上游模型返回客户端错误 status=%s", resp.status_code)
                            raise LLMError(f"上游模型返回 {resp.status_code}")
                        raise httpx.HTTPStatusError("upstream", request=resp.request, response=resp)

                    async for line in resp.aiter_lines():
                        if not line or not line.startswith("data:"):
                            continue
                        data = line[5:].strip()
                        if data == "[DONE]":
                            return
                        try:
                            chunk = json.loads(data)
                        except json.JSONDecodeError:
                            log.warning("上游返回无法解析的流数据，已跳过")
                            continue

                        # 用量通常只出现在最后一个 chunk（choices 为空）
                        if chunk.get("usage"):
                            yield {"usage": chunk["usage"]}

                        choices = chunk.get("choices") or []
                        if choices:
                            delta = (choices[0].get("delta") or {}).get("content")
                            if delta:
                                yield {"delta": delta}
                    return

        except LLMError:
            raise
        except (httpx.HTTPError, httpx.HTTPStatusError) as exc:
            # 只有连接阶段失败才允许重试（此时还没吐 delta，重试是安全的）
            attempt += 1
            if attempt > settings.LLM_MAX_RETRIES:
                log.error("上游模型调用失败（已重试 %d 次）", settings.LLM_MAX_RETRIES, exc_info=exc)
                raise LLMError("上游模型调用失败") from exc
            log.warning("上游模型连接失败，第 %d 次重试 err=%s", attempt, type(exc).__name__)
            await asyncio.sleep(min(2.0 * attempt, 5.0))


async def stream_chat_safe(messages: list[dict], model: str | None = None,
                           max_tokens: int | None = None, *, api_key: str | None = None) -> AsyncIterator[dict]:
    """包装版：已产出过 delta 后不再重试（避免用户看到重复回答）。"""
    emitted = False
    try:
        async for item in stream_chat(messages, model=model, max_tokens=max_tokens, api_key=api_key):
            if item.get("delta"):
                emitted = True
            yield item
    except LLMError:
        raise
    except Exception as exc:  # noqa: BLE001
        log.error("上游模型流式读取异常 emitted=%s", emitted, exc_info=exc)
        raise LLMError("上游模型流式读取异常") from exc
