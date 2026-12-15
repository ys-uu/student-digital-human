# 知识库与资料入库收尾工作清单（成员E）

> 状态日期：2026-12-15；分支：`feature/knowledge-ingest`（基于 `dev` @ `02709a8`）。
> 对应交付范围：接口文档 4.7～4.10、12.4～12.6（二期）、17.2～17.4、17.6.3～17.6.5；开发文档《知识库与资料入库开发文档(成员E).md》阶段 1～7（本地文档，已加入 `.gitignore`）。

## 1. 一期完成基线

| 范围 | 状态 |
| --- | --- |
| Java 后端 `module/knowledge`（知识库/文档/任务/内部接口、内部令牌过滤器、安全链放行） | 已完成 |
| Python 入库流水线 `ai-service/ingest`（MinIO 只读 → 解析切片 → Embedding → Qdrant → 回调） | 已完成，单元测试 11 项通过 |
| 入库服务 Docker 化（`ai-service/Dockerfile` + `docker-compose.yml` 的 `ai-service` 服务） | 已完成，容器 healthy，容器化端到端复测 29/29 通过 |
| 前端知识库列表/详情页、路由与菜单 | 已完成，`npm run build` 通过 |
| 数据脚本 `docs/sql/v2.7_kb_ingest_task.sql`、`docs/sql/demo/kb-demo.sql`、样例文案 `docs/sql/demo/kb-demo-sample.md` | 已完成，已登记演示 compose |
| 文档：接口文档状态、`docs/知识库模块验收记录(成员E).md`、`ai-service/README.md`、`README.md` | 已完成 |
| 质量门禁：`mvn -o -B test` 242 用例（0 失败 0 错误 2 跳过）、`scripts/kb_e2e_verify.py` 29/29、启动审计本模块 0 条未埋点告警 | 通过 |

## 2. 收尾待办（阻塞验收）

### 2.1 分支推送与 PR 合入（开发文档 7.9）
1. 推送当前分支：`git push -u origin feature/knowledge-ingest`。
2. 对 `dev` 开 PR，描述建议包含：改动范围（Java 知识库模块、Python 入库服务与 Docker、前端页面、SQL、文档）、验证结果（242 单测、29/29 端到端、`npm run build`、容器 healthy）、风险点（安全链新增 `/internal/**` 放行但由 `InternalTokenFilter` 强制校验；`application-dev.yaml` 未提交）。
3. 合入后删除远端 + 本地功能分支：
   ```bash
   git checkout dev && git pull
   git branch -d feature/knowledge-ingest
   git push origin --delete feature/knowledge-ingest
   ```

### 2.2 合入后回归（`dev` 基线上复验）
- 登录 / 刷新 / 退出；私信 WebSocket；课程列表、入班审批；作业交卷；通知中心；操作日志查询。
- 重点检查 `framework/security/SecurityConfig.java`（仅新增 `/internal/**` permitAll + `InternalTokenFilter`）与 `AntiCrawlerProperties`（仅白名单追加 `/internal/**`）未影响既有路由；启动日志无新增异常。
- 回归命令参考第 3 节。

### 2.3 演示库操作日志列缺口（需与相关负责同学确认）
- 现象：`docker-compose.demo.yml` 挂了 `v2.0_log_management.sql`，但未挂 `v2.1_operation_log_trace.sql`（`trace_id`）与 `v2.6_operation_log_operator.sql`（`operator_account`），本地旧演示库容器缺列时操作日志写入会失败。
- 当前处理：本次仅在本地演示库手工执行上述两个脚本后完成验证，未改他人维护的 `docker-compose.demo.yml`。
- 收尾动作：由演示数据负责人确认是否把这两个脚本登记进 `docker-compose.demo.yml`（在 `v2.0` 之后），或由环境准备人手工执行；否则重建演示库后操作日志验证会再次失败。

## 3. 常用验收命令

```bash
# 中间件与入库服务（仓库根目录）
docker compose up -d
docker compose ps ai-service
docker compose logs -f ai-service

# 后端（演示库，端口按本机情况；本机 8089，8080 被占用）
java -jar backend/target/aitutor-0.0.1-SNAPSHOT.jar \
  --server.port=8089 --spring.profiles.active=dev,demo-db

# 端到端验收（29 项）
PYTHONIOENCODING=utf-8 python scripts/kb_e2e_verify.py --base-url http://localhost:8089

# 自动化测试
cd backend && mvn -o -B test
cd ai-service && python -m unittest discover -s tests
cd frontend && npm run build
```

Docker 启动说明：
- 入库服务宿主端口为 `127.0.0.1:8010`（容器内 8000，对应 Nginx 预留上游 `ai-service:8000`）。
- 后端在宿主机运行时，容器回调默认 `http://host.docker.internal:8080`；后端改用 8089 等端口时，启动容器前覆盖：PowerShell `$env:AITUTOR_JAVA_INTERNAL_BASE_URL='http://host.docker.internal:8089'`，bash 用 `AITUTOR_JAVA_INTERNAL_BASE_URL=http://host.docker.internal:8089 docker compose up -d ai-service`。
- 内部令牌 compose 本地默认值与 `application-dev.yaml` 本地默认一致（`local-dev-internal-token-2026`）；联调/生产必须用环境变量 `AITUTOR_INTERNAL_TOKEN` 覆盖，并保证 Java 与容器同值。
- 无 Docker 环境可按 `ai-service/README.md`「方式二：本机直接运行」手工启动。

## 4. 验收前建议确认项

1. **页面人工走查**：当前前端只完成 `npm run build` 与 API 级脚本验证，尚未在浏览器手工走完 `docs/知识库模块验收记录(成员E).md` 第 6 节 6 步演示脚本（上传挂载弹窗、任务轮询状态、移除文档）；建议验收前人工过一遍。
2. **端口约定**：本机宿主 8000 被 C-Lodop 占用，因此 compose 映射到 8010；`application-dev.yaml` 与 `application-dev.example.yaml` 默认地址均已改为 `http://localhost:8010`。若验收机 8000 空闲，仍建议沿用 8010 避免配置偏差。
3. **提交洁净**：工作区中的 `backend/pom.xml`、`.run/AitutorApplication.run.xml` 为他人改动，不得混入本模块提交；`.workbuddy/` 为本地项目记忆目录，不提交、不删除。
4. **一期解析范围**：`doc_type` 字段保留 1～5，但入库解析一期仅支持 `txt / md / markdown`，其他格式需在页面/文档中如实说明。

## 5. 未完成事项（后续迭代 / 二期）

| 项 | 说明 | 是否阻塞一期 |
| --- | --- | --- |
| 在线 RAG 检索与问答（17.5、17.6.1、17.6.2） | 会话上下文拉取、流式对话（JWT 校验、Redis 黑名单、Embedding 检索 Top-K、LLM 生成、citation、消息落库）；`QdrantClient.search()` 已就绪 | 否（接口文档标注待开发） |
| 开发文档 6.4 课堂资料管理（12.4～12.6） | `courseware` 目录、上传、解析触发与结果展示 | 否（二期） |
| 开发文档 6.5 课堂录音转写 | 接入 ASR 转写结果展示 | 否（二期） |
| 多格式解析 | PDF/Word/PPT/OCR 与扫描件 | 否（一期范围外） |
| Java backend 容器化 | 补充 backend 服务与 Dockerfile，`docker-compose.yml` 已预留 `backend:8080` / `ai-service:8000` 约定 | 否 |
| RAG 质量评测 | 接口文档「检索准确率 ≥ 90%」内部评测尚未建立语料与脚本 | 否 |

## 6. 本次分支提交记录（截至本文档生成前）

关键提交：`a456131` 忽略本地文档 → `a6442aa` SQL/演示数据 → `ce540b5` 内部令牌过滤器 → `f3b949d` Java 知识库模块 → `8bf95d6` Python 入库流水线 → `a1ee7cd` 前端页面 → `fde070e`/`d867b7c` 修复 → `96747bc` 端到端脚本 → `f849004`/`fb670e8` 文档 → `ac832fe`/`41bad60` Docker 化 → `876fee3` Docker 文档。
