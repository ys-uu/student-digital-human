# 知识库与资料入库验收记录（成员E）

> 对应《知识库与资料入库开发文档(成员E).md》阶段 7 交付项。
> 验收环境：本机 Docker（`aitutor-team-demo-mysql-1:13306` 演示库 MySQL 8、`aitutor-minio:9000`、`aitutor-qdrant:6333`、`aitutor-embedding:8081`、`aitutor-ai-service` 容器 8000 → 宿主 `127.0.0.1:8010`）；
> 后端 `feature/knowledge-ingest` 分支，Spring Boot 4.1.1 / Java 17，`dev,demo-db` 配置，验证端口 `8089`（本机 8080 被占用）；
> Python 入库服务 `ai-service/ingest` 已容器化，通过 `docker compose up -d ai-service` 启动（依赖 MinIO / Qdrant / Embedding 健康检查，镜像内 `python:3.12-alpine`、非 root、仅标准库）；验收日期 2026-12-15。

## 1. 版本与角色

| 项 | 值 |
| --- | --- |
| 分支 / 基线 | `feature/knowledge-ingest`（基于 `dev` @ `02709a8`） |
| 后端 | Spring Boot 4.1.1，Java 17，`mvn -o -B test` 通过 |
| 前端 | Vue3 + Element Plus，`npm run build` 通过 |
| 入库服务 | `ai-service/ingest`，Python 标准库实现，`python -m unittest discover -s tests` 通过 |
| 演示教师 | `T20001`（sys_user id=1，角色 teacher，course.id=1 任课教师） |
| 课程内学生 | `S2024001`（sys_user id=5，角色 student，class_member 属于 course.id=1 对应班级） |
| 课程外学生 | `S2024005`（sys_user id=9，角色 student，不属于 course.id=1） |
| 演示管理员 | `DEMO_ADMIN`（sys_user id=2，角色 admin） |
| 演示数据 | `docs/sql/demo/kb-demo.sql`（3 个演示知识库），样例文案 `docs/sql/demo/kb-demo-sample.md` |

## 2. 样例数据

- 知识库：`id=1` 公共库「数据结构导学资料」（visibility=2）；`id=2` 课程库「数据结构课程资料」（visibility=3，courseId=1）；`id=3` 私有库「教师备课草稿」（visibility=1，owner=1）。均属于 `T20001`。
- 上传链路：`POST /api/v1/files/presign`（bizType=1，桶 `documents`）→ 前端/脚本直传 MinIO → `POST /api/v1/files/{id}/confirm?fileHash=` → `POST /api/v1/kb/2/documents` 挂载。
- 样例文档：`kb-demo-sample.md`（线性表、链表、栈、队列、二叉树、图遍历，约 1 个 500 字切片）。

## 3. 预期 vs 实际（联调结果）

### 3.1 正常链路（`scripts/kb_e2e_verify.py` 实测）

| 步骤 | 预期 | 实际 |
| --- | --- | --- |
| 教师登录并查看知识库列表 | 返回 1/2/3 三个库 | 返回 `3/2/1`，含 `docCount`、`courseId`、`visibility` |
| 上传挂载样例文档到课程库 | 挂载成功，`ingestStatus=0`，`kbId=2` | 成功，`docId` 自动绑定，`docCount` 增加 |
| 触发入库 | 返回 `taskId` 与 `estimatedSeconds=60` | `TASK20261215151210088149`，`estimatedSeconds=60` |
| 轮询 4.9 任务 | 状态 2，`progress=100`，`msg` 含切片数 | `status=2, progress=100, msg=入库成功，共 1 个切片` |
| 文档详情 | `ingestStatus=2`，`chunkCount>0` | `ingestStatus=2, chunkCount=1` |
| Qdrant 同库检索（`kb_id=2`） | 命中该文档切片 | `hits=1`，topDoc 为刚入库文档 |
| Qdrant 他库过滤（`kb_id=1`） | 不返回本库文档切片 | `otherHits=0` |
| 内部访问校验 `GET /internal/kb/2/access?userId=5` | `allowed=true, visibility=3` | 一致 |
| 管理员查看他人私有库 | 允许 | `code=200` |

### 3.2 参数异常 / 未登录 / 越权

| 用例 | 预期 | 实际 |
| --- | --- | --- |
| 未登录 `GET /api/v1/kb` | HTTP 401，`code=1002` | HTTP 401，`code=1002` |
| 课程内学生查看私有库（kb 3） | `code=1004` | `code=1004` |
| 课程外学生查看课程库文档（kb 2） | `code=1004` | `code=1004` |
| 学生创建公共库（visibility=2） | `code=1004` | `code=1004` |
| 创建知识库名称为空 | `code=1001` | `code=1001`，提示「知识库名称不能为空」 |
| 课程库缺少 `courseId` | `code=1001` | `code=1001` |
| 分页 `page=0` | `code=1001` | `code=1001` |
| 学生创建私有库 | 允许 | `code=200`，列表仅本人可见，验后删除 |
| 内部接口缺少 `X-Internal-Token` | HTTP 401，`code=1002` | HTTP 401，`code=1002` |
| 课程内学生可见库范围 | 仅公共库 + 课程库（1/2） | `['1','2']` |
| 课程外学生可见库范围 | 仅公共库（1） | `['1']` |

### 3.3 关键用例

| 用例 | 预期 | 实际 |
| --- | --- | --- |
| 重复回调（文档已成功，再次 PUT 回调） | 返回 `duplicate=true`，不新增切片 | `duplicate=true`，`chunkCount` 保持 1 |
| 重新触发入库（覆盖写） | 任务成功，切片与 Qdrant 向量不重复 | `chunkCount=1`、Qdrant 该文档 `count=1` |
| 入库失败（空文档） | 任务状态 3，回调 `ingestError`，文档 `ingestStatus=3` | 任务 `status=3, msg=文档内容为空`；文档 `ingestStatus=3` |
| 失败后重试（同一文档补写内容再触发） | 任务成功，文档状态恢复 2 | `status=2, docStatus=2, chunkCount=1` |
| 移除文档 | 逻辑删除并通知 Python 清 Qdrant 向量 | 成功；Qdrant `document_id` 计数归 0 |
| 移除后的迟到回调 | 被忽略，`duplicate=true` | `duplicate=true`，未新增切片 |
| 已移除文档详情 | `code=1005` | `code=1005` |
| 删除含文档的知识库 | 返回 409 冲突 | Java 单测覆盖 `CONFLICT 409` 分支（接口设计见接口文档 17.2.5） |

## 4. 日志与审计

- 启动审计 `WriteEndpointLogAudit`：本模块 `KnowledgeBaseController`/`KnowledgeDocumentController`/`KnowledgeInternalController` 均未出现在「未埋点写接口」列表（其余 WARN 为基线已有模块）。
- 操作日志：在演示库补齐 `v2.0_log_management.sql`、`v2.1_operation_log_trace.sql`、`v2.6_operation_log_operator.sql` 后，`sys_operation_log` 已记录「创建知识库 / 删除知识库 / 挂载文档到知识库 / 触发文档入库 / 文档入库结果回调 / 移除知识库文档」等记录，`operator_account` 可对应到 `T20001`、`S2024001`。
- 业务日志：Java 运行日志包含 `触发入库成功`、`入库回调落库完成`、`移除知识库文档成功` 等 INFO 记录；Python 日志包含 `开始入库`、`入库成功`、`入库失败` 与 `已按 documentId 清理向量`，同一 `taskNo/traceId` 可对应。

> 说明：本机运行中的演示库旧容器缺少 `sys_operation_log` 及 `operator_account`（演示 compose 已挂 v2.0，v2.1/v2.6 未挂载）；本次在本地演示库手工执行上述脚本后完成操作日志验证，未改动他人脚本。

## 5. 构建与测试记录

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 后端全量单测 | `cd backend && mvn -o -B test` | BUILD SUCCESS；242 个用例，0 失败 0 错误，2 跳过（含本模块 `Knowledge*Test`、`InternalTokenFilterTest`） |
| 前端构建 | `cd frontend && npm run build` | 成功（仅 Vite 大 chunk 体积提示，无错误） |
| Python 入库单测 | `cd ai-service && python -m unittest discover -s tests` | 11 个用例全部通过 |
| 端到端验收 | `python scripts/kb_e2e_verify.py --base-url http://localhost:8089` | 29/29 项 PASS（容器化入库服务复测同样 29/29） |
| Docker 镜像构建 | `docker compose build ai-service` | 成功，镜像 `aitutor-ai-service:local`（`python:3.12-alpine`，仅拷贝 `ingest/`） |
| 容器启动与健康 | `docker compose up -d ai-service` | `aitutor-ai-service` 状态 `healthy`，`GET /health` 返回 `{"status":"ok"}` |
| 容器化端到端复测 | 后端 8089 + `AITUTOR_JAVA_INTERNAL_BASE_URL=http://host.docker.internal:8089`，`docker compose up -d ai-service` 后运行验收脚本 | 29/29 项 PASS：MinIO 读取、Embedding、Qdrant 写入/删除与回调 Java 全部走容器网络 |
| 启动审计 | 启动日志检索 `WriteEndpointLogAudit` | 本模块 0 条未埋点 WARN |

## 6. 3～5 分钟演示脚本

1. **准备（30 秒）**：`docker compose up -d` 启动 MinIO、Qdrant、Embedding 与 `ai-service` 容器（其中 `ai-service` 通过 `AITUTOR_JAVA_INTERNAL_BASE_URL` 指向宿主机后端端口，演示时默认 8080 即可）；启动后端（演示库 profile `dev,demo-db`）。页面入口教师 `T20001`、学生 `S2024001` 密码均为 `12345678`。
2. **入口与可见范围（40 秒）**：教师 `T20001` 登录进入「知识库维护 → 课件管理」，展示 3 个演示库（公共/课程/私有）；学生 `S2024001` 登录进入「知识库」，仅见公共库与课程库，看不到私有库。
3. **上传挂载（60 秒）**：在「数据结构课程资料」点击上传文档，选择 `docs/sql/demo/kb-demo-sample.md`，页面依次完成预签名申请、直传 MinIO、确认上传、挂载，列表出现 `ingestStatus=待处理` 文档。
4. **触发入库与进度（60 秒）**：点击「触发入库」，页面展示任务卡片与进度条并轮询 4.9；约 2 秒后变为成功，提示切片数；打开文档详情展示切片数与源文件下载。
5. **检索与索引清理（40 秒）**：通过脚本或 Qdrant 查询展示同库可召回、他库被过滤；移除文档后 Qdrant 计数为 0，文档不可再检索。
6. **异常与幂等（30 秒）**：上传空文档触发入库展示失败原因，补写内容后重试成功；演示越权访问返回 1004。

## 7. 回归范围

合入后回归：登录/刷新、文件预签名与下载、课程列表与入班、作业交卷、通知/操作日志查询等既有入口（本模块仅新增 `/api/v1/kb/**`、`/api/v1/tasks/{taskId}` 与 `/internal/**` 内部路由，不改动其他模块业务逻辑；`SecurityConfig` 仅新增 `/internal/**` 放行与内部令牌过滤器）。
