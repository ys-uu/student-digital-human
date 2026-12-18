# 组员 B · 数字人 AI 答疑（接第三方 API + SSE）实现方案

> 依据：`docs/五人模块分工与验收计划(全员).md` 第 4 章、`docs/api-docs/...API接口文档` 第 6 / 17.5.1 / 17.6 / 17.7 章
> 结论先说：**规范不允许"前端直连第三方 API"**。正确做法是**前端只连自家 `/api/v1/ai/...`，由 Python `ai-service` 服务端转发第三方 API，再把上游流式响应转成规范定义的 SSE 事件**。本文按这个口径给完整落地方案。

---

## 0. 一句话架构

```
浏览器 ──POST /api/v1/ai/chat/sessions/{sid}/stream──▶ Nginx ──▶ ai-service:8000 (FastAPI)
                                                                     │
                                                                     ├─ 验 JWT（本地 HS256）+ 查 Redis 黑名单
                                                                     ├─ GET  /internal/chat/sessions/{sid}/context   ─▶ Java:8080
                                                                     ├─ 调第三方大模型 API（stream=true）
                                                                     └─ POST /internal/chat/messages（流结束落库）    ─▶ Java:8080
浏览器 ◀────────────── SSE: start / delta / citation / done / error ──┘
```

**为什么必须这么做**（三条硬约束，全部来自现有规范）：

1. **路径固定**：`nginx.conf:88` 已经写好 `location /api/v1/ai/ → ai-service:8000`，并且配了 SSE 必需的 `proxy_buffering off` / `proxy_read_timeout 300s`（`nginx.conf:95-109`）。第三方 API 用不了这个路径。
2. **鉴权固定**：规范 17.7 要求 Python **本地验签 HS256**，claims 为 `sub`/`userId`/`role`/`tokenType`，并查 Redis `ai_tutor:auth:blacklist:{token}`（`RedisKeys.java:16`）。如果前端直连第三方，JWT 和黑名单校验就形同虚设，退出登录后仍能继续调用。
3. **落库固定**：规范 17.5.1 要求"结束后自动回调 17.6.2 落库，前端无需单独调用落库接口"。只有服务端持有完整回答，才能写 `chat_message` 和 `ai_usage_log`（记录 token 用量）。

> 前端直连第三方还有一个隐性风险：API Key 会暴露在浏览器里，任何人按 F12 就能拿走。

---

## 1. 项目现状（已核对代码）

| 项 | 状态 | 位置 |
| --- | --- | --- |
| `ai-service` 目录 | ❌ **不存在**，需从零搭 | — |
| Java `chat` / `avatar` 模块 | ❌ **不存在**（`module/` 下只有 auth/course/homework 等 17 个模块） | — |
| `avatar_config` / `chat_session` / `chat_message` 表 | ✅ 已建 | `docs/sql/ai_tutor.sql:274/294/322` |
| `ai_usage_log` 表 | ✅ 已建 | `docs/sql/v1.3_rag_increment.sql:82` |
| Nginx `/api/v1/ai/` 路由 | ✅ 已配好，含 SSE 参数 | `nginx/nginx.conf:88-110` |
| Redis 黑名单 key 格式 | ✅ `ai_tutor:auth:blacklist:%s` | `common/RedisKeys.java:16` |
| JWT 密钥 | ✅ `jwt.secret` ← 环境变量 `JWT_SECRET` | `application-dev.yaml:13` |
| Embedding 服务 | ✅ Infinity，bge-small-zh-v1.5，**512 维** | compose `embedding`，容器端口 7997 |
| Qdrant | ✅ 已有容器 | compose `qdrant`，6333 |

**关键结论：B 的工作量比想象的大——`ai-service` 和 Java 的 chat 模块都得从零写。** 但表、路由、鉴权约定、向量服务都已经就绪，这些是最大的拦路虎，已经有人铺好了。

---

## 2. 第一步：Java 侧（先做，因为 Python 依赖它）

Python 要在流式开始前拿到会话上下文，结束后落库。这两件事都在 Java。**建议先做 Java 的两个 `/internal` 接口 + 4 个公开接口，Python 才能联调。**

### 2.1 新建模块

```
backend/src/main/java/com/edu/aitutor/module/chat/
├─ controller/
│  ├─ DigitalHumanController.java   # 第 5 章
│  ├─ ChatSessionController.java    # 6.1 / 6.3 / 6.4 / 6.5 / 6.6
│  └─ InternalChatController.java   # 17.6.1 / 17.6.2
├─ entity/   AvatarConfig, ChatSession, ChatMessage
├─ mapper/   AvatarConfigMapper, ChatSessionMapper, ChatMessageMapper
├─ service/  DigitalHumanService, ChatSessionService
└─ dto/      ChatContextVO, SaveMessagesDTO, ...
```

### 2.2 公开接口（前端调 Java，走 Nginx 非 ai 路径）

| 接口 | 规范 | 要点 |
| --- | --- | --- |
| `GET /api/v1/digital-human/config` | 5.1 | 查 `avatar_config`，`user_id=0` 时返回系统默认模板 |
| `PUT /api/v1/digital-human/config` | 5.2 | 只能改自己的，`speech_rate` 校验 0.50~2.00 |
| `GET /api/v1/digital-human/greeting` | 5.3 | 结合今日任务/连击/疲劳度生成 |
| `POST /api/v1/chat/sessions` | 6.1 | **注意**：需支持 `kbId` 参数（17.5.1 提到，但 6.1 表里没列，属于文档遗漏，按 17.5.1 补） |
| `GET /api/v1/chat/sessions` | 6.3 | 分页，按 `course_id`/`scene_type`/`status` 过滤 |
| `GET /api/v1/chat/sessions/{id}` | 6.4 | 消息历史，**必须校验会话归属**（否则越权读别人聊天记录） |
| `POST /api/v1/chat/messages/{id}/feedback` | 6.5 | 写 `chat_message.feedback` |
| `POST /api/v1/chat/sessions/{id}/close` | 6.6 | `status=0` |

### 2.3 内部接口（只给 Python 调，必须做）

**17.6.1 拉取会话上下文**

```
GET /internal/chat/sessions/{session_id}/context?userId={user_id}
Header: X-Internal-Token: {token}
```

```json
{
  "userId": 1001,
  "kbId": 7,
  "sceneType": 3,
  "messages": [
    { "senderRole": 1, "msgType": 1, "content": "上一条提问" },
    { "senderRole": 2, "msgType": 1, "content": "上一条回答" }
  ]
}
```

- 校验 `chat_session.user_id == userId`，不匹配返回 **403**（规范原文）
- `messages` 建议**只回最近 N 条**（如 20 条），避免上下文过长挤爆 token

**17.6.2 消息落库**

```
POST /internal/chat/messages
```

```json
{
  "sessionId": "9001",
  "userMessage": { "content": "...", "msgType": 1, "mediaUrl": null },
  "assistantMessage": { "content": "...", "citedSources": [], "replyDurationMs": 4200 },
  "usage": {
    "modelName": "deepseek-v4-flash",
    "promptTokens": 320, "completionTokens": 580, "totalTokens": 900,
    "status": 1, "failReason": null
  }
}
```

**一次调用完成三件事**（规范 17.6.2 明确要求）：
1. 写 2 条 `chat_message`（学生 + 数字人）
2. 更新 `chat_session.message_count`、`last_message_at`
3. 写 1 条 `ai_usage_log`

> 注意 `status` 字段：上游失败时要写 `status=0` + `failReason`，而不是不落库。这样失败也有审计记录。

**内部接口的网关拦截**：`nginx.conf:80-85` 已经把 `/internal/` 全部返回 404，所以外部访问不到，不用额外做。

### 2.4 主键字段的坑

规范 2.1 要求 **"ID 全部使用 BIGINT UNSIGNED，前端按字符串处理"**。所以：

- Java 实体用 `Long`，但 **JSON 序列化必须转成 String**，否则 JS 超过 `2^53` 会精度丢失
- 全局配一个 `Jackson` 序列化器：`Long` → `String`（或给每个 VO 的 ID 字段加 `@JsonSerialize(using = ToStringSerializer.class)`）
- Python 侧同理：所有 ID 一律 `str`，不要 `int()`

---

## 3. 第二步：ai-service（核心）

### 3.1 目录结构

```
ai-service/
├─ app/
│  ├─ main.py                # FastAPI 入口，注册路由
│  ├─ config.py              # pydantic-settings 读环境变量
│  ├─ security.py            # JWT 本地验签 + Redis 黑名单
│  ├─ deps.py                # 依赖注入：当前用户、内部 token 客户端
│  ├─ clients/
│  │  ├─ java_client.py      # 调 /internal/*（17.6.1 / 17.6.2）
│  │  └─ llm_client.py       # 第三方大模型（OpenAI 兼容）
│  ├─ routers/
│  │  └─ chat_stream.py      # 17.5.1 SSE
│  └─ services/
│     └─ chat_service.py     # 编排：鉴权 → 上下文 → 调模型 → 转 SSE → 落库
├─ requirements.txt
├─ Dockerfile
└─ .env.example
```

### 3.2 SSE 端点（17.5.1）

```python
# routers/chat_stream.py  —— 骨架，非完整实现
from fastapi import APIRouter, Depends
from fastapi.responses import StreamingResponse

router = APIRouter(prefix="/api/v1/ai")

@router.post("/chat/sessions/{session_id}/stream")
async def stream_chat(session_id: str, body: ChatRequest, user=Depends(current_user)):
    return StreamingResponse(
        chat_service.stream(session_id, body, user),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "X-Accel-Buffering": "no",   # 双保险：即使 Nginx 配置被改也不会缓冲
            "Connection": "keep-alive",
        },
    )
```

### 3.3 关键：SSE 事件必须严格按规范

规范 17.5.1 定义 5 种事件。**事件名不能改，字段名用驼峰**（与 6.2 对齐，`messageId` 不是 `message_id`）：

```
event: start
data: {"messageId": 9101}

event: delta
data: {"delta": "我们先来看这道题..."}

event: citation
data: {"docId": 1101, "page": 23, "snippet": "...", "vectorId": "uuid"}

event: error
data: {"code": 3001, "msg": "AI 调用失败，已切换兜底话术"}

event: done
data: {"messageId": 9101, "promptTokens": 320, "completionTokens": 580,
       "totalTokens": 900, "modelName": "deepseek-v4-flash", "replyDurationMs": 4200}
```

**编码格式的两个易错点：**

1. SSE 每条消息以 `\n\n` 结尾（不是 `\r\n\r\n` 也行，但必须空行分隔）
2. `data:` 后面**只跟一行 JSON**。如果回答里有换行，`json.dumps` 会转义成 `\n`，安全；但**不要**用 `json.dumps(..., indent=2)`，多行 `data:` 会被 SSE 解析成多个 data 段

正确写法：

```python
def sse(event: str, payload: dict) -> str:
    return f"event: {event}\ndata: {json.dumps(payload, ensure_ascii=False)}\n\n"
```

### 3.4 把第三方流式响应转成规范事件

这就是你问的核心。OpenAI 兼容接口的 `stream=True` 返回 `data: {...}` 行 + `data: [DONE]`，需要**边收边转**：

```python
async def stream(self, session_id, body, user):
    t0 = time.monotonic()
    # 1) 先发 start（前端拿到 messageId 才能挂占位气泡）
    message_id = await self.java.reserve_message(session_id, body)   # 或本地生成后由落库返回
    yield sse("start", {"messageId": message_id})

    collected, usage = [], None
    try:
        # 2) 拉上下文
        ctx = await self.java.context(session_id, user["userId"])

        # 3) 调第三方流式
        async for chunk in self.llm.stream_chat(build_messages(ctx, body.content)):
            delta = chunk.get("delta")
            if delta:
                collected.append(delta)
                yield sse("delta", {"delta": delta})
            if chunk.get("usage"):
                usage = chunk["usage"]          # 部分厂商只在最后一个 chunk 给 usage
            if chunk.get("citations"):
                yield sse("citation", chunk["citations"][0])

    except LLMError as exc:
        # 4) 失败也要落库（status=0），并给前端可读错误
        await self.java.save_messages(session_id, body, "".join(collected),
                                      usage=None, status=0, fail_reason=str(exc))
        yield sse("error", {"code": 3001, "msg": "AI 调用失败，已切换兜底话术"})
        return

    # 5) 成功落库 + done
    reply = "".join(collected)
    await self.java.save_messages(session_id, body, reply, usage=usage, status=1)
    yield sse("done", {
        "messageId": message_id,
        "promptTokens": usage["prompt_tokens"],
        "completionTokens": usage["completion_tokens"],
        "totalTokens": usage["total_tokens"],
        "modelName": self.settings.LLM_MODEL,
        "replyDurationMs": int((time.monotonic() - t0) * 1000),
    })
```

### 3.5 第三方 API 的对接细节

按 OpenAI 兼容协议写，将来换厂商只改 `ENV`：

```python
# clients/llm_client.py
async def stream_chat(self, messages):
    async with httpx.AsyncClient(timeout=httpx.Timeout(60, read=300)) as client:
        async with client.stream(
            "POST", f"{self.settings.LLM_BASE_URL}/chat/completions",
            headers={"Authorization": f"Bearer {self.settings.LLM_API_KEY}"},
            json={
                "model": self.settings.LLM_MODEL,
                "messages": messages,
                "stream": True,
                "stream_options": {"include_usage": True},   # 关键：让上游返回 token 用量
                "temperature": 0.7,
            },
        ) as resp:
            resp.raise_for_status()
            async for line in resp.aiter_lines():
                if not line.startswith("data: "):
                    continue
                payload = line[6:].strip()
                if payload == "[DONE]":
                    return
                chunk = json.loads(payload)
                choice = chunk["choices"][0] if chunk.get("choices") else {}
                delta = choice.get("delta", {}).get("content")
                yield {"delta": delta, "usage": chunk.get("usage")}
```

**四个必须处理的点：**

| 点 | 说明 |
| --- | --- |
| `stream_options.include_usage` | 不加这句，`done` 事件里的 token 数全是 0，`ai_usage_log` 就没意义 |
| 超时 | 连接超时 60s、读超时 300s（与 Nginx 的 300s 对齐，否则 Nginx 先断） |
| 重试 | 规范 17.6.1 要求"有限重试"——**只对连接阶段的失败重试 1~2 次**，已经输出过 `delta` 就不能重试（会重复回答） |
| 心跳 | 首 token 前可能要等 2~3 秒，建议每 15s 发一次 `: keepalive\n\n`（SSE 注释帧），防中间层断连 |

### 3.6 鉴权（17.7，不能省）

```python
# security.py
def current_user(authorization: str = Header(...)):
    token = authorization.removeprefix("Bearer ").strip()
    claims = jwt.decode(token, settings.JWT_SECRET, algorithms=["HS256"])  # 本地验签，不请求 Java
    if claims.get("tokenType") != "access":
        raise HTTPException(401, "token 类型错误")
    if redis.exists(f"ai_tutor:auth:blacklist:{token}"):   # 退出登录后立即失效
        raise HTTPException(401, "token 已失效")
    return {"userId": str(claims["userId"]), "role": claims.get("role")}
```

- `JWT_SECRET` **必须与 Java 的 `JWT_SECRET` 是同一个值**（`JwtUtil.java:27-42` 有 32 字节长度校验）
- 黑名单 key 精确拼成 `ai_tutor:auth:blacklist:{token}`，与 `RedisKeys.java:16` 一致
- Redis 端口：容器内是 `6379`，宿主机映射到 `6381`（compose 注释说明宿主 6379 被占用）

### 3.7 错误码约定（规范 17.5.1 末段）

| 场景 | 事件 | code | 处理 |
| --- | --- | --- | --- |
| 上游调用失败 | `error` | 3001 | 触发兜底话术 |
| RAG 检索无结果 | — | 3002 | 退化为通用回答（不中断流） |
| 配额超限 | — | 1006 | **直接拒绝**，不发 start |
| 会话不属于当前用户 | HTTP 403 | — | 在 start 之前就拦掉 |

---

## 4. 第三步：前端

### 4.1 为什么不能用 `EventSource`

`EventSource` **只支持 GET、不能带自定义 Header**，而 17.5.1 是 `POST` + `Authorization`。所以必须用 `fetch` + `ReadableStream` 手写解析：

```js
// frontend/src/api/aiChat.js
export async function streamChat(sessionId, body, { onStart, onDelta, onCitation, onDone, onError }) {
  const resp = await fetch(`/api/v1/ai/chat/sessions/${sessionId}/stream`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${getToken()}`,
      "X-Trace-Id": currentTraceId(),        // 日志规范要求
    },
    body: JSON.stringify(body),
  });
  if (!resp.ok) throw new Error(`HTTP ${resp.status}`);

  const reader = resp.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    // 以空行切分事件
    const parts = buffer.split("\n\n");
    buffer = parts.pop();                    // 最后一段可能不完整，留到下一轮
    for (const part of parts) {
      let event = "message", data = "";
      for (const line of part.split("\n")) {
        if (line.startsWith("event: ")) event = line.slice(7).trim();
        else if (line.startsWith("data: ")) data += line.slice(6);
      }
      if (!data) continue;
      const payload = JSON.parse(data);
      ({ start: onStart, delta: onDelta, citation: onCitation, done: onDone, error: onError }[event])?.(payload);
    }
  }
}
```

**三个坑：**

1. **中文乱码**：必须 `TextDecoder` + `{ stream: true }`，否则汉字被切在两块之间会烂码
2. **半包**：`buffer.split("\n\n")` 后 `pop()` 掉最后一段，留到下次拼接——这是最容易写错的地方
3. **中断**：组件卸载时 `reader.cancel()`，否则后台还在烧 token

### 4.2 UI 必须能表达的三件事（对应验收）

- **流式内容**：逐字追加，不要让用户干等
- **失败提示**：`error` 事件要有可见提示 + 重试按钮（对应"另测模型失败提示"）
- **引用来源**：`citation` 事件渲染成角标，点击能定位到源文档（对应"验证回答引用与源文档相符"）

---

## 5. 部署

### 5.1 docker-compose 新增服务

```yaml
  ai-service:
    build: ./ai-service
    container_name: aitutor-ai-service
    restart: unless-stopped
    networks: [aitutor-net]
    environment:
      JWT_SECRET: "${JWT_SECRET:?必须与 Java 相同}"
      INTERNAL_TOKEN: "${INTERNAL_TOKEN:?}"
      JAVA_BASE_URL: "http://backend:8080"
      REDIS_HOST: redis
      REDIS_PORT: 6379
      LLM_BASE_URL: "${LLM_BASE_URL}"
      LLM_API_KEY: "${LLM_API_KEY}"
      LLM_MODEL: "${LLM_MODEL}"
```

**三个注意点：**

1. **不要给 `ports`**：`/api/v1/ai` 走 Nginx 的 `ai-service:8000`（`nginx.conf:95`），映射宿主端口反而会绕过限流和反爬
2. `JWT_SECRET` 和 `INTERNAL_TOKEN` 用 `${VAR:?}` 语法，缺失时启动直接失败，避免线上用了弱密钥
3. Nginx 依赖服务名 `ai-service`，compose 服务名**必须**叫这个

### 5.2 本地开发（不用 Docker）

宿主机跑 `uvicorn app.main:app --port 8000`，把 `JAVA_BASE_URL` 改成 `http://127.0.0.1:8080`，`REDIS_PORT` 改成 `6381`（宿主映射端口）。**注意此时走了 `127.0.0.1` 而不是容器网络，`/internal` 的网关保护不生效**，仅限本机调试。

---

## 6. 日志与验收（规范强制）

### 6.1 日志要求

| 要求 | 出处 |
| --- | --- |
| SSE 流式失败必须 WARN/ERROR 且**带堆栈** | 日志规范 规则 3 |
| 异步落库要 `TraceContext.wrap`，否则 traceId 为空 | 日志规范 规则补充 |
| 禁止静默吞异常 | 日志规范 规则 9 |
| Java 写接口要 `@OperationLog`，且**方法内必须打至少一条 `com.edu.aitutor.module.*` INFO 日志**，否则切面直接抛 9999 | 日志规范 6.5 |

> 最后一条是坑：`/internal/chat/messages` 是写接口，如果加了 `@OperationLog` 却忘了打业务日志，**接口会直接返回 9999 失败**。要么老老实实打一条 INFO，要么显式 `requireBizLog = false`。

### 6.2 验收清单（对照 10.1 三类用例）

- [ ] **正常**：打开数字人 → 建会话 → 提问 → 收到真实流式回答 → 刷新看历史 → 提交反馈（4.5 最低闭环）
- [ ] **参数异常**：`content` 为空、`session_id` 不存在 → 400/404
- [ ] **越权**：用 A 的 token 访问 B 的会话 → 403
- [ ] **流式失败**：关闭 API Key / 改错 `LLM_BASE_URL` → 收到 `error` 事件 3001，且 `ai_usage_log` 有 `status=0` 记录
- [ ] **重复提交**：同 `clientMsgId` 发两次 → 只落库一次（幂等）
- [ ] **退出登录**：登出后用旧 token 请求 → 401（黑名单生效）
- [ ] **引用**：选 E 已入库资料提问 → `citation` 事件能对上源文档

---

## 7. 建议的实施顺序

| 阶段 | 内容 | 产出 |
|---|---|---|
| 1 | Java：4 个实体的 Mapper + 17.6.1 / 17.6.2 两个内部接口 | Postman 能打通内部接口 |
| 2 | ai-service 骨架：FastAPI + JWT 验签 + `start`/`done` 假事件 | 前端能看到"流"了 |
| 3 | 接真实模型：`llm_client` + `delta` 真流式 | 真实回答能逐字显示 |
| 4 | 失败处理 + 落库 + `ai_usage_log` | 失败也有审计 |
| 5 | 前端页面：会话列表 / 对话窗口 / 反馈 / 引用角标 | 完整闭环 |
| 6 | 数字人配置 + 欢迎语（第 5 章） | 补齐 FR-01 |
| 7 | 联调 E 的知识库 → `citation` 真实引用 | 跨模块闭环 |

**第 1 步别跳过**：Python 的上下文和落库全靠 Java，先有 Java 再写 Python，能省掉大量 mock。

---

## 8. 常见疑问

**Q：能不能让前端直接连第三方 API，我只在后端存个对话记录？**
不行。JWT 验签、黑名单、落库、token 计费全部依赖服务端持有完整对话；且 Key 会暴露在浏览器。验收要求"越权 403""退出登录 401"两项直接无法通过。

**Q：能不能用 Spring 的 `SseEmitter` 在 Java 里做，不用 Python？**
规范 17.5.1 明确"架构调整后的新开发统一使用第 17.5.1 节 Python AI 服务路径，避免同时维护两条流式对话链路"（6.2 节原文）。Java 那条 6.2 路径是历史模型，**不要新写**。

**Q：没有 Qdrant 检索能不能先跑通？**
可以。规范允许 3002（检索无结果）退化为通用回答。先不做 RAG，`citation` 事件不发即可，等 E 的索引就绪再接。这不影响 4.5 的最低验收闭环。

**Q：`messageId` 在哪生成？**
两种：① 调模型前先向 Java 申请一个占位消息 ID（推荐，`start` 事件立刻有值）；② Python 本地生成 UUID 字符串，落库后由 Java 返回真实 ID 再在 `done` 里更新。**建议用 ①**，前端不用处理 ID 替换。