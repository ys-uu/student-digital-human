# 已发布课程关键词搜索（阶段 1）

## 架构与索引

- MySQL `teacher_custom_course` 是权威数据源；只索引 `published_at` 非空且教师账号有效的自建课程。
- Elasticsearch 8.17.3 保存可重建副本，中文分词使用同版本 IK 插件：索引时 `ik_max_word`，查询时 `ik_smart`。
- Qdrant 和 bge Embedding 仍只供现有 RAG 使用，本阶段不访问、不修改它们。
- 后端启动时创建映射并回灌已发布课程；同步模式通过 `aitutor.course-search.sync-mode` 单选 `direct` 或 `canal`，禁止同一实例同时走两条 ES 写入链路。搜索命中仍由 MySQL 复核发布状态和学生互动信息。

## 本地运行

1. 在仓库根目录执行 `docker compose up -d elasticsearch`。首次构建会下载 Elasticsearch 与 IK 插件，需要满足 Elasticsearch 对宿主机 `vm.max_map_count` 的要求。
2. 后端默认连接 `http://localhost:9200`，首次成功连接后自动创建 `teacher-custom-course-v1` 索引并回灌数据。自定义地址可通过 Spring 属性 `aitutor.course-search.endpoint` 配置；容器内后端应指向 `http://elasticsearch:9200`。
3. 学生登录后调用下方接口。开发 ES 关闭认证且只绑定本机回环地址，不应照搬到生产；生产必须启用 ES 认证、TLS 和网络隔离。

## 课程索引变更同步（阶段 3）

### 模式与组件

- 默认 `direct` 保留现有事务提交后应用直写 ES，作为本地默认和迁移回退；设置 `AITUTOR_COURSE_SEARCH_SYNC_MODE=canal` 后，应用事件监听不再写 ES，只由 Canal Kafka 消费者同步。单实例配置只允许 `direct` 或 `canal`。
- Canal 1.1.7 只读取 MySQL ROW binlog 并向已有 Kafka 发布 flat JSON；后端使用项目已有 Kafka 依赖解析变更，再从 MySQL 读取课程当前状态并用 ES 8.17.3 RestClient 按课程 ID 幂等 PUT/DELETE。没有使用 Canal Adapter：[上游兼容说明](https://www.alibabacloud.com/help/en/es/use-cases/use-canal-to-synchronize-mysql-data-to-alibaba-cloud-elasticsearch)提到 1.1.7 面向 ES 8.x，但这不等于验证了当前 ES 8.17.3、此索引映射和 IK 配置的端到端兼容；本项目不把 Adapter 作为写入依赖。
- Compose 中 Canal 使用 `canal` profile，不影响默认容器启动。Kafka 保留宿主 `localhost:9092`，另增加容器内 `kafka:29092` listener 供 Canal 使用；主题 `course.search.changes` 单分区、单副本，适用于本地单节点开发，不代表生产高可用配置。
- Canal 订阅 `ai_tutor.teacher_custom_course` 和 `ai_tutor.sys_user`。课程新增、变更、发布、下架、删除均按事件课程 ID 重新查询 MySQL；查不到满足发布条件的记录就删除 ES 文档。教师姓名、账号状态或删除标志变化时，消费者查询其所有课程 ID 并逐一重建/删除文档；仅修改登录时间/IP 等无关字段的更新会跳过。教师行不存在时，课程仍由其 `teacher_id` 查出并从 ES 删除。
- Canal listener 在全量回灌完成后才启动；任何 ES/解析/数据库错误都会持续重试，失败消息不提交 offset。消费者使用固定 group ID 保存 offset，初次消费从 earliest 开始。重复事件通过课程 ID 的 PUT/DELETE 和 MySQL 当前状态读取保持幂等。搜索与联想仍由 MySQL 校验课程现状。

### 本地启动和全量回灌顺序

1. 在未提交的 `.env` 或当前 shell 中设置 `CANAL_DB_USERNAME`、`CANAL_DB_PASSWORD`，并在 Compose MySQL 创建同名复制账号，例如 `CREATE USER 'canal_reader'@'%' IDENTIFIED BY '<替换为安全注入的密码>'; GRANT SELECT ON *.* TO 'canal_reader'@'%'; GRANT REPLICATION SLAVE, REPLICATION CLIENT ON *.* TO 'canal_reader'@'%';`。Canal 1.1.7 初始化表元数据时会读取 `performance_schema`，实测仅授予 `ai_tutor.*` 的 SELECT 不足；该复制账号使用独立强凭证，并限制网络来源/按生产安全基线配置。不要把真实凭证写入 Compose 或仓库。MySQL Compose 参数启用 ROW binlog、FULL row image 和独立 server-id。
2. 先启动 `mysql`、`kafka`、`elasticsearch`。确认数据库 binlog 已启用并创建 Canal 复制账号；创建 `course.search.changes` topic（1 partition、1 replica），然后以 `docker compose --profile canal up -d canal` 启动 Canal。可用 `docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --create --if-not-exists --topic course.search.changes --partitions 1 --replication-factor 1 --bootstrap-server kafka:29092` 创建 topic。Canal destination 元数据、Kafka 数据卷和 Kafka 消息保留策略必须持久且覆盖后端最长停机/回灌时间。
3. 停止所有旧的 `direct` 后端实例，避免迁移期间两种模式并存。设置 `AITUTOR_COURSE_SEARCH_SYNC_MODE=canal`、`KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:9092`，并确认后端 MySQL 指向同一数据库（Compose 暴露的端口为 3307）。启动后端；它创建/复用索引、回灌当前已发布课程，成功后才启动 Kafka listener。回灌期间 Canal 已持续写入 Kafka，消费者从其保存的 offset 继续处理，不会因回灌漏掉并发变更。
4. 验收：改课程标题/简介后搜索新值；下架或删除后搜索不再返回课程；改教师姓名后课程文档更新；停止 ES 后产生一条课程变更，确认 consumer 报错且 offset 不前进，恢复 ES 后同一事件成功重试。以 MySQL 查询结果为最终真值。

### 本次隔离环境端到端验收记录

- 使用独立 Compose project `course-sync-e2e2`、全新命名数据卷和临时宿主端口 `13308`（MySQL）、`19093`（Kafka）、`19201`（ES）；没有重建、清理或写入已有 Compose 数据卷。另启动隔离 Redis/Mongo 供真实后端进程启动。测试账号和 JWT 密钥均为临时值。
- 真实服务运行版本：MySQL 8.0（`log_bin=ON`、`binlog_format=ROW`、`binlog_row_image=FULL`、server-id 1）、Canal Server 1.1.7、Kafka 3.8.1、Elasticsearch 8.17.3 + IK；后端使用项目 Maven 配置运行。现有监听端口冲突时使用临时端口，不停止其他项目服务。
- 新建未发布课程时 ES 无文档且搜索为空；在 MySQL 发布后，Canal/Kafka 消费完成，ES 文档出现，学生搜索按标题返回该课程。更新标题、简介和教师姓名后，ES `_source` 和关键词搜索均显示新值。
- 将教师账号设为停用后，Canal 删除 ES 文档，搜索为空；另外手工在 ES 暂存一份同 ID 文档，搜索仍因 MySQL join 教师启用状态而返回空，验证了 MySQL 状态二次校验。重新启用教师后文档重建并可搜索。
- 下架后 ES 文档被删除且搜索为空；物理删除后同样删除索引文档。重复投递两条相同 UPDATE 和 DELETE 消息后状态稳定，消费 offset 均追到 log-end-offset。
- 停止隔离 ES 后制造一条 MySQL 更新，Kafka log-end-offset 增加而已提交 consumer offset 保持不变、lag=1；恢复 ES 后消息重试、文档更新、offset 前进且 lag 回到 0。
- 模式切换按“停止 canal 后端 → 启动 direct → 停止 direct → 启动 canal”执行。direct 模式期间 Canal 持续采集 binlog、消费者组无 active member；direct 事务发布/下架可直接写 ES，Kafka offset 保持不变且 lag 增加。重新启动 canal 模式后积压事件消费至 lag=0，最终文档等于 MySQL 当前状态。没有同时运行两种模式的后端实例。
- 将该隔离 group 的 offset 重置到保留消息最早位置并重启消费者后，完整重放 16 条测试事件，offset 追平且 ES 仍是 MySQL 当前课程状态，验证重放幂等。此项只重置隔离测试 group。
- 联调确认 Kafka 3.8.1 容器以非 root 用户运行，数据卷应挂载 `/tmp` 而非 `/tmp/kafka-logs` 子目录，否则新命名卷初始化失败并导致 broker 重启。该 compose 挂载已修正。上述结果只代表单节点本地验收，不覆盖生产持久化时长、HA、安全配置或负载。

### offset、重放和索引重建

- 不要删除或重置 `course-search-sync` group 的 offset，也不要在未确认 Kafka 保留范围前清空 topic。Kafka 消息在索引回灌期间保留，消费者回灌后再启动；Canal 自身的 binlog 位点元数据需持久化。Kafka 保留期和 MySQL binlog 保留期应大于最长故障恢复时间。
- 重放可在停用消费者后重置专用 group offset 至 earliest（仅限 topic 中仍保留完整事件时），然后重启；重复的课程 ID 操作安全。若 Kafka/Canal/MySQL binlog 的保留窗口已经覆盖不到断档，先从 MySQL 当前状态全量重建，再启动一个从 earliest 开始的新 group；不能仅靠 offset 跳转补回已丢失事件。
- 重建索引时使用新的 `aitutor.course-search.index` 名称并在此名称上启动回灌；确保 Canal 与 Kafka 持续运行、回灌期间消息保留，listener 在回灌完成后消费积压。确认新索引搜索正常后切换索引配置并重启应用，之后再人工清理旧索引。MySQL 始终是权威源。

## 接口契约

`GET /api/v1/student/custom-courses/search?keyword=机器学习&subjectType=1&page=0&size=20`

- 学生角色；`keyword` 必填，最多 100 字；`subjectType` 可选，范围 1–6；`page` 为从 0 开始的页号（0–100），`size` 为 1–50。
- 统一 `Result` 的 `data` 为 `{ results, page, size, total }`。每项含 MySQL 当前课程 `course`、ES 相关度 `score` 和结构化 `highlights`；高亮片段作为文本返回，前端不使用不安全的 HTML 注入。
- ES 按课程名、学院、教师名和简介进行 BM25 相关度排序，课程名权重最高；`subjectType` 为 ES 过滤条件。

## 搜索联想与拼写容错（阶段 2）

### 联想接口

`GET /api/v1/student/custom-courses/suggestions?keyword=机器学&subjectType=1`

- 学生角色；`keyword` 必填且最多 100 字；可选学科筛选与搜索接口一致。
- 返回统一 `Result<List<String>>`，至多 8 个课程名；按 ES 相关度排序、同名去重。
- 使用 `match_phrase_prefix` 补全课程名前缀，并以 IK 分词后的 fuzzy match 辅助纠正单词内编辑错误。前端输入停止 300ms 后请求；选中联想项即提交搜索。
- ES 返回的候选 ID 会再由 MySQL 查询当前已发布课程，避免过期索引中的下架课程出现在联想中。

### 拼写容错和限制

课程搜索保留精确 BM25 查询并增加较低权重的 fuzzy 备选查询；容错只对分词后的词项生效，配置为 `AUTO:1,3`、`operator=and`、`max_expansions=25`。IK 分词结果中长度为 2–3 的词项允许 1 次编辑，长度大于 3 的词项最多 2 次；长度为 1 的词项不做编辑纠错。它比较的是字符编辑距离，不是拼音或语义相似度。

因此中文错别字容错有明确边界：IK 能把正确词和错写词切成可比较的相近词项时，单字替换/相邻换位通常可命中；错字导致分词边界变化、短词被拆成单字、同音不同字、拼音输入、多处错误或错误词项未进入扩展候选时，不能保证召回。较长词项允许两个编辑也可能引入误召回，需结合真实课程语料评估。

### 验收例子

使用 ES `_analyze` 先确认部署版本 IK 的实际分词，再在测试库准备已发布课程。至少验收：

1. 准备标题 `机器学习导论`；输入 `机器学`，联想列表应包含该标题；选择后可正常返回该课程。
2. 查看 IK 实际分词：`POST teacher-custom-course-v1/_analyze`，请求体为 `{"analyzer":"course_search","text":"机器学夕"}`。对课程名 `机器学习导论`，若正确标题与错写查询中的相关词项仍能形成相同的词项边界，且错写词项长度为 2–3、与正确词项编辑距离为 1，则搜索 `机器学夕` 应召回该课；若 IK 把 `学夕` 拆成单字词项，则该错字不保证命中，这正是中文分词错字容错限制。高亮是否标注错写词需以 ES IK/highlighter 的实际版本验证。
3. 输入精确标题，精确匹配结果应排在容错候选前；指定 `subjectType` 后，联想与搜索都不得返回其他学科课程。
4. 验收限制：`jiqixuexi`（拼音）或 `机其学夕`（多个错误且可能改变分词）不作为必须命中用例；不命中是当前设计的预期边界，不应宣传为中文通用纠错。

## 当前限制

- 目前只实现关键词搜索、前缀联想和有限编辑距离容错；没有语义召回、拼音/同音字纠错或基于用户行为的联想排序。
- 当前页号上限是普通浅分页保护，不支持任意深偏移；PIT/search_after 和大规模验收属于独立阶段。
- 首次回灌会将当前已发布课程读入应用内存后分批写 ES；极大课程目录需要单独增加流式/分页回灌。下架/删除由同步事件删除 ES 文档，搜索结果仍会由 MySQL 过滤。
- `direct` 模式不是持久事件队列；如需故障期间可重试的同步，使用 `canal`。ES 不可用时搜索返回统一业务错误，不回退为 MySQL LIKE。
- 本次端到端验证使用 MySQL 固定 ID 隔离数据和单节点本地服务；生产级凭证/权限、保留策略、高可用及并发故障演练不在验收范围。
