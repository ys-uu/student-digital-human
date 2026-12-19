# -*- coding: utf-8 -*-
"""联网搜索客户端（可选增强，默认关闭）。

定位：
    这是 RAG 的**降级增强**，不是主路径。知识库检索未命中时，
    才尝试联网补充。任何失败都不影响对话（静默降级）。

支持的供应商（都是国内可访问、OpenAI 风格统一的 REST 接口）：
    · bocha   博查搜索  https://api.bochaai.com/v1/web-search
    · serper  Google 代理 https://google.serper.dev/search

配置：
    WEB_SEARCH_ENABLED   总开关（默认 false，答辩断网时保持关闭）
    WEB_SEARCH_PROVIDER  bocha / serper
    WEB_SEARCH_API_KEY   供应商 Key
    WEB_SEARCH_TIMEOUT   超时秒数（默认 5，避免拖慢对话）

设计约束（与设计方案.md:127 一致）：
    "答辩教室可能断网" —— 因此默认关闭，且失败绝不影响主流程。
"""
from __future__ import annotations

import logging

import httpx

from ..config import settings

log = logging.getLogger(__name__)


class WebSearchError(Exception):
    """联网搜索失败。"""


def _to_result(title: str, url: str, snippet: str, rank: int) -> dict:
    return {
        "title": (title or "").strip()[:200],
        "url": (url or "").strip()[:500],
        "snippet": (snippet or "").strip()[:1000],
        "rank": rank,
    }


async def _search_bocha(query: str, api_key: str) -> list[dict]:
    """博查搜索：中文场景效果好，返回结构简单。"""
    url = "https://api.bochaai.com/v1/web-search"
    payload = {"query": query, "summary": True, "count": settings.WEB_SEARCH_MAX_RESULTS}
    headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}

    async with httpx.AsyncClient(timeout=settings.WEB_SEARCH_TIMEOUT) as client:
        resp = await client.post(url, json=payload, headers=headers)

    if resp.status_code >= 400:
        raise WebSearchError(f"博查返回 {resp.status_code}")

    body = resp.json()
    pages = (body.get("data") or {}).get("webPages", {}).get("value") or []
    results = []
    for i, item in enumerate(pages):
        results.append(_to_result(
            item.get("name"), item.get("url"),
            item.get("summary") or item.get("snippet"), i + 1,
        ))
    return results


async def _search_serper(query: str, api_key: str) -> list[dict]:
    """Serper：Google 结果代理，英文场景好。"""
    url = "https://google.serper.dev/search"
    payload = {"q": query, "num": settings.WEB_SEARCH_MAX_RESULTS}
    headers = {"X-API-KEY": api_key, "Content-Type": "application/json"}

    async with httpx.AsyncClient(timeout=settings.WEB_SEARCH_TIMEOUT) as client:
        resp = await client.post(url, json=payload, headers=headers)

    if resp.status_code >= 400:
        raise WebSearchError(f"Serper 返回 {resp.status_code}")

    body = resp.json()
    results = []
    for i, item in enumerate(body.get("organic") or []):
        results.append(_to_result(
            item.get("title"), item.get("link"),
            item.get("snippet"), i + 1,
        ))
    return results


_PROVIDERS = {
    "bocha": _search_bocha,
    "serper": _search_serper,
}


async def search(query: str) -> list[dict]:
    """执行联网搜索；失败返回空列表，绝不抛异常给上层。

    返回：[{"title": ..., "url": ..., "snippet": ..., "rank": n}]
    """
    if not settings.WEB_SEARCH_ENABLED:
        return []

    api_key = settings.WEB_SEARCH_API_KEY
    if not api_key:
        log.warning("联网搜索已启用但未配置 WEB_SEARCH_API_KEY，跳过")
        return []

    provider = (settings.WEB_SEARCH_PROVIDER or "bocha").lower()
    fn = _PROVIDERS.get(provider)
    if fn is None:
        log.warning("不支持的搜索供应商 provider=%s，跳过", provider)
        return []

    try:
        results = await fn(query, api_key)
    except httpx.HTTPError as exc:
        # 断网是预期场景（答辩教室），只记 WARN 不记 ERROR
        log.warning("联网搜索不可达（可能断网）query=%s", query[:50], exc_info=exc)
        return []
    except WebSearchError as exc:
        log.warning("联网搜索失败 query=%s reason=%s", query[:50], exc)
        return []
    except Exception as exc:  # noqa: BLE001
        log.error("联网搜索未预期异常 query=%s", query[:50], exc_info=exc)
        return []

    log.info("联网搜索命中 %d 条 query=%s", len(results), query[:50])
    return [r for r in results if r["snippet"]]


def should_search(question: str) -> bool:
    """判断是否值得联网搜索。

    只在「知识库未命中」且「问题像事实查询」时才联网，
    避免每个问题都触发外部调用（成本 + 延迟）。
    """
    if not settings.WEB_SEARCH_ENABLED:
        return False

    q = question.strip()
    if len(q) < 4:
        return False

    # 明显的事实查询意图
    fact_markers = (
        "是谁", "是什么人", "哪一年", "什么时候", "多少钱", "多少",
        "哪里", "哪儿", "哪个", "最新", "现在", "目前", "今年",
        "新闻", "进展", "发布", "上市", "股价", "天气", "比赛", "比分",
    )
    if any(m in q for m in fact_markers):
        return True

    # 专有名词型问题：短句 + 含引号/书名号，通常是查人查物
    if len(q) <= 20 and ('"' in q or "“" in q or "《" in q):
        return True

    return False