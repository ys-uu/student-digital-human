# RAG 与向量检索实现方案（组员 B）

> 编写日期：2026-12-13
> 依据：接口文档第 17.2–17.7 节、《五人模块分工与验收计划》第 4 章
> 范围：**B 组负责的检索侧**。入库流水线由 E 组实现，本文档给出临时工具用于自测。

---

## 0. 方案概览

### 0.1 选型结论

| 决策项 | 结论 | 理由 |
|---|---|---|
| 检索粒度 | **kb_id**（知识库 ID） | 原设计即如此；`visibility` 支持私有/公共/课程三种库，course_id 表达不了 |
| 一期实现范围 | **只实现课程库**（visibility=3） | 满足演示需求；payload 用 keyword 过滤，将来加私有库零改动 |
| 向量库 | Qdrant 1.18.2 | 已就绪 |
| Embedding | Infinity + `BAAI/bge-small-zh-v1.5`，**512 维** | 已就绪，实测通过 |
| 相似度 | **Cosine** | bge 系列模型训练时用余弦相似度 |
| 分块 | 500 字 / 50 字重叠 | bge-small-zh 上限 512 token，中文约 1.5 字/token |
| 检索 top-k | 5 | 平衡召回率与上下文预算 |

### 0.2 整体数据流

```
用户提问
   │
   ├─▶ 1. 拉会话上下文 GET /internal/chat/sessions/{sid}/context
   │      返回 { userId, kbId, sceneType, messages[] }
   │      └─ kbId 为空 → 跳过检索，直接通用回答
   │
   ├─▶ 2. 权限校验 GET /internal/kb/{kbId}/access?userId={uid}
   │      └─ allowed=false → 终止检索（不发 citation）
   │
   ├─▶ 3. 问题向量化 POST {EMBEDDING_URL}/embeddings
   │      {"model":"BAAI/bge-small-zh-v1.5","input":["用户问题"]}
   │      → [512 维 float]
   │
   ├─▶ 4. Qdrant 检索 POST /collections/knowledge_chunks/points/search
   │      filter: must(kb_id == {kbId}), must(is_deleted == false)
   │      limit: 5, score_threshold: 0.5
   │      → [{id, score, payload:{document_id, chunk_index, content, source_page}}]
   │
   ├─▶ 5. 拼提示词
   │      system = 基础人设 + "以下是参考资料，请优先依据它们回答，并标注来源[1][2]"
   │      user   = 参考资料 + 历史消息 + 当前问题
   │
   ├─▶ 6. 调 DeepSeek 流式 → delta 事件
   │      检索命中时，先发 N 个 citation 事件
   │
   └─▶ 7. 落库 POST /internal/chat/messages（citedSources 写入 chat_message）
```

### 0.3 错误降级策略

| 场景 | 行为 | 前端表现 |
|---|---|---|
| kbId 为空 | 跳过检索，正常回答 | 无引用区 |
| 权限校验失败 | 跳过检索，正常回答 | 无引用区 |
| Embedding 超时/失败 | 跳过检索，正常回答；记 WARN | 无引用区 |
| Qdrant 不可达 | 跳过检索，正常回答；记 ERROR | 无引用区 |
| 无命中（低于阈值） | 正常回答，等同于 3002 语义 | 无引用区 |
| 部分命中 | 用命中的，正常发 citation | 显示命中的引用 |

**核心原则：检索是增强，不是依赖。任何检索失败都不能让用户得不到回答。**

---

## 1. 前置：数据库迁移

### 1.1 先补全 v1.3 缺失的部分

本机数据库处于「半执行」状态——`ai_usage_log` 已补建，但其余缺失：

| 对象 | 状态 | 处理 |
|---|---|---|
| `knowledge_base` 表 | ❌ 缺 | 需建 |
| `file_record` 表 | ❌ 缺 | 需建 |
| `knowledge_document.kb_id` | ❌ 缺 | 需加列 |
| `knowledge_document.file_id` | ❌ 缺 | 需加列 |
| `knowledge_document.ingest_status` / `ingest_error` | ❌ 缺 | 需加列 |
| `chat_session.kb_id` | ❌ 缺 | 需加列 |

**注意**：v1.3 的 ALTER 语句**不可重复执行**（MySQL 8.0 不支持 `ADD COLUMN IF NOT EXISTS`），需要先检查列是否存在再执行。

建议写一个幂等脚本（参考 `v2.2_auth_login_log_trace.sql` 的写法，用 `information_schema` 判断后动态 prepare）。

### 1.2 课程库的约定

**一期约定**：每个课程对应零或一个课程知识库

```sql
-- 课程库示例
INSERT INTO knowledge_base (kb_name, description, owner_id, visibility, course_id)
VALUES ('大学英语（一）课程库', 'C001 教材与课件', 1, 3, 1);
```

对应的 `chat_session.kb_id` 指向它。

> **跨组契约（需与 E 确认）**：E 组的建库接口若允许同一课程建多个库，B 侧检索时按 kb_id 精确过滤即可，不受影响。

---

## 2. Qdrant Collection 设计

### 2.1 Collection 定义

```json
PUT /collections/knowledge_chunks
{
  "vectors": {
    "size": 512,
    "distance": "Cosine"
  }
}
```

**命名**：`knowledge_chunks`（单集合多租户，用 payload 过滤区分知识库）

> **为什么不用「一库一 collection」**：知识库数量会增长，collection 过多难管理；
> Qdrant 的 payload filter 性能足够，且规范 17.6.4 的删除语义就是「按 document_id 的 payload 过滤」。

### 2.2 Payload 结构

```json
{
  "kb_id": 1,
  "document_id": 3,
  "chunk_index": 0,
  "content": "极限的定义是：设函数 f(x) 在点 x0 的某个去心邻域内有定义...",
  "content_summary": "极限的定义与ε-δ语言",
  "source_page": 12,
  "course_id": 1,
  "is_deleted": false
}
```

### 2.3 Payload 索引（必须建）

```json
PUT /collections/knowledge_chunks/index
{"field_name": "kb_id", "field_schema": "keyword"}

PUT /collections/knowledge_chunks/index
{"field_name": "document_id", "field_schema": "integer"}

PUT /collections/knowledge_chunks/index
{"field_name": "is_deleted", "field_schema": "bool"}
```

> ⚠️ 不建索引时 Qdrant 会全量扫描 payload，数据量上来后检索会明显变慢。

### 2.4 Point ID 与 vectorId 的对应关系

Qdrant 的 point id 只支持 **uint64 或 UUID**，而 `knowledge_chunk.vector_id` 是 `varchar(64)`。

**约定**：生成 UUID（36 位），同时写入：

- Qdrant point `id` = UUID
- MySQL `knowledge_chunk.vector_id` = 同一个 UUID

这样从检索结果反查数据库、或从数据库删向量，都能对上。

---

## 3. 分块策略

### 3.1 参数

| 参数 | 值 | 说明 |
|---|---|---|
| `CHUNK_SIZE` | 500 字 | 中文约 330 token，留余量 |
| `CHUNK_OVERLAP` | 50 字 | 防止答案跨块被切断 |
| 最小分块长度 | 50 字 | 太短的块（如标题）单独成块无意义，合并到相邻块 |

### 3.2 切分优先级

```
1. 先按空行分段（段落）
2. 单段超长 → 按句号/问号/感叹号切句
3. 单句仍超长 → 按逗号切
4. 仍超长 → 硬切（按 CHUNK_SIZE）
5. 叠加 CHUNK_OVERLAP 保证上下文连续
```

### 3.3 入库流程

```
读取文件（txt/md）
   │
   ├─▶ 写入 knowledge_document（ingest_status=1 处理中）
   │
   ├─▶ 分块
   │
   ├─▶ 批量 Embedding（每批 32 条）
   │       POST /embeddings
   │       {"model": "...", "input": ["块1","块2",...]}
   │
   ├─▶ 写 Qdrant（批量 upsert）
   │       PUT /collections/knowledge_chunks/points
   │       {"points":[{"id": uuid, "vector": [...], "payload": {...}}]}
   │
   ├─▶ 写 knowledge_chunk（逐条，含 vector_id）
   │
   └─▶ 更新 knowledge_document（ingest_status=2 成功 / 3 失败 + ingest_error）
```

### 3.4 幂等与重试

| 场景 | 处理 |
|---|---|
| 同一文档重复入库 | 先按 `document_id` 删除旧向量（Qdrant filter 删除），再写入 |
| 入库中途失败 | `ingest_status=3` + 记录 `ingest_error`；重试时先清理残留 |
| 文档删除 | 逻辑删除 MySQL + 按 `document_id` 删 Qdrant 向量 |

---

## 4. 检索服务设计

### 4.1 模块划分

```
ai-service/app/
├─ clients/
│  ├─ embedding_client.py     # 新增：调 Infinity
│  ├─ qdrant_client.py        # 新增：检索 + 过滤
│  └─ java_client.py          # 修改：加 check_kb_access()
├─ services/
│  ├─ rag_service.py          # 新增：检索编排
│  └─ chat_service.py         # 修改：集成检索 + 发 citation
└─ config.py                  # 修改：加 RAG 配置项
```

### 4.2 配置项（config.py 新增）

```python
# ----- RAG 检索 -----
EMBEDDING_URL: str = "http://embedding:7997"      # Docker 内；宿主机 http://127.0.0.1:8081
EMBEDDING_MODEL: str = "BAAI/bge-small-zh-v1.5"
EMBEDDING_TIMEOUT: float = 10.0

QDRANT_URL: str = "http://qdrant:6333"
QDRANT_COLLECTION: str = "knowledge_chunks"
QDRANT_TIMEOUT: float = 10.0

RAG_TOP_K: int = 5
RAG_SCORE_THRESHOLD: float = 0.5     # 低于此值视为不相关
RAG_ENABLED: bool = True             # 总开关，出问题可快速关闭
RAG_MAX_CONTEXT_CHARS: int = 3000    # 拼进提示词的参考片段总字数上限
```

### 4.3 核心检索逻辑

```python
async def retrieve(question: str, kb_id: str | None) -> list[Chunk]:
    if not settings.RAG_ENABLED or not kb_id:
        return []

    # 1) 向量化
    vector = await embedding_client.embed(question)

    # 2) Qdrant 检索
    hits = await qdrant_client.search(
        vector=vector,
        kb_id=kb_id,
        limit=settings.RAG_TOP_K,
        score_threshold=settings.RAG_SCORE_THRESHOLD,
    )

    # 3) 组装，控制总字数
    chunks, total = [], 0
    for hit in hits:
        text = hit.payload["content"]
        if total + len(text) > settings.RAG_MAX_CONTEXT_CHARS:
            break
        chunks.append(Chunk(
            doc_id=hit.payload["document_id"],
            page=hit.payload.get("source_page"),
            snippet=text,
            score=hit.score,
            vector_id=str(hit.id),
        ))
        total += len(text)
    return chunks
```

### 4.4 提示词组装

```python
def build_messages(history, question, chunks):
    if not chunks:
        system = settings.SYSTEM_PROMPT
    else:
        refs = "\n\n".join(
            f"[{i + 1}] （文档 {c.doc_id}"
            + (f" 第 {c.page} 页" if c.page else "")
            + f"）\n{c.snippet}"
            for i, c in enumerate(chunks)
        )
        system = (
            settings.SYSTEM_PROMPT
            + "\n\n【参考资料】以下是从课程知识库检索到的片段，"
              "请优先依据它们回答；引用处用 [1][2] 标注序号。"
              "若资料不足以回答，请如实说明，不要编造。\n\n"
            + refs
        )
    messages = [{"role": "system", "content": system}]
    for m in history:
        ...
    messages.append({"role": "user", "content": question})
    return messages
```

### 4.5 citation 事件

检索命中时，在 `start` 之后、`delta` 之前发：

```
event: citation
data: {"docId": "3", "page": 12, "snippet": "极限的定义是...", "vectorId": "550e8400-...", "score": 0.82}
```

> 规范 17.5.1 定义的字段是 `docId / page / snippet / vectorId`。
> `score` 是**我额外加的**，前端可用作调试展示，不影响契约。

### 4.6 前端已有的渲染支持

我在 `views/ai-chat/index.vue` 里已经写好了引用区渲染逻辑：

```vue
<div v-if="msg.citedSources && msg.citedSources.length" class="msg-citations">
  <div class="citation-label">参考资料</div>
  <div v-for="(c, ci) in msg.citedSources" :key="ci" class="citation-item">
    <el-icon><Document /></el-icon>
    <span>文档 {{ c.docId }}<template v-if="c.page"> · 第 {{ c.page }} 页</template></span>
    <span v-if="c.snippet" class="citation-snippet">{{ c.snippet }}</span>
  </div>
</div>
```

**后端一发 citation，前端立刻能显示，无需改动。**

---

## 5. Java 侧改动

### 5.1 必须改的地方

| 位置 | 现状 | 需要改成 |
|---|---|---|
| `ChatInternalService.loadContext()` | `vo.setKbId(null)` 写死 | 读 `chat_session.kb_id` |
| `ChatInternalController` | 无 `/internal/kb/{id}/access` | 新增（可转发给 E 的实现，或先返回 true） |

### 5.2 `loadContext` 的改动

```java
// 现状
vo.setKbId(null);   // 一期不接知识库

// 改为
vo.setKbId(session.getKbId() == null ? null : String.valueOf(session.getKbId()));
```

前提是 `ChatSession` 实体加了 `kbId` 字段、Mapper 查询带上该列。

### 5.3 `/internal/kb/{id}/access` 的实现归属

规范 17.6.3 定义：`GET /internal/kb/{kb_id}/access?userId={user_id}` → `{allowed, visibility}`

**这是 E 组的接口。** 一期有两种做法：

| 做法 | 说明 |
|---|---|
| **方案 1**：B 先实现一个简化版 | 查 `knowledge_base`：`visibility=2` 或 `owner_id=userId` 或 `visibility=3 且用户是课程成员` |
| **方案 2**：E 实现后 B 只调用 | 联调阶段切换 |

**建议方案 1**，让链路先跑通，E 做好后再替换实现（接口契约不变）。

---

## 6. 实施步骤（推荐顺序）

| 阶段 | 内容 | 验证方式 | 预估 |
|---|---|---|---|
| **0** | 补全数据库迁移（v1.3 剩余部分） | `SHOW COLUMNS` 确认列存在 | 0.5h |
| **1** | 建 Qdrant collection + payload 索引 | `GET /collections/knowledge_chunks` | 0.5h |
| **2** | 写入库脚本 `scripts/ingest_demo.py` | 灌 1-2 个 md 文件 | 2h |
| **3** | **验证检索有效性**（脚本直连） | 提问 → 看 top-5 是否命中相关片段 | 1h |
| **4** | ai-service 加 embedding / qdrant 客户端 | 单元测试 | 2h |
| **5** | 接入 chat_service，发 citation | 端到端 | 2h |
| **6** | Java 侧 loadContext 改 kbId | 查库确认 | 1h |
| **7** | 前端页面验证引用渲染 | 浏览器看效果 | 0.5h |

**关键里程碑是第 3 步**：检索结果合理，才说明向量化 + collection + 分块都对。先别急着改代码，先用脚本证明「向量检索真的能用」。

### 6.1 第 3 步的具体做法

```python
# 灌入测试数据后，直接测试
q = "极限的定义是什么"
v = embed(q)
hits = qdrant_search(v, kb_id=1, top_k=5)

for h in hits:
    print(f"{h.score:.3f}  文档{h.payload['document_id']}  {h.payload['content'][:80]}")
```

**预期**：得分 0.6-0.9，内容与「极限定义」相关。
**如果得分都低于 0.4**：说明分块或模型有问题，需要先排查再继续。

---

## 7. 风险与应对

| 风险 | 影响 | 应对 |
|---|---|---|
| **E 组入库不做** | 没有真实数据 | 用临时脚本灌演示数据；答辩时说明分工 |
| **Embedding 维度变化** | collection 要重建 | 维度写进配置 + collection 命名带后缀（如 `knowledge_chunks_512`） |
| **中文分块切碎语义** | 检索质量差 | 优先按段落切；overlap 保证连续 |
| **上下文超长** | 报错或费用高 | `RAG_MAX_CONTEXT_CHARS` 限制 + 历史消息限制 20 条 |
| **Qdrant 数据与 MySQL 不一致** | 引用指向不存在的文档 | 检索结果反查 `knowledge_chunk` 校验；删除时双写 |
| **多课程同时用** | 串库 | payload filter 强制带 `kb_id`，**绝不省略** |

### 7.1 安全红线

```python
# ❌ 危险：忘记加 kb_id 过滤会导致跨库检索（越权）
hits = qdrant.search(vector, limit=5)

# ✅ 正确：kb_id 必须来自会话上下文，且必传
hits = qdrant.search(vector, filter={"must": [{"key": "kb_id", "match": {"value": kb_id}}]})
```

**验收时必须测**：用 A 课程的会话检索，不能返回 B 课程的片段。

---

## 8. 验收清单（对照分工文档 10.1）

- [ ] **正常**：选课程库提问 → 回答依据参考资料 → 页面显示引用角标
- [ ] **引用准确**：回答里提到的内容能在引用的文档片段中找到
- [ ] **参数异常**：kb_id 不存在 → 降级为通用回答，不报错
- [ ] **越权**：用 A 库会话检索，不返回 B 库片段
- [ ] **检索失败降级**：停掉 Qdrant → 仍能正常回答（只是无引用）
- [ ] **无命中**：问知识库无关的问题 → score 低于阈值 → 通用回答
- [ ] **入库幂等**：同一文档重复入库，向量数不翻倍
- [ ] **删除失效**：删除文档后，检索不再返回其片段
- [ ] **落库完整**：`chat_message.cited_sources` 有引用数组

---

## 9. 与 E 组的接口契约（需对齐）

| 项 | 值 | 说明 |
|---|---|---|
| Collection 名 | `knowledge_chunks` | 双方写死，不可随意改 |
| 向量维度 | **512** | 换模型必须同步重建 |
| 距离度量 | Cosine | |
| point id | UUID 字符串 | 与 `knowledge_chunk.vector_id` 一致 |
| payload 必填字段 | `kb_id`、`document_id`、`chunk_index`、`content`、`is_deleted` | 检索端强依赖 |
| payload 可选字段 | `source_page`、`content_summary`、`course_id` | |
| 删除语义 | 按 `document_id` 过滤删除 | 规范 17.4.4 |
| 权限校验 | `GET /internal/kb/{id}/access` | 谁实现谁维护，契约不变 |

---

## 10. 一期不做的事（明确边界）

| 项 | 原因 | 后续 |
|---|---|---|
| 私有库 / 公共库检索 | 一期只做课程库 | payload 已支持，加 filter 即可 |
| 多库同时挂载 | `chat_session.kb_id` 单值 | 未来加关联表，payload 支持 `kb_id` 列表 |
| 重排序（rerank） | 一期 top-k 直出 | 可加 bge-reranker |
| 混合检索（关键词+向量） | 复杂度高 | ES 已在跑，可作为二期 |
| 引用定位到页面 | 只返回页码，不返回高亮区域 | 需要文档解析保留坐标 |
| 增量更新 | 整文档重建索引 | 文档级更新已够用 |