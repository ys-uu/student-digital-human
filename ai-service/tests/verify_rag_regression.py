# -*- coding: utf-8 -*-
"""回归验证：确认加联网搜索后，知识库检索仍然正常。"""
import json
import sys
import time
import urllib.error
import urllib.request

JAVA = "http://127.0.0.1:8080"
AI = "http://127.0.0.1:8000"
UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")


def req(url, method="GET", body=None, headers=None):
    data = json.dumps(body).encode("utf-8") if body is not None else None
    h = {"Content-Type": "application/json", "User-Agent": UA,
         "Origin": "http://localhost:5173", **(headers or {})}
    r = urllib.request.Request(url, data=data, method=method, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return json.loads(e.read().decode("utf-8", "ignore") or "{}")


def stream(body, token, sid):
    r = urllib.request.Request(
        f"{AI}/api/v1/ai/chat/sessions/{sid}/stream",
        data=json.dumps(body).encode("utf-8"), method="POST",
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {token}"})
    events, buf = [], ""
    with urllib.request.urlopen(r, timeout=180) as resp:
        for chunk in resp:
            buf += chunk.decode("utf-8", "ignore")
            while "\n\n" in buf:
                block, buf = buf.split("\n\n", 1)
                if not block.strip() or block.startswith(":"):
                    continue
                ev, data = None, ""
                for line in block.split("\n"):
                    if line.startswith("event: "):
                        ev = line[7:].strip()
                    elif line.startswith("data: "):
                        data += line[6:]
                if ev and data:
                    events.append((ev, json.loads(data)))
    return events


res = req(f"{JAVA}/api/v1/auth/login", "POST",
          {"username": "S001", "password": "123456", "loginType": 1})
if res.get("code") != 200:
    print("登录失败:", res.get("msg"))
    sys.exit(1)
token = res["data"]["accessToken"]
H = {"Authorization": f"Bearer {token}"}

print("=" * 70)
print("回归测试：知识库检索（联网关闭状态下）")
print("=" * 70)

cases = [
    ("被动语态的结构是什么", True, "应命中文档"),
    ("怎么提高阅读速度", True, "应命中文档"),
    ("吴贞东是谁", False, "知识库无、联网关闭 → 应无引用"),
]

ok = 0
for q, expect_cite, note in cases:
    s = req(f"{JAVA}/api/v1/chat/sessions", "POST",
            {"courseId": 1, "sceneType": 3, "title": "回归-" + q[:8], "kbId": 1}, H)
    sid = s["data"]["sessionId"]
    ev = stream({"content": q, "msgType": 1,
                 "clientMsgId": "reg-" + str(int(time.time()))}, token, sid)
    cites = [d for e, d in ev if e == "citation"]
    ans = "".join(d.get("delta", "") for e, d in ev if e == "delta")
    kinds = [e for e, _ in ev]

    passed = (len(cites) > 0) == expect_cite and len(ans) > 0
    print(f"\n「{q}」")
    print(f"  事件: {kinds[0]}...{kinds[-1]}  引用 {len(cites)} 条  回答 {len(ans)} 字")
    for c in cites:
        print(f"    · source={c.get('source')} doc={c.get('docId')} score={c.get('score')}")
    print(f"  {'✅ 通过' if passed else '❌ 失败'}（{note}）")
    if passed:
        ok += 1

print("\n" + "=" * 70)
print(f"结果：{ok}/{len(cases)} 通过")
print("说明：第 3 条预期无引用，因为联网搜索默认关闭且知识库里没有该人名。")
sys.exit(0 if ok == len(cases) else 1)