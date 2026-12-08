# 已发布课程关键词搜索（阶段 1）

## 架构与索引

- MySQL `teacher_custom_course` 是权威数据源；只索引 `published_at` 非空且教师账号有效的自建课程。
- Elasticsearch 8.17.3 保存可重建副本，中文分词使用同版本 IK 插件：索引时 `ik_max_word`，查询时 `ik_smart`。
- Qdrant 仍只供现有 RAG 使用。课程搜索直接调用 Compose 中的 Infinity Embedding 服务，不读写 Qdrant。
- 后端启动时创建映射、清理专用 ES 索引中的旧文档，再回灌当前已发布课程，避免已下架课程占据搜索结果；同步模式通过 `aitutor.course-search.sync-mode` 单选 `direct` 或 `canal`，禁止同一实例同时走两条 ES 写入链路。搜索命中仍由 MySQL 复核发布状态和学生互动信息。

## 本地运行

1. 在仓库根目录执行 `docker compose up -d elasticsearch embedding`。首次构建/启动会下载 Elasticsearch、IK 插件和 Embedding 模型，需要满足 Elasticsearch 对宿主机 `vm.max_map_count` 的要求。
2. 后端默认连接 `http://localhost:9200`，首次成功连接后自动创建 `teacher-custom-course-v2` 索引并回灌数据。自定义 ES 地址可通过 Spring 属性 `aitutor.course-search.endpoint` 配置；容器内后端应指向 `http://elasticsearch:9200`。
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
- ES 对课程名、学院、教师名和简介做 BM25 召回，并与向量召回融合；课程名权重最高，`subjectType` 同时过滤两路候选。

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

## 语义召回与中文错字容错（本阶段）

### Embedding 配置与向量索引

- `docker-compose.yml` 中现有服务为 Infinity `v2`，配置模型 `BAAI/bge-small-zh-v1.5`，模型注释标明输出 512 维；调用协议为 OpenAI-compatible `POST /embeddings`，请求 `{ "model": "...", "input": ["..."] }`，响应读取 `data[].embedding`。之前课程搜索没有调用该服务，Qdrant 中的 RAG 向量也没有被当作课程向量使用。
- 搜索配置在允许修改的 profile 配置文件中：`aitutor.course-search.embedding.endpoint`、`model`、`dimensions`；模板 `backend/src/main/resources/application-dev.example.yaml` 给出环境变量 `AITUTOR_COURSE_SEARCH_EMBEDDING_ENDPOINT`、`AITUTOR_COURSE_SEARCH_EMBEDDING_MODEL`、`AITUTOR_COURSE_SEARCH_EMBEDDING_DIMENSIONS` 及本地开发默认值。生产应从环境注入，不要把凭证放入仓库；本服务不需要凭证。不得修改 `application.yaml`。
- 本机后端默认用 `http://localhost:8081`；后端也运行在 Compose 网络时改为 `http://embedding:7997`。未配置 endpoint 时采用本机默认值；确保先启动 `docker compose up -d embedding`。服务不可用时启动回灌/搜索会明确报错，不会降级为关键词搜索。
- 默认新索引为 `teacher-custom-course-v2`：`embedding` 是 `dense_vector`，维度取上述配置，使用 `cosine`；课程向量由课程名、学院、教师名、简介拼接生成，每批最多 32 条。ES 8.17.3 已实测接受 `POST /<index>/_search` 顶层 `knn` 字段、`query_vector`、`k`、`num_candidates` 和学科 filter；不使用已弃用的 `/_knn_search` API。课程索引始终由 MySQL 全量回灌重建；旧 v1 保留不动，切换/回滚按“新索引回灌、验收、切换、再清理旧索引”操作。
- 启动回灌、课程新增/更新与 Canal 消费均先生成向量，维度或响应条数不匹配、Embedding/ES 请求失败时不会写入无向量文档。`canal` 模式将错误抛回消费者、失败消息不提交 offset 并持续重试；`direct` 模式在事务已提交后记录同步失败并标记未初始化，下一次搜索/写入会从 MySQL 重新回灌重试，不是持久重试队列。Embedding 不可用时搜索明确返回服务错误，不会静默退回纯 BM25；需先恢复服务再重试。

### BM25 / 向量融合

- 每次搜索分别取得精确 BM25 候选、BM25 fuzzy/字符 n-gram 候选和 dense-vector kNN 候选，再按 Reciprocal Rank Fusion 合并：`1/(60+rank)`，精确 BM25 权重 2、容错 BM25 权重 1、语义权重 1；非 fuzzy 的 BM25 命中固定排在容错/纯语义候选之前。返回 `score` 是融合分，不再是单路 ES 原始 BM25 分。
- `courseName` 的 IK 分析器、高亮字段及 subject filter 保留；高亮来自 BM25 响应，纯向量命中没有关键词高亮。联想仍只使用课程名，不调用向量；前缀、fuzzy 和字符 n-gram 候选经过 MySQL 发布状态复核，选中课程名后可直接作为搜索词。
- 为按现有页号融合，kNN 的 `k` 随 `(page+1)*size` 增长；`num_candidates` 最大 10000。深页会增加开销。`total` 至少保留 BM25 总数/当前融合候选数，但向量只取 top-k，因此混合检索的总数不是全语料语义命中数。

### 可验收中文错字样例

- 除 IK fuzzy 外，课程名增加 1–3 字符 n-gram 子字段；容错词长至少 4 个 Unicode 字符，空白分词边界在 n-gram 查询前规整，`minimum_should_match=60%`。正确/精确 BM25 仍有更高优先级。短查询不启用 n-gram，降低误召回；高亮只保证 BM25 实际匹配到的词项。
- 已在项目配置的 ES 8.17.3 + IK 上用临时索引和已发布课程标题 `机器学习导论` 验证；对照非目标课程 `机器视觉导论`、`机械工程导论`，以下每条搜索只召回目标 id `42`，未召回两个对照项；错写联想 `机器学系` 也返回 `42`，选中后精确标题查询返回 `42`：

| 输入 | 样例类型 | 结果 |
|---|---|---|
| `机器学习导论` | 正确输入 | 仅 `42` |
| `机器学夕导论` | 单字替换 | 仅 `42` |
| `机学习导论` | 漏字 | 仅 `42` |
| `机器学习基础导论` | 多字/插入 | 仅 `42` |
| `机器学系导论` | 同音字（习/系） | 仅 `42` |
| `机器 学习 导论` | 分词边界变化 | 仅 `42` |

- 集成样例测试可在有 ES 8.17.3 + IK 的环境运行；它会创建并在 finally 中删除唯一命名的临时索引：
  `mvn -f backend\\pom.xml "-Dtest=CourseSearchTypoIntegrationTest" "-Dcourse-search.es-endpoint=http://localhost:9200" test`
- 单元/请求构造/融合测试：
  `mvn -f backend\\pom.xml "-Dtest=CourseSearchServiceTest,CourseEmbeddingClientTest" test`
- 容错仅代表上述短样例和指定对照标题的实测，不保证课程语料上的全召回/零误召回。拼音输入、多处错字、过短词、与其他课程共享大量字符的查询仍可能漏召回或误召回，必须用实际课程库评估。ES 集成样例验证了 n-gram 查询、提示和精确搜索；Embedding 容器未运行时不能将其误报为端到端语义质量验收。

## 当前限制

- 课程语义召回使用现有本地 bge-small-zh-v1.5，不提供拼音输入或通用纠错；模型服务不可用会使搜索失败。
- 原有页号接口仍限制为浅分页；任意深度的连续结果使用 PIT/search_after 游标接口，不执行深偏移。
- 首次回灌会将当前已发布课程读入应用内存后分批写 ES；极大课程目录需要单独增加流式/分页回灌。下架/删除由同步事件删除 ES 文档，搜索结果仍会由 MySQL 过滤。
- `direct` 模式不是持久事件队列；如需故障期间可重试的同步，使用 `canal`。ES 不可用时搜索返回统一业务错误，不回退为 MySQL LIKE。
- 本次端到端验证使用 MySQL 固定 ID 隔离数据和单节点本地服务；生产级凭证/权限、保留策略、高可用及并发故障演练不在验收范围。

## PIT 游标顺序检索（本阶段）

- 原有 `search` 页号接口不变，仍只支持浅分页。新增 `GET /api/v1/student/custom-courses/search/cursor?keyword=机器学习&size=20&subjectType=1&cursor=...`；首次省略 `cursor`，之后原样传回响应中的 `cursor`。响应的 `total` 是 PIT 快照内 ES 关键词候选总数，`hasMore=false` 时 `cursor=null`。MySQL 仍复核当前发布状态，故响应 `results` 可能少于 ES 页大小。
- 游标查询固定 PIT 快照，以 `_score desc, id asc` 排序；课程 ID 是唯一 tie-breaker。每个结果页的 ES `sort` 原值连同 PIT ID、已读计数及搜索条件封装进 AES-GCM 加密 token，并绑定学生、关键词、学科和 size。token 只能在当前后端进程有效，重启后必须重新开始。PIT keep-alive 为 2 分钟；非法、条件不符或 PIT 过期返回参数错误。主动释放使用 `DELETE /api/v1/student/custom-courses/search/cursor?cursor=...`；正常到达末页会自动关闭 PIT。
- 从游标起点必须按页连续请求；search_after 不是任意页随机跳转，也不使用深偏移 `from/size`。更改筛选条件、size 或学生身份必须从无 cursor 的新搜索开始。客户端应在放弃搜索时主动关闭游标。
- 十百万条独立数据验收脚本不会随应用启动运行，也不使用课程索引：`python scripts\course-search-cursor-acceptance.py --endpoint http://127.0.0.1:9200 --confirm-write-test-index --delete-index-after`。脚本要求显式确认写入，生成随机的 `course-cursor-acceptance-*` 索引（单分片、零副本），导入 10,000,000 个含全文字段的合成文档（默认 bulk 10,000 条）；然后以 `match` 查询 `fulltext search`，使用 PIT + `search_after`、每页最多 1,000 条，顺序遍历到第 4,100,010 条，并核对无重复/遗漏。最后一页自适应为 10 条，精确取回第 4,100,001–4,100,010 条。索引默认保留；验收完成后可加 `--delete-index-after` 清除本次随机测试索引。批量导入对可重试的网络错误和 ES 暂时过载做有限次重试；文档 ID 固定，重复 bulk 写入幂等。若 ES 启用 Basic Auth，可通过当前 shell 环境变量 `ES_USERNAME`、`ES_PASSWORD` 注入；不在命令参数或仓库记录凭证。脚本拒绝非 ES 8.17.3，并在结果中记录 ES 版本、批量大小、导入/遍历耗时、主机 RAM/CPU 和 ES 堆/磁盘条件。
- 后端自动化逻辑测试：`mvn -f backend\pom.xml "-Dtest=CourseSearchServiceTest" test`，覆盖并列 `_score` 的 ID 稳定排序、连续游标、失效 PIT、显式关闭及不足一页终止。
- 十百万条数据验收已在本机 Elasticsearch 8.17.3 单节点实际完成：Windows 11、24 CPU、ES heap 512 MiB；bulk 10,000 条导入耗时 249.138 秒，10,000,000 条全文检索命中，按 1,000 条页连续遍历 4,100,010 条耗时 109.827 秒，最终页返回 10 条。目标记录 ID/ordinal 为 `04100001`/4,100,001 至 `04100010`/4,100,010，排序稳定且无重复或遗漏；导入阶段一次暂时网络错误重试后成功。测试索引已由脚本删除，未改动课程索引或其他索引。

## 固定关键词排名任意跳页网页演示

- 页面 `/demo/keyword-rank-search` 和接口 `GET /api/v1/demo/keyword-rank-search` 是独立演示，不改动课程搜索 API、MySQL 或 `teacher-custom-course-v2`。页面沿用登录鉴权；所有已登录学生、教师和管理员可访问。
- 该演示只允许固定关键词 `fulltext search`，按 `ordinal asc, id asc` 建立稳定排名。种子脚本先导入合成源数据，再离线通过 PIT/search_after 扫描固定查询结果并生成独立排名快照；每次网页翻页按 rank 范围直接读取快照，不执行 `from/size` 深偏移、不从第一页遍历，也不在请求期间重建快照。
- 默认索引为 `keyword-rank-demo-v1-source` 和 `keyword-rank-demo-v1-snapshot`。索引前缀只能为 `keyword-rank-demo-*`；脚本拒绝覆盖已有索引，默认保留索引。只有显式添加 `--delete-index-after` 才会删除本次成功创建的演示索引。Basic Auth 可在当前进程环境设置 `ES_USERNAME` 和 `ES_PASSWORD`；不可将凭证放到命令行参数、代码或日志中。

### 本地启动和跳到目标页

1. 启动本地 Elasticsearch：`docker compose up -d elasticsearch`。后端仍需按项目现有 `dev` 配置启动其既有依赖（MySQL、Redis、MongoDB）；本演示本身不访问或写入 MySQL。
2. 在仓库根目录准备独立演示数据。默认导入 10,000,000 条并构建快照；这一步是离线操作，构建时长取决于 ES 资源：

   ```powershell
   python scripts\keyword_rank_demo_seed.py --endpoint http://127.0.0.1:9200 --confirm-write-test-index
   ```

   开发验证可改用小规模数据：`python scripts\keyword_rank_demo_seed.py --endpoint http://127.0.0.1:9200 --count 50 --batch-size 10 --search-page-size 10 --index-prefix keyword-rank-demo-smoke --confirm-write-test-index`。使用非默认前缀时，在后端进程启动环境设置 `AITUTOR_KEYWORD_RANK_DEMO_SNAPSHOT_INDEX=keyword-rank-demo-smoke-snapshot`。脚本会验证总数、连续排名与 ID、无重复/遗漏以及可用数据集的末页；默认千万级数据还会核对第 4,100,001–4,100,010 名记录。若导入成功但排名快照构建期间中断，可用同一前缀和数据规模运行 `python scripts\keyword_rank_demo_seed.py --endpoint http://127.0.0.1:9200 --confirm-write-test-index --resume-existing`，它只会在确认源数据数目和已有排名连续前缀后续建快照。
3. 使用已配置本地 `dev` profile 和依赖的后端，在仓库根目录启动：

   ```powershell
   mvn -f backend\pom.xml spring-boot:run
   ```

   前端在另一个 PowerShell 窗口启动：

   ```powershell
   Set-Location frontend
   npm run dev -- --host 127.0.0.1
   ```

4. 浏览器打开 `http://127.0.0.1:5173/demo/keyword-rank-search`，按现有登录流程登录；保持关键词 `fulltext search`，搜索后将页码输入 `410001` 并点“跳转”。默认 10,000,000 条数据应显示总页数 1,000,000，且返回排名 4,100,001–4,100,010。

### 针对性测试

- `mvn -f backend\pom.xml "-Dtest=KeywordRankDemoServiceTest" test`：覆盖固定关键词、总页数、目标页直接读取、最后一页、非法页码和空结果。
- `python -m unittest scripts.test_keyword_rank_demo`：覆盖小规模排名快照记录、固定查询/排序和连续性校验。普通测试不会导入千万级文档。
