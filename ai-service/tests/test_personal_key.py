"""Exercise per-request credentials without contacting a model provider."""
import asyncio
import json
import os
from unittest.mock import AsyncMock, patch

import httpx

os.environ.update(JWT_SECRET="a"*48, INTERNAL_TOKEN="b"*48, LLM_API_KEY="",
                  LLM_BASE_URL="https://example.invalid", WEB_SEARCH_ENABLED="false")
from app.main import app
from app.security import CurrentUser
from app.clients import java_client
from app.routers import chat_stream

async def run():
    client_type = httpx.AsyncClient
    keys = {"first": "sk-demo-first", "second": "sk-demo-second"}
    seen = []

    async def respond(request):
        assert str(request.url) == "https://api.deepseek.com/v1/chat/completions"
        msg = json.loads(request.content)["messages"][-1]["content"]
        assert request.headers["Authorization"] == "Bearer " + keys[msg]
        seen.append(msg)
        await asyncio.sleep(0)
        return httpx.Response(200, text='data: {"choices":[{"delta":{"content":"OK"}}]}\n\ndata: [DONE]\n\n')

    def upstream(**kwargs):
        return client_type(transport=httpx.MockTransport(respond), **kwargs)

    context = java_client.ChatContext("1", None, 1, [])
    async with client_type(transport=httpx.ASGITransport(app=app), base_url="http://test") as c:
        async def send(msg, key):
            return await c.post("/api/v1/ai/chat/sessions/1/stream",
                headers={"X-DeepSeek-Key": key} if key else {},
                json={"content":msg, "clientMsgId":msg})
        with patch.object(chat_stream,"current_user",return_value=CurrentUser("1",1,"demo")), \
             patch.object(java_client,"fetch_context",AsyncMock(return_value=context)), \
             patch.object(java_client,"save_messages",AsyncMock()) as save, \
             patch.object(httpx,"AsyncClient",upstream):
            assert (await send("none",None)).status_code == 400
            assert (await send("bad","invalid")).status_code == 400
            replies = await asyncio.gather(*(send(m,k) for m,k in keys.items()))
            assert sorted(seen) == sorted(keys)
            assert all("event: done" in r.text for r in replies)
            assert save.await_count == 2
            for k in keys.values():
                assert k not in str(save.await_args_list)
                assert all(k not in r.text for r in replies)
    print("Personal key tests passed")

if __name__ == "__main__":
    asyncio.run(run())
