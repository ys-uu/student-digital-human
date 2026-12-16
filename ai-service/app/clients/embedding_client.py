# -*- coding: utf-8 -*-
"""Embedding 客户端：调用 Infinity 服务的 OpenAI 兼容接口。

实测参数（2026-12-13）：
    POST http://embedding:7997/embeddings
    {"model": "BAAI/bge-small-zh-v1.5", "input": ["文本"]}
    → {"data": [{"index": 0, "embedding": [512 个 float]}], "usage": {...}}

注意：
    · 返回结果**不保证顺序**，必须按 index 排序后再使用；
    · 该模型输出 512 维，与 Qdrant collection 的 vectors.size 必须一致。
"""
from __future__ import annotations

import logging

import httpx

from ..config import settings

log = logging.getLogger(__name__)


class EmbeddingError(Exception):
    """向量化失败。"""


async def embed_texts(texts: list[str]) -> list[list[float]]:
    """批量向量化，保持与入参相同的顺序。"""
    if not texts:
        return []

    url = f"{settings.EMBEDDING_URL.rstrip('/')}/embeddings"
    payload = {"model": settings.EMBEDDING_MODEL, "input": texts}

    try:
        async with httpx.AsyncClient(timeout=settings.EMBEDDING_TIMEOUT) as client:
            resp = await client.post(url, json=payload)
    except httpx.HTTPError as exc:
        log.warning("Embedding 服务不可达 url=%s", url, exc_info=exc)
        raise EmbeddingError("向量化服务不可用") from exc

    if resp.status_code >= 400:
        log.warning("Embedding 返回错误 status=%s body=%s", resp.status_code, resp.text[:200])
        raise EmbeddingError(f"向量化失败：{resp.status_code}")

    try:
        data = resp.json()["data"]
    except (KeyError, ValueError) as exc:
        log.warning("Embedding 响应格式异常 body=%s", resp.text[:200])
        raise EmbeddingError("向量化响应格式异常") from exc

    # 接口不保证顺序，按 index 还原
    data = sorted(data, key=lambda d: d.get("index", 0))
    vectors = [item["embedding"] for item in data]

    if len(vectors) != len(texts):
        raise EmbeddingError(f"向量数量不匹配：期望 {len(texts)}，实际 {len(vectors)}")

    return vectors


async def embed_one(text: str) -> list[float]:
    """单条向量化。"""
    vectors = await embed_texts([text])
    return vectors[0]