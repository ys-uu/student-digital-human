# -*- coding: utf-8 -*-
"""RAG 检索编排（规范 17.5.1 的检索侧）。

流程：
    查询改写 → 批量向量化 → 多路并发检索 → 去重合并 → 裁剪上下文长度

设计原则（方案第 0.3 节）：
    **检索是增强，不是依赖。** 任何环节失败都不抛异常给上层，
    只记日志并返回空列表，让对话退化为通用回答（对应错误码 3002 语义）。
"""
from __future__ import annotations

import asyncio
import logging
from dataclasses import dataclass

from ..clients import embedding_client, qdrant_client, web_search_client
from ..config import settings
from .query_rewrite import merge_hits, rewrite_queries

log = logging.getLogger(__name__)


@dataclass
class RetrievedChunk:
    """一个检索到的片段，字段与 citation 事件对齐。

    source 区分来源：
        "kb"  = 知识库（Qdrant 检索）
        "web" = 联网搜索（可选增强）
    前端据此用不同样式展示，也便于验收时区分数据来源。
    """
    doc_id: str
    page: int | None
    snippet: str
    vector_id: str
    score: float
    chunk_index: int | None = None
    matched_by: int = 1
    source: str = "kb"
    title: str | None = None   # 联网结果的标题
    url: str | None = None     # 联网结果的原链接

    def to_citation(self) -> dict:
        """转成 SSE citation 事件的数据（规范 17.5.1 字段 + score 调试字段）。"""
        data = {
            "docId": self.doc_id,
            "snippet": self.snippet,
            "vectorId": self.vector_id,
            "score": round(self.score, 4),
            "source": self.source,
        }
        if self.page is not None:
            data["page"] = self.page
        if self.title:
            data["title"] = self.title
        if self.url:
            data["url"] = self.url
        return data


async def retrieve(question: str, kb_id: str | None) -> list[RetrievedChunk]:
    """检索相关片段；失败时返回空列表，不抛异常。"""
    if not settings.RAG_ENABLED:
        return []
    if not kb_id:
        # 会话未挂载知识库：跳过检索，走通用回答
        log.debug("会话未挂载知识库，跳过检索")
        return []

    try:
        variants = rewrite_queries(question, max_variants=settings.RAG_MAX_QUERY_VARIANTS)
        vectors = await embedding_client.embed_texts(variants)

        # 多路并发检索：变体之间互不依赖
        hit_lists = await asyncio.gather(
            *(qdrant_client.search(vec, kb_id=str(kb_id)) for vec in vectors),
            return_exceptions=True,
        )

        # 单路失败不影响其他路
        valid: list[list[dict]] = []
        for i, result in enumerate(hit_lists):
            if isinstance(result, Exception):
                log.warning("第 %d 路检索失败 variant=%s", i, variants[i], exc_info=result)
                continue
            valid.append(result)

        if not valid:
            log.warning("全部 %d 路检索均失败，退化为通用回答 kbId=%s", len(variants), kb_id)
            return []

        merged = merge_hits(valid, settings.RAG_TOP_K)
        return _to_chunks(merged)

    except embedding_client.EmbeddingError as exc:
        log.warning("向量化失败，退化为通用回答：%s", exc)
        return []
    except qdrant_client.QdrantError as exc:
        log.error("向量库检索失败，退化为通用回答：%s", exc)
        return []
    except Exception as exc:  # noqa: BLE001
        # 检索绝不能让对话失败
        log.error("检索出现未预期异常，退化为通用回答", exc_info=exc)
        return []


def _to_chunks(hits: list[dict]) -> list[RetrievedChunk]:
    """转成领域对象，并控制拼进提示词的总字数。"""
    chunks: list[RetrievedChunk] = []
    total_chars = 0

    for hit in hits:
        payload = hit.get("payload") or {}
        content = payload.get("content") or ""
        if not content:
            continue

        # 上下文预算：超出上限的片段直接丢弃，而不是截断（截断会破坏语义）
        if total_chars + len(content) > settings.RAG_MAX_CONTEXT_CHARS:
            log.debug("参考片段超出上下文预算，丢弃 chunkIndex=%s", payload.get("chunk_index"))
            continue

        chunks.append(RetrievedChunk(
            doc_id=str(payload.get("document_id")),
            page=payload.get("source_page"),
            snippet=content,
            vector_id=str(hit.get("id")),
            score=float(hit.get("score") or 0.0),
            chunk_index=payload.get("chunk_index"),
            matched_by=hit.get("matched_by", 1),
        ))
        total_chars += len(content)

        if len(chunks) >= settings.RAG_TOP_K:
            break

    if chunks:
        log.info("检索命中 %d 个片段，最高分 %.3f，总字数 %d",
                 len(chunks), chunks[0].score, total_chars)
    else:
        log.info("检索无命中（低于阈值 %.2f）", settings.RAG_SCORE_THRESHOLD)

    return chunks


async def retrieve_with_web(question: str, kb_id: str | None) -> list[RetrievedChunk]:
    """完整检索：先查知识库，未命中时按需降级联网搜索。

    顺序：
        1. 知识库检索（主路径）
        2. 命中 → 直接用，不联网（省时省钱）
        3. 未命中 且 问题像事实查询 且 开关打开 → 联网搜索
        4. 都不行 → 返回空，调用方走通用回答
    """
    chunks = await retrieve(question, kb_id)
    if chunks:
        return chunks

    # 知识库没查到：判断是否值得联网
    if not web_search_client.should_search(question):
        log.debug("知识库未命中且不满足联网条件，跳过联网")
        return []

    log.info("知识库未命中，尝试联网搜索：%s", question[:50])
    results = await web_search_client.search(question)
    if not results:
        return []

    # 转成 RetrievedChunk，score 固定给一个中等值（联网结果不是相似度）
    web_chunks: list[RetrievedChunk] = []
    total = 0
    for r in results:
        snippet = r["snippet"]
        if total + len(snippet) > settings.WEB_SEARCH_MAX_CHARS:
            break
        web_chunks.append(RetrievedChunk(
            doc_id="web:" + str(r["rank"]),
            page=None,
            snippet=snippet,
            vector_id="",
            score=0.0,
            source="web",
            title=r["title"],
            url=r["url"],
        ))
        total += len(snippet)

    log.info("联网补充 %d 条结果", len(web_chunks))
    return web_chunks


def build_system_prompt(chunks: list[RetrievedChunk]) -> str:
    """把参考片段拼进系统提示词，区分知识库与联网来源。"""
    if not chunks:
        return settings.SYSTEM_PROMPT

    kb_chunks = [c for c in chunks if c.source == "kb"]
    web_chunks = [c for c in chunks if c.source == "web"]

    parts: list[str] = []
    idx = 1

    if kb_chunks:
        lines = []
        for c in kb_chunks:
            src = f"（文档 {c.doc_id}"
            if c.page is not None:
                src += f" 第 {c.page} 页"
            src += "）"
            lines.append(f"[{idx}] {src}\n{c.snippet}")
            idx += 1
        parts.append(
            "【课程知识库资料】以下是本课程知识库的片段，**优先依据它们回答**：\n\n"
            + "\n\n".join(lines)
        )

    if web_chunks:
        lines = []
        for c in web_chunks:
            src = f"（网络来源：{c.title or '网页'}）"
            lines.append(f"[{idx}] {src}\n{c.snippet}")
            idx += 1
        parts.append(
            "【网络检索结果】以下是实时联网查到的信息，"
            "**权威性低于课程资料**，引用时请说明这是网络来源，且不要当作课程内容：\n\n"
            + "\n\n".join(lines)
        )

    return (
        settings.SYSTEM_PROMPT
        + "\n\n"
        + "\n\n".join(parts)
        + "\n\n引用处用 [1][2] 这样的编号标注来源序号。"
          "如果资料不足以回答问题，请如实说明，不要编造。"
    )