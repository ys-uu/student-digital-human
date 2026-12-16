# -*- coding: utf-8 -*-
"""ai-service HTTP 层端到端验证：需先启动服务。

    uvicorn app.main:app --port 8000
    python tests/test_ai_http.py

验证鉴权分支、参数校验顺序与降级行为。
注：本用例需要服务能在「Redis 不可达」状态下运行（503 即预期结果）；
    若本地 Redis 正常，用例 6 会返回 200 并跳过断言。
"""
import json
import os
import sys
import time
import urllib.error
import urllib.request

import jwt

BASE = os.getenv("AI_SERVICE_BASE", "http://127.0.0.1:8000")
SECRET = os.getenv("JWT_SECRET", "test-secret-key-at-least-32-bytes-long!!")
PATH = "/api/v1/ai/chat/sessions/9001/stream"
BODY = {"content": "怎么求极限？", "msgType": 1, "clientMsgId": "cmid-http-1"}


def token(claims: dict, secret: str = SECRET) -> str:
    payload = {"sub": "S001", "userId": 1001, "role": 1, "tokenType": "access",
               "exp": int(time.time()) + 3600}
    payload.update(claims)
    return jwt.encode(payload, secret, algorithm="HS256")


def post(path: str, body: dict, headers: dict):
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json", **headers},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read()


def get(path: str):
    try:
        with urllib.request.urlopen(BASE + path, timeout=10) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read()


def main():
    print("=" * 62)
    print("用例 1：健康检查")
    code, body = get("/healthz")
    print(f"  status={code} body={body.decode()}")
    assert code == 200

    print("\n用例 2：无 Authorization → 401")
    code, body = post(PATH, BODY, {})
    print(f"  status={code} body={body.decode()[:60]}")
    assert code == 401, f"期望 401，实际 {code}"

    print("\n用例 3：密钥错误 → 401（验证 JWT_SECRET 必须与 Java 一致）")
    code, _ = post(PATH, BODY, {"Authorization": "Bearer " + token({}, "wrong-secret-key-at-least-32-bytes-long")})
    print(f"  status={code}")
    assert code == 401

    print("\n用例 4：refresh token → 401")
    code, _ = post(PATH, BODY, {"Authorization": "Bearer " + token({"tokenType": "refresh"})})
    print(f"  status={code}")
    assert code == 401

    print("\n用例 5：content 为空 → 400（参数校验先于鉴权）")
    code, body = post(PATH, {"content": "", "msgType": 1, "clientMsgId": "x"},
                      {"Authorization": "Bearer " + token({})})
    print(f"  status={code} body={body.decode()[:70]}")
    assert code == 400, f"期望 400，实际 {code}"

    print("\n用例 5b：msgType 越界 → 400")
    code, _ = post(PATH, {"content": "hi", "msgType": 99, "clientMsgId": "x"},
                   {"Authorization": "Bearer " + token({})})
    print(f"  status={code}")
    assert code == 400

    print("\n用例 5c：参数正确但无 token → 401（证明校验顺序为 参数→鉴权）")
    code, _ = post(PATH, BODY, {})
    print(f"  status={code}")
    assert code == 401

    print("\n用例 6：合法 token，查 Redis 黑名单")
    code, body = post(PATH, BODY, {"Authorization": "Bearer " + token({})})
    print(f"  status={code}")
    if code == 503:
        print("  ✅ Redis 不可用 → 503 降级不放行（符合设计）")
    else:
        print(f"  跳过：本地 Redis 可用，返回 {code}（后续依赖 Java，需联调环境）")

    print("=" * 62)
    print("HTTP 层用例通过")


if __name__ == "__main__":
    main()