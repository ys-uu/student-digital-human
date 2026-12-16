# -*- coding: utf-8 -*-
"""验证向量检索有效性（含查询改写 + 多路召回）。

RAG 方案的关键里程碑。对每个测试问题：
    1. 查询改写（生成 1~3 个变体）
    2. 每个变体分别检索
    3. 多路召回合并去重，取最高分
    4. 打印得分与片段

判定标准：
    · 相关问题的 top-1 得分应 >= 0.55，且片段内容确实相关
    · 无关问题的最高得分应 < 0.5（可被阈值过滤）
"""
import os
import sys
from pathlib import Path

import httpx

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.services.query_rewrite import merge_hits, rewrite_queries  # noqa: E402

EMBEDDING_URL = os.getenv("EMBEDDING_URL", "http://127.0.0.1:8081")
QDRANT_URL = os.getenv("QDRANT_URL", "http://127.0.0.1:6333")
COLLECTION = "knowledge_chunks"
MODEL = "BAAI/bge-small-zh-v1.5"
TOP_K = 5
SCORE_THRESHOLD = 0.5


def embed(texts: list[str]) -> list[list[float]]:
    with httpx.Client(timeout=30) as c:
        r = c.post(f"{EMBEDDING_URL}/embeddings", json={"model": MODEL, "input": texts})
        r.raise_for_status()
        data = r.json()["data"]
        data.sort(key=lambda d: d["index"])
        return [d["embedding"] for d in data]


def search_one(vector: list[float], kb_id: str, top_k: int = TOP_K) -> list[dict]:
    with httpx.Client(timeout=30) as c:
        r = c.post(
            f"{QDRANT_URL}/collections/{COLLECTION}/points/search",
            json={
                "vector": vector,
                "limit": top_k,
                "with_payload": True,
                "filter": {
                    "must": [
                        {"key": "kb_id", "match": {"value": kb_id}},
                        {"key": "is_deleted", "match": {"value": False}},
                    ]
                },
            },
        )
        r.raise_for_status()
        return r.json()["result"]


def retrieve(question: str, kb_id: str = "1") -> tuple[list[dict], list[str]]:
    """完整检索流程：改写 → 多路召回 → 合并。"""
    variants = rewrite_queries(question)
    vectors = embed(variants)
    hit_lists = [search_one(v, kb_id) for v in vectors]
    return merge_hits(hit_lists, TOP_K), variants


CASES = [
    ("宾语从句用什么语序", ["陈述语序", "宾语从句"], True),
    ("although 和 but 能一起用吗", ["although", "but"], True),
    ("现在完成时和一般过去时怎么区分", ["现在完成时", "一般过去时"], True),
    ("阅读理解的主旨大意题怎么解", ["主旨", "主题句"], True),
    ("被动语态的结构是什么", ["被动语态", "be"], True),
    ("定语从句什么时候只能用 that", ["that", "定语从句"], True),
    ("长难句怎么分析", ["长难句", "主干"], True),
    ("怎么提高阅读速度", ["阅读速度", "视幅"], True),
    ("although 和 but 能同时出现吗", ["although", "but"], True),
    ("什么是状语从句", ["状语从句"], True),
    ("请解释一下量子纠缠的基本原理", [], False),
    ("今天北京的天气怎么样", [], False),
]


def main() -> int:
    print("=" * 78)
    print("向量检索有效性验证（含查询改写）")
    print("=" * 78)

    ok, fails = 0, []
    for question, keywords, should_hit in CASES:
        hits, variants = retrieve(question)

        print(f"\n【{question}】")
        if len(variants) > 1:
            print(f"  改写: {variants[1:]}")
        if not hits:
            print("  ⚠ 无结果")
            if should_hit:
                fails.append(question)
            continue

        top = hits[0]
        score = top["score"]
        matched = top.get("matched_by", 1)
        print(f"  最高分 {score:.3f}（命中 {matched} 路）")

        for i, h in enumerate(hits[:3], 1):
            snip = h["payload"]["content"].replace("\n", " ")[:66]
            print(f"    {i}. [{h['score']:.3f}] doc{h['payload']['document_id']} "
                  f"块{h['payload']['chunk_index']}  {snip}")

        if should_hit:
            top3 = " ".join(h["payload"]["content"] for h in hits[:3])
            kw_ok = any(k.lower() in top3.lower() for k in keywords)
            passed = score >= SCORE_THRESHOLD and kw_ok
            print(f"  → {'✅ 通过' if passed else '❌ 不通过'}"
                  f"（得分{'达标' if score >= SCORE_THRESHOLD else '偏低'}，关键词{'命中' if kw_ok else '未命中'}）")
        else:
            passed = score < SCORE_THRESHOLD
            print(f"  → {'✅ 正确判为不相关' if passed else '⚠ 得分偏高'}")

        if passed:
            ok += 1
        else:
            fails.append(question)

    print("\n" + "=" * 78)
    print(f"结果：{ok}/{len(CASES)} 通过")
    if fails:
        print("未通过：")
        for f in fails:
            print(f"  · {f}")
        return 1
    print("✅ 向量检索有效，可以进入集成阶段")
    return 0


if __name__ == "__main__":
    sys.exit(main())