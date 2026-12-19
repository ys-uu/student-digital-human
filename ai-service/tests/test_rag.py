# -*- coding: utf-8 -*-
"""RAG 集成单元测试（不依赖外部服务）。

覆盖：
    1. 查询改写规则
    2. 多路召回合并去重
    3. citation 事件字段格式（规范 17.5.1）
    4. 系统提示词拼装
    5. 检索失败降级（不抛异常）
    6. kb_id 为空时跳过检索

运行：python tests/test_rag.py
"""
import asyncio
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

os.environ.setdefault("JWT_SECRET", "test-secret-key-at-least-32-bytes-long!!")
os.environ.setdefault("INTERNAL_TOKEN", "test-internal-token")
os.environ.setdefault("LLM_API_KEY", "sk-test")

from app.services import rag_service  # noqa: E402
from app.services.query_rewrite import merge_hits, rewrite_queries  # noqa: E402


def test_rewrite():
    print("【1】查询改写")
    cases = [
        ("although 和 but 能一起用吗", ["although", "用法"]),
        ("现在完成时和一般过去时怎么区分", ["区别"]),
        ("被动语态的结构是什么", ["定义", "结构"]),
    ]
    for q, expect_any in cases:
        variants = rewrite_queries(q)
        print(f"  {q}")
        for v in variants:
            print(f"    → {v}")
        assert variants[0] == q, "第一个变体必须是原问题"
        joined = " ".join(variants)
        assert any(e in joined for e in expect_any), f"改写未包含期望词 {expect_any}"
    print("  ✅ 通过\n")


def test_merge():
    print("【2】多路召回合并")
    hits_a = [
        {"id": "u1", "score": 0.7, "payload": {"document_id": 1, "chunk_index": 0}},
        {"id": "u2", "score": 0.6, "payload": {"document_id": 1, "chunk_index": 1}},
    ]
    hits_b = [
        # 与 hits_a 第一项相同块，但分数更低 → 应保留高分并累加 matched_by
        {"id": "u1", "score": 0.5, "payload": {"document_id": 1, "chunk_index": 0}},
        {"id": "u3", "score": 0.8, "payload": {"document_id": 2, "chunk_index": 0}},
    ]
    merged = merge_hits([hits_a, hits_b], top_k=5)
    print(f"  合并后 {len(merged)} 条（去重前 4 条）")
    for m in merged:
        print(f"    doc{m['payload']['document_id']} 块{m['payload']['chunk_index']} "
              f"score={m['score']:.2f} matched_by={m['matched_by']}")
    assert len(merged) == 3, "应去重为 3 条"
    assert merged[0]["score"] == 0.8, "应按得分降序"
    dup = [m for m in merged if m["payload"]["document_id"] == 1 and m["payload"]["chunk_index"] == 0][0]
    assert dup["score"] == 0.7, "重复块应保留最高分"
    assert dup["matched_by"] == 2, "应记录命中 2 路"
    print("  ✅ 通过\n")


def test_citation_format():
    print("【3】citation 字段（规范 17.5.1）")
    chunk = rag_service.RetrievedChunk(
        doc_id="3", page=12, snippet="极限的定义是…",
        vector_id="550e8400-e29b-41d4-a716-446655440000", score=0.8234,
    )
    c = chunk.to_citation()
    print(f"  {c}")
    assert c["docId"] == "3"
    assert c["page"] == 12
    assert c["snippet"]
    assert c["vectorId"] == "550e8400-e29b-41d4-a716-446655440000"
    assert c["score"] == 0.8234
    # 无页码时不应出现 page 字段
    no_page = rag_service.RetrievedChunk("4", None, "x", "u", 0.5).to_citation()
    assert "page" not in no_page, "无页码时不应输出 page"
    print("  ✅ 通过\n")


def test_system_prompt():
    print("【4】系统提示词拼装")
    empty = rag_service.build_system_prompt([])
    assert "参考资料" not in empty, "无检索结果时不应包含参考资料段落"
    print(f"  无检索：{len(empty)} 字（不含参考资料段）")

    chunks = [
        rag_service.RetrievedChunk("3", 12, "极限是……", "u1", 0.8),
        rag_service.RetrievedChunk("4", None, "导数是……", "u2", 0.7),
    ]
    prompt = rag_service.build_system_prompt(chunks)
    print(f"  有检索：{len(prompt)} 字")
    assert "参考资料" in prompt
    assert "[1]" in prompt and "[2]" in prompt
    assert "第 12 页" in prompt, "有页码时应标注"
    assert "文档 4" in prompt
    print("  ✅ 通过\n")


async def test_degrade():
    print("【5】检索失败降级 + kb_id 为空跳过")

    # kb_id 为空 → 直接返回空，不调用任何服务
    result = await rag_service.retrieve("随便问", None)
    assert result == [], "kb_id 为空应返回空列表"
    print("  kb_id 为空 → 返回空列表，未发起检索 ✅")

    # 指向不可达地址 → 应返回空列表而非抛异常
    from app.config import settings
    old = settings.EMBEDDING_URL
    settings.EMBEDDING_URL = "http://127.0.0.1:1"  # 必然连不上
    try:
        result = await rag_service.retrieve("测试问题", "1")
        assert result == [], "检索失败应返回空列表"
        print("  Embedding 不可达 → 返回空列表，未抛异常 ✅")
    finally:
        settings.EMBEDDING_URL = old
    print("  ✅ 通过\n")


def main():
    print("=" * 62)
    test_rewrite()
    test_merge()
    test_citation_format()
    test_system_prompt()
    asyncio.run(test_degrade())
    print("=" * 62)
    print("全部用例通过")


if __name__ == "__main__":
    main()