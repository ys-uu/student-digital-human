# -*- coding: utf-8 -*-
"""检索侧工具：查询改写 + 多路召回合并。

为什么需要查询改写：
    实测发现，同一个知识点用不同问法，检索得分差异很大：
        "although 和 but 能一起用吗"        → 0.431（排序对，但分数卡在阈值边缘）
        "although 与 but 不能同时使用"      → 0.550
        "让步状语从句 although 用法"        → 0.715
    原因是 bge-small-zh（512 维、约 24M 参数）对「口语化提问 ↔ 教材陈述句」
    的语义鸿沟把握不足。查询改写把口语问题转成更接近教材表述的形式，
    能显著改善召回质量，且**不需要重建索引**。

策略：规则改写（无额外 LLM 调用，成本为零）
    1. 口语化提问词 → 书面表述（"能一起用吗" → "用法 规则"）
    2. 疑问句式 → 陈述式关键词（"怎么" / "为什么" / "什么是" 剥离）
    3. 提取术语增强（保留英文术语 + 中文术语，去掉虚词）
    4. 多路召回：原问题 + 各改写变体，分别检索后按 (document_id, chunk_index) 去重，
       每个块取最高分作为最终得分
"""
from __future__ import annotations

import logging
import re

log = logging.getLogger(__name__)

# 口语 → 书面 的替换表（针对学习问答场景）
_SPOKEN_TO_WRITTEN = [
    (r"能一起用吗|可以一起用吗|能不能一起用", "用法 规则 限制"),
    (r"怎么用|如何使用|咋用", "用法 使用规则"),
    (r"有什么区别|怎么区分|区别在哪|有啥不同", "区别 对比 差异"),
    (r"是什么意思|是啥意思|什么意思", "定义 含义"),
    (r"是什么|什么是", "定义"),
    (r"怎么办|如何|怎样", "方法 步骤"),
    (r"为什么|为何", "原因"),
    (r"举个例子|举例|例子", "举例 示例"),
    (r"有哪些|有什么", "分类 类型"),
    (r"对不对|对吗", "正确性 判定"),
    (r"考试|考点|高考|中考", "考点 高频"),
]

# 疑问词与虚词：改写变体里剥离，避免干扰向量
_STOP_PATTERNS = [
    r"请问", r"我想知道", r"能不能", r"可不可以", r"麻烦", r"帮我",
    r"吗[？?]?$", r"呢[？?]?$", r"啊[？?]?$", r"[？?]", r"的", r"了", r"是",
]

# 英文术语：保留原样（bge 对英文术语较敏感，是重要的锚点）
_EN_TERM = re.compile(r"[A-Za-z][A-Za-z0-9'\-]{1,}")


def _strip_stopwords(text: str) -> str:
    out = text
    for pat in _STOP_PATTERNS:
        out = re.sub(pat, " ", out)
    return re.sub(r"\s+", " ", out).strip()


def rewrite_queries(question: str, max_variants: int = 3) -> list[str]:
    """生成检索变体，第一个永远是原问题。

    返回去重后的列表，长度 1~max_variants。
    """
    variants: list[str] = [question.strip()]

    # 变体 1：口语 → 书面替换
    written = question
    for pattern, replacement in _SPOKEN_TO_WRITTEN:
        written = re.sub(pattern, " " + replacement + " ", written)
    written = _strip_stopwords(written)
    if written and written not in variants:
        variants.append(written)

    # 变体 2：术语聚焦——英文术语 + 中文实词，去掉全部疑问成分
    terms = _EN_TERM.findall(question)
    zh_terms = re.findall(r"[\u4e00-\u9fa5]{2,}", _strip_stopwords(question))
    # 取较长的中文词更可能是术语
    zh_terms.sort(key=len, reverse=True)
    term_query = " ".join(terms + zh_terms[:4]).strip()
    if term_query and term_query not in variants:
        variants.append(term_query)

    result = variants[:max_variants]
    log.debug("查询改写：%s → %s", question, result)
    return result


def merge_hits(hit_lists: list[list[dict]], top_k: int) -> list[dict]:
    """多路召回合并：按 (document_id, chunk_index) 去重，取最高分。

    Args:
        hit_lists: 每路召回的检索结果列表
        top_k: 合并后返回条数
    Returns:
        按得分降序排列的结果列表，第 i 项带 matched_by 字段标明命中路径数
    """
    best: dict[tuple, dict] = {}
    for hits in hit_lists:
        for hit in hits:
            payload = hit.get("payload") or {}
            key = (payload.get("document_id"), payload.get("chunk_index"))
            prev = best.get(key)
            if prev is None:
                item = dict(hit)
                item["matched_by"] = 1
                best[key] = item
            else:
                prev["matched_by"] = prev.get("matched_by", 1) + 1
                if hit["score"] > prev["score"]:
                    # 保留更高分，但命中次数叠加
                    matched = prev["matched_by"]
                    item = dict(hit)
                    item["matched_by"] = matched
                    best[key] = item

    merged = sorted(best.values(), key=lambda h: h["score"], reverse=True)
    return merged[:top_k]