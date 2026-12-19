# -*- coding: utf-8 -*-
"""Qdrant 检索客户端。

安全红线（方案第 7.1 节）：
    **kb_id 过滤绝不能省略**，否则会跨知识库检索，构成越权。
    本模块的 search() 把 kb_id 设为必填参数，从接口层面杜绝漏传。
"""
from __future__ import annotations

import logging

import httpx

from ..config import settings

log = logging.getLogger(__name__)


class QdrantError(Exception):
    """向量库检索失败。"""


def _base_url() -> str:
    return settings.QDRANT_URL.rstrip("/")


def _collection_path() -> str:
    return f"{_base_url()}/collections/{settings.QDRANT_COLLECTION}"


async def search(
    vector: list[float],
    kb_id: str,
    limit: int | None = None,
    score_threshold: float | None = None,
) -> list[dict]:
    """按知识库检索相似片段。

    Args:
        vector: 查询向量（512 维）
        kb_id: 知识库 ID，**必填**。为空时直接返回空列表，绝不发起无限定检索。
        limit: 返回条数，默认 RAG_TOP_K
        score_threshold: 相似度下限，默认 RAG_SCORE_THRESHOLD

    Returns:
        [{"id": uuid, "score": float, "payload": {...}}, ...] 按得分降序
    """
    if not kb_id:
        # 防御性检查：没有知识库就不检索，而不是查全库
        log.debug("kb_id 为空，跳过检索")
        return []

    payload = {
        "vector": vector,
        "limit": limit or settings.RAG_TOP_K,
        "with_payload": True,
        "filter": {
            "must": [
                # kb_id 必须是整数：入库侧（ingest/qdrant_client.py）把该字段建成
                # integer 索引，payload 里存的是 int。Qdrant 的 match 是精确匹配，
                # 这里写 str(kb_id) 会对不上，表现为「入库成功但永远检索无命中」。
                {"key": "kb_id", "match": {"value": int(kb_id)}},
                {"key": "is_deleted", "match": {"value": False}},
            ]
        },
    }
    threshold = settings.RAG_SCORE_THRESHOLD if score_threshold is None else score_threshold
    if threshold is not None:
        payload["score_threshold"] = threshold

    try:
        async with httpx.AsyncClient(timeout=settings.QDRANT_TIMEOUT) as client:
            resp = await client.post(f"{_collection_path()}/points/search", json=payload)
    except httpx.HTTPError as exc:
        log.error("Qdrant 不可达 url=%s", _base_url(), exc_info=exc)
        raise QdrantError("向量库不可用") from exc

    if resp.status_code >= 400:
        log.error("Qdrant 检索失败 status=%s body=%s", resp.status_code, resp.text[:200])
        raise QdrantError(f"检索失败：{resp.status_code}")

    try:
        return resp.json()["result"]
    except (KeyError, ValueError) as exc:
        log.error("Qdrant 响应格式异常 body=%s", resp.text[:200])
        raise QdrantError("检索响应格式异常") from exc


async def delete_by_document(document_id: int) -> None:
    """按文档删除其全部向量（规范 17.4.4 的删除语义）。供入库端复用。"""
    try:
        async with httpx.AsyncClient(timeout=settings.QDRANT_TIMEOUT) as client:
            await client.post(
                f"{_collection_path()}/points/delete?wait=true",
                json={"filter": {"must": [
                    {"key": "document_id", "match": {"value": document_id}}
                ]}},
            )
    except httpx.HTTPError as exc:
        log.error("Qdrant 删除文档向量失败 documentId=%s", document_id, exc_info=exc)
        raise QdrantError("删除向量失败") from exc