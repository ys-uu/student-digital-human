# -*- coding: utf-8 -*-
"""ai-service 单元层自测：不依赖真实 Java / Redis / 上游模型。

用 monkeypatch 替换 java_client 与 llm_client，直接驱动 chat_service.stream()，
检查输出 SSE 字节流是否符合规范 17.5.1。

运行：
    python tests/test_ai_service.py
"""
import asyncio
import json
import os
import sys
from pathlib import Path

# 允许直接 python tests/xxx.py 运行
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

# 配置项在 import 时就要求必填，这里先注入测试值
os.environ.setdefault("JWT_SECRET", "test-secret-key-at-least-32-bytes-long!!")
os.environ.setdefault("INTERNAL_TOKEN", "test-internal-token")
os.environ.setdefault("LLM_API_KEY", "sk-test")
os.environ.setdefault("LLM_MODEL", "deepseek-chat")

from app.clients import java_client, llm_client          # noqa: E402
from app.security import CurrentUser                     # noqa: E402
from app.services import chat_service                    # noqa: E402
from app.sse import sse                                  # noqa: E402


def parse_sse(raw: str):
    """按 SSE 规范解析，返回 [(event, data_dict)]。"""
    events = []
    for block in raw.split("\n\n"):
        if not block.strip() or block.startswith(":"):
            continue
        event, data = None, ""
        for line in block.split("\n"):
            if line.startswith("event: "):
                event = line[7:].strip()
            elif line.startswith("data: "):
                data += line[6:]
        if event and data:
            events.append((event, json.loads(data)))
    return events


USER = CurrentUser(user_id="1001", role=1, token="tok")
saved_calls: list[dict] = []


def patch_context(ok: bool = True):
    async def _fetch(session_id, user_id):
        if not ok:
            raise java_client.JavaClientError("无权访问该会话", 403)
        return java_client.ChatContext(
            user_id=user_id, kb_id=None, scene_type=3,
            history=[
                {"senderRole": 1, "msgType": 1, "content": "上一题怎么解？"},
                {"senderRole": 2, "msgType": 1, "content": "先求导再代入。"},
            ],
        )
    java_client.fetch_context = _fetch


async def _save(**kwargs):
    saved_calls.append(kwargs)
    return {"messageId": kwargs.get("client_msg_id")}


java_client.save_messages = _save


def patch_llm(chunks=None, fail: bool = False):
    async def _stream(messages, **kwargs):
        if fail:
            raise llm_client.LLMError("上游模型调用失败")
        for c in chunks:
            yield c
    llm_client.stream_chat_safe = _stream


async def run():
    print("=" * 62)
    print("用例 1：正常流式")
    patch_context(True)
    patch_llm([
        {"delta": "我们先看"},
        {"delta": "这道题的"},
        {"delta": "思路。"},
        {"usage": {"prompt_tokens": 12, "completion_tokens": 34, "total_tokens": 46}},
    ])
    raw = "".join([s async for s in chat_service.stream(
        "9001", "怎么求极限？", 1, None, "cmid-1", USER)])
    ev = parse_sse(raw)
    print("  事件序列:", [e for e, _ in ev])
    assert [e for e, _ in ev] == ["start", "delta", "delta", "delta", "done"], "事件顺序不符"
    assert "".join(d["delta"] for e, d in ev if e == "delta") == "我们先看这道题的思路。"
    done = ev[-1][1]
    assert set(done) == {"messageId", "promptTokens", "completionTokens", "totalTokens",
                         "modelName", "replyDurationMs"}, f"done 字段不符: {set(done)}"
    assert (done["promptTokens"], done["completionTokens"], done["totalTokens"]) == (12, 34, 46)
    assert saved_calls[-1]["status"] == 1 and saved_calls[-1]["fail_reason"] is None
    print("  ✅ done 字段符合规范，落库 status=1")

    print("\n用例 2：上游调用失败")
    saved_calls.clear()
    patch_llm(fail=True)
    raw = "".join([s async for s in chat_service.stream(
        "9001", "怎么求极限？", 1, None, "cmid-2", USER)])
    ev = parse_sse(raw)
    print("  事件序列:", [e for e, _ in ev])
    assert [e for e, _ in ev] == ["start", "error"], "失败时应为 start + error"
    assert ev[-1][1]["code"] == 3001, f"错误码应为 3001，实际 {ev[-1][1]['code']}"
    assert saved_calls[-1]["status"] == 0 and saved_calls[-1]["fail_reason"]
    print("  ✅ error.code=3001，失败仍落库 status=0（可审计）")

    print("\n用例 3：会话越权（403）")
    saved_calls.clear()
    patch_context(False)
    patch_llm([{"delta": "x"}])
    raw = "".join([s async for s in chat_service.stream(
        "9001", "hi", 1, None, "cmid-3", USER)])
    ev = parse_sse(raw)
    print("  事件序列:", [e for e, _ in ev], "| code:", ev[0][1]["code"])
    assert [e for e, _ in ev] == ["error"], "越权不应发 start"
    assert ev[0][1]["code"] == 1004
    assert not saved_calls, "越权不应落库"
    print("  ✅ 越权在调用模型前拦下，未打上游、未落库")

    print("\n用例 4：SSE 编码格式")
    one = sse("delta", {"delta": "含\n换行 和 \"引号\" 的中文"})
    assert one.endswith("\n\n"), "必须以空行结尾"
    assert one.count("\n\n") == 1, "data 内不能出现空行，否则会被拆成两个事件"
    data_lines = [ln for ln in one.split("\n") if ln.startswith("data: ")]
    assert len(data_lines) == 1, "data 必须单行"
    assert json.loads(data_lines[0][6:])["delta"] == "含\n换行 和 \"引号\" 的中文"
    print("  ✅ 换行/引号被 JSON 转义，仍是单行 data")

    print("\n用例 5：消息构造（角色映射 + 系统提示词）")
    msgs = chat_service._build_messages(
        [{"senderRole": 1, "content": "学生问"}, {"senderRole": 2, "content": "老师答"},
         {"senderRole": 2, "content": "   "}],
        "新问题")
    assert msgs[0]["role"] == "system"
    assert [m["role"] for m in msgs[1:]] == ["user", "assistant", "user"]
    assert msgs[-1]["content"] == "新问题"
    print("  ✅ senderRole 1→user / 2→assistant，空内容被丢弃")

    print("=" * 62)
    print("全部用例通过")


if __name__ == "__main__":
    asyncio.run(run())
