# 文档入库服务（ai-service / ingest）

知识库资料入库流水线：接收 Java 后端 `/internal/ingest` 触发，从 MinIO 读取文档 →
解析 → 切片 → 调用 Embedding 生成向量 → 写入 Qdrant → 回调 Java 落库。

- 仅使用 Python 标准库，无需安装第三方依赖（Python 3.9+）。
- 一期支持 `txt / md / markdown` 文本格式。
- 成功、失败都会回调 Java，失败时会清理该文档已写入的向量，便于重试。

## 启动

### 方式一：Docker Compose（推荐，与项目验收环境一致）

`ai-service` 已作为服务写入根目录 `docker-compose.yml`，随项目中间件一起编排，镜像内仅拷贝 `ingest/`、无第三方依赖、非 root 运行，并内置健康检查（`/health`）。

```bash
# 在仓库根目录执行
docker compose up -d ai-service          # 依赖 minio / qdrant / embedding 健康后启动
docker compose logs -f ai-service        # 查看入库日志
docker compose ps ai-service             # 查看容器健康状态
```

- 容器内监听 `0.0.0.0:8000`（与 Nginx 预留上游 `ai-service:8000` 一致），宿主仅回环映射 `127.0.0.1:8010:8000`；修改宿主端口时用 `AI_SERVICE_PORT=8010` 并同步后端 `ai-service-base-url`。
- 容器网络内访问 `minio:9000`、`embedding:7997`、`qdrant:6333`，无需本机环境变量。以上变量在 compose 中已固定，脱离 compose 单独 `docker run` 时需要自行注入。
- 回调 Java 地址默认 `http://host.docker.internal:8080`（后端运行在宿主机）；后端换端口或容器化后启动前覆盖：
  `AITUTOR_JAVA_INTERNAL_BASE_URL=http://host.docker.internal:<端口>` 或 `http://backend:8080`。
- 内部令牌：容器变量名是 `AITUTOR_INTERNAL_TOKEN`，但 **compose 里它映射自工程根 `.env` 的 `INTERNAL_TOKEN`**（与 Java 端同源），只需维护一个变量。生产/联调覆盖 `.env` 的 `INTERNAL_TOKEN` 即可；MinIO 凭证可用 `MINIO_INGEST_ACCESS_KEY/SECRET_KEY` 覆盖。

PowerShell 示例（后端改用 8089 端口时）：

```powershell
$env:AITUTOR_INTERNAL_TOKEN='你的 INTERNAL_TOKEN（与工程根 .env 一致）'
$env:AITUTOR_JAVA_INTERNAL_BASE_URL='http://host.docker.internal:8089'
docker compose up -d ai-service
```

### 方式二：本机直接运行（无 Docker 环境时）

在 `ai-service` 目录下执行：

```bash
# 必填：与 Java 端 aitutor.internal.token 保持一致（两边都来自 .env 的 INTERNAL_TOKEN）
export AITUTOR_INTERNAL_TOKEN=你的 INTERNAL_TOKEN
# 按需覆盖以下配置；括号内为默认值
export INGEST_PORT=8000                                # (8000；若本机端口被占用可改为 8010，并同步配置 Java 的 ai-service-base-url)
export AITUTOR_JAVA_INTERNAL_BASE_URL=http://localhost:8080   # (http://localhost:8080)
export MINIO_ENDPOINT=http://localhost:9000            # (http://localhost:9000)
export MINIO_INGEST_ACCESS_KEY=minioadmin              # (回退 MINIO_ACCESS_KEY)
export MINIO_INGEST_SECRET_KEY=minioadmin              # (回退 MINIO_SECRET_KEY)
export AITUTOR_KNOWLEDGE_EMBEDDING_ENDPOINT=http://127.0.0.1:8081  # (http://127.0.0.1:8081)
export AITUTOR_QDRANT_ENDPOINT=http://localhost:6333   # (http://localhost:6333)

python -m ingest.server
```

启动日志会打印监听地址、collection 名与 Embedding 模型。健康检查：`GET /health`（无需令牌）。

> `MINIO_INGEST_ACCESS_KEY / MINIO_INGEST_SECRET_KEY` 建议在生产环境使用只读策略的独立凭证，
> 不要复用 Java 端写入凭证；本地开发未设置时回退到 `MINIO_ACCESS_KEY / MINIO_SECRET_KEY`。

## 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `INGEST_HOST` | `0.0.0.0` | 监听地址 |
| `INGEST_PORT` | `8000` | 监听端口 |
| `AITUTOR_INTERNAL_TOKEN` | 空 | 内部接口令牌，需与 Java 端 `aitutor.internal.token`（即 `.env` 的 `INTERNAL_TOKEN`）一致；为空时拒绝所有业务请求 |
| `AITUTOR_JAVA_INTERNAL_BASE_URL` | `http://localhost:8080` | Java 后端地址（用于回调与内部访问校验） |
| `MINIO_ENDPOINT` | `http://localhost:9000` | MinIO 地址 |
| `MINIO_INGEST_ACCESS_KEY` | 回退 `MINIO_ACCESS_KEY` | MinIO 只读凭证 Access Key |
| `MINIO_INGEST_SECRET_KEY` | 回退 `MINIO_SECRET_KEY` | MinIO 只读凭证 Secret Key |
| `MINIO_INGEST_ALLOWED_BUCKETS` | `documents` | 允许读取的桶，逗号分隔 |
| `AITUTOR_KNOWLEDGE_EMBEDDING_ENDPOINT` | `http://127.0.0.1:8081` | Embedding 服务地址 |
| `AITUTOR_KNOWLEDGE_EMBEDDING_MODEL` | `BAAI/bge-small-zh-v1.5` | 向量模型 |
| `AITUTOR_KNOWLEDGE_EMBEDDING_DIMENSIONS` | `512` | 向量维度，需与 Qdrant 集合一致 |
| `INGEST_EMBEDDING_BATCH_SIZE` | `16` | 每批 Embedding 条数 |
| `AITUTOR_QDRANT_ENDPOINT` | `http://localhost:6333` | Qdrant 地址 |
| `AITUTOR_KNOWLEDGE_QDRANT_COLLECTION` | `knowledge_chunks` | 集合名，须与答疑侧 `QDRANT_COLLECTION` 一致 |
| `INGEST_CHUNK_SIZE` | `500` | 切片窗口字符数 |
| `INGEST_CHUNK_OVERLAP` | `80` | 相邻切片重叠字符数 |
| `INGEST_MAX_OBJECT_BYTES` | `10485760` | 单个文档大小上限（10 MB） |
| `INGEST_HTTP_TIMEOUT` | `15` | 读取 MinIO / Embedding / Qdrant / 回调的超时秒数 |

## 内部接口

所有业务接口都要求请求头 `X-Internal-Token`，缺失或错误返回 HTTP 401 + `code=1002`；
`/health` 免令牌。

- `POST /internal/ingest`：Java 触发入库，立即返回 `{"code":200,"msg":"accepted","data":{...}}`，
  后台线程执行流水线。请求体：`documentId / kbId / bucketName / objectKey / fileType / taskNo`
  （兼容下划线命名）。
- `DELETE /internal/documents/{documentId}/vectors`：按 `document_id` 删除该文档在 Qdrant 中的全部向量，
  供文档移除时清理索引。
- `GET /health`：健康检查。

Java 侧回调地址为 `PUT {AITUTOR_JAVA_INTERNAL_BASE_URL}/internal/documents/{id}/ingest-callback`，
同样携带 `X-Internal-Token`；成功传 `ingestStatus=2` 与 `chunks` 列表，失败传 `ingestStatus=3` 与 `ingestError`。

## 流水线与数据约定

1. **读取 MinIO**：按 `bucketName / objectKey` 以 SigV4 只读 GET 取对象，校验桶白名单与大小上限。
2. **解析**：`txt / md / markdown`，依次尝试 `utf-8-sig → utf-8 → gb18030` 解码；纯文本逻辑页数固定为 1。
3. **切片**：固定窗口 `500` 字符、相邻重叠 `80` 字符，优先在窗口后半段标点/换行处断开；
   生成 `chunkIndex / content / contentSummary(前 80 字) / sourcePage / tokenCount(字符数近似)`。
4. **向量化**：`POST {embedding}/embeddings`（OpenAI 兼容，模型 `BAAI/bge-small-zh-v1.5`，512 维）。
5. **写入 Qdrant**：集合 `knowledge_chunks`（Cosine，512 维）；point ID 为 UUID；
   payload 为 `kb_id / document_id / chunk_index / source_page / content / content_summary / is_deleted`，其中 `kb_id`、`document_id` 建整数索引。
   `content` 与 `is_deleted` 是**答疑侧检索的硬性依赖**：缺 `content` 会被 `rag_service._to_chunks` 丢弃，缺 `is_deleted` 会被检索 filter 过滤掉，表现为「向量相似度够但永远检索无命中」。
   **先按 `document_id` 删除旧向量再写入**，保证重复入库/重试不产生重复切片。
6. **回调 Java**：成功后把 `vectorId`（即 Qdrant point UUID）、`chunkIndex`、`content`、`contentSummary`、
   `sourcePage`、`tokenCount` 回传落库；任意环节异常则清理该文档向量并回调失败原因。

## 测试

```bash
cd ai-service
python -m unittest discover -s tests -v
```

单元测试覆盖：文件类型归一化、txt/md 解析、切片可复现与边界、MinIO 签名读取、
流水线成功写点与回调、重复入库不重复、MinIO 失败回调、Embedding 失败清理旧向量并回调、
任务参数校验与客户端校验。

端到端验收（需先启动 Java 后端与演示库、MinIO、Qdrant、Embedding 及本服务）：

```bash
python scripts/kb_e2e_verify.py --base-url http://localhost:8089
```

脚本覆盖：可见范围/越权/未登录、预签名上传挂载、触发入库轮询、Qdrant 同库召回与他库过滤、
重复回调与重新入库幂等、失败重试、移除文档后索引清理，共 29 项断言。
