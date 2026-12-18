# -*- coding: utf-8 -*-
"""联网搜索单元测试（不依赖外部 API）。

覆盖：
    1. should_search() 触发条件
    2. 开关关闭时 search() 返回空
    3. 未配置 Key 时返回空
    4. 提示词区分知识库与网络来源
    5. citation 事件携带 source 字段
    6. 联网失败不影响主流程（返回空）
"""
import asyncio
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

os.environ.setdefault("JWT_SECRET", "test-secret-key-at-least-32-bytes-long!!")
os.environ.setdefault("INTERNAL_TOKEN", "test-internal-token")
os.environ.setdefault("LLM_API_KEY", "sk-test")

from app.clients import web_search_client as wsc  # noqa: E402
from app.config import settings  # noqa: E402
from app.services import rag_service  # noqa: E402


def test_should_search():
    print("【1】触发条件判断")
    settings.WEB_SEARCH_ENABLED = True
    try:
        cases = [
            ("吴贞东是谁", True),
            ("今天北京的天气怎么样", True),
            ("2026年世界杯在哪个国家举办", True),
            ("请帮我写一段冒泡排序代码", False),
            ("好", False),  # 太短
            ("although 和 but 能一起用吗", False),  # 语法问题，不该联网
        ]
        for q, expect in cases:
            got = wsc.should_search(q)
            mark = "✅" if got == expect else "❌"
            print(f"  {mark} 「{q}」→ {got}（期望 {expect}）")
            assert got == expect, f"判断错误: {q}"

        # 开关关闭时一律不触发
        settings.WEB_SEARCH_ENABLED = False
        assert not wsc.should_search("吴贞东是谁"), "开关关闭时不应触发"
        print("  ✅ 开关关闭时不触发")
    finally:
        settings.WEB_SEARCH_ENABLED = False
    print("  通过\n")


async def test_search_disabled():
    print("【2】开关/Key 缺失时返回空")

    settings.WEB_SEARCH_ENABLED = False
    r = await wsc.search("测试")
    assert r == [], "开关关闭应返回空"
    print("  ✅ 开关关闭 → 返回空列表")

    settings.WEB_SEARCH_ENABLED = True
    old_key = settings.WEB_SEARCH_API_KEY
    settings.WEB_SEARCH_API_KEY = ""
    try:
        r = await wsc.search("测试")
        assert r == [], "未配 Key 应返回空"
        print("  ✅ 未配 Key → 返回空列表")
    finally:
        settings.WEB_SEARCH_API_KEY = old_key
        settings.WEB_SEARCH_ENABLED = False
    print("  通过\n")


async def test_search_failure():
    print("【3】联网失败降级（不抛异常）")
    settings.WEB_SEARCH_ENABLED = True
    settings.WEB_SEARCH_API_KEY = "fake-key-for-test"
    old_provider = settings.WEB_SEARCH_PROVIDER
    settings.WEB_SEARCH_PROVIDER = "nonexistent"
    try:
        r = await wsc.search("测试")
        assert r == [], "未知供应商应返回空"
        print("  ✅ 未知供应商 → 返回空列表，未抛异常")
    finally:
        settings.WEB_SEARCH_PROVIDER = old_provider
        settings.WEB_SEARCH_ENABLED = False
        settings.WEB_SEARCH_API_KEY = ""
    print("  通过\n")


def test_prompt_mixed():
    print("【4】提示词区分两种来源")
    kb = rag_service.RetrievedChunk("3", 12, "极限的定义是……", "u1", 0.8, source="kb")
    web = rag_service.RetrievedChunk(
        "web:1", None, "某百科显示……", "", 0.0,
        source="web", title="某百科", url="https://example.com/a",
    )

    prompt = rag_service.build_system_prompt([kb, web])
    assert "【课程知识库资料】" in prompt
    assert "【网络检索结果】" in prompt
    assert "优先依据它们回答" in prompt
    assert "权威性低于课程资料" in prompt
    print(f"  混合来源提示词 {len(prompt)} 字")
    print("  ✅ 同时包含知识库段与网络段")

    only_web = rag_service.build_system_prompt([web])
    assert "【网络检索结果】" in only_web
    assert "【课程知识库资料】" not in only_web
    print("  ✅ 仅网络来源时不含知识库段")
    print("  通过\n")


def test_citation_source():
    print("【5】citation 带 source 字段")
    kb = rag_service.RetrievedChunk("3", 12, "s", "u", 0.8, source="kb").to_citation()
    assert kb["source"] == "kb"
    print(f"  知识库: source={kb['source']}")

    web = rag_service.RetrievedChunk(
        "web:1", None, "s", "", 0.0, source="web",
        title="某百科", url="https://example.com",
    ).to_citation()
    assert web["source"] == "web"
    assert web["title"] == "某百科"
    assert web["url"] == "https://example.com"
    assert "page" not in web
    print(f"  网络: source={web['source']} title={web['title']}")
    print("  通过\n")


async def test_retrieve_with_web_off():
    print("【6】联网关闭时 retrieve_with_web 行为不变")
    settings.WEB_SEARCH_ENABLED = False
    # kb_id 为空 → 直接空；且不触发联网
    r = await rag_service.retrieve_with_web("吴贞东是谁", None)
    assert r == [], "kb 为空且联网关闭应返回空"
    print("  ✅ kb_id 为空 + 联网关闭 → 返回空，未发起任何调用")
    print("  通过\n")


def main():
    print("=" * 62)
    test_should_search()
    asyncio.run(test_search_disabled())
    asyncio.run(test_search_failure())
    test_prompt_mixed()
    test_citation_source()
    asyncio.run(test_retrieve_with_web_off())
    print("=" * 62)
    print("全部用例通过")


if __name__ == "__main__":
    main()