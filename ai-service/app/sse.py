# -*- coding: utf-8 -*-
"""SSE 事件序列化（规范 17.5.1）。

事件名与字段严格对齐规范，字段用**驼峰**（与第 6.2 节一致）：
    event: start      data: {"messageId": 9101}
    event: delta      data: {"delta": "..."}
    event: citation   data: {"docId": 1101, "page": 23, "snippet": "...", "vectorId": "uuid"}
    event: error      data: {"code": 3001, "msg": "..."}
    event: done       data: {"messageId": ..., "promptTokens": ..., ...}

注意：
- 一条事件以空行结尾（\\n\\n）；
- data 只允许单行 JSON，绝不能 indent 换行，否则 SSE 解析会拆成多段。
"""
from __future__ import annotations

import json


def sse(event: str, payload: dict) -> str:
    """把一条 SSE 事件编码成字符串。"""
    # ensure_ascii=False 保留中文；separators 去掉多余空格减小体积
    data = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    return f"event: {event}\ndata: {data}\n\n"


def sse_comment(text: str = "keepalive") -> str:
    """SSE 注释帧：客户端会忽略，仅用于保活。"""
    return f": {text}\n\n"