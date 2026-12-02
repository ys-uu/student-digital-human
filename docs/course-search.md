# 已发布课程关键词搜索（阶段 1）

## 架构与索引

- MySQL `teacher_custom_course` 是权威数据源；只索引 `published_at` 非空且教师账号有效的自建课程。
- Elasticsearch 8.17.3 保存可重建副本，中文分词使用同版本 IK 插件：索引时 `ik_max_word`，查询时 `ik_smart`。
- Qdrant 和 bge Embedding 仍只供现有 RAG 使用，本阶段不访问、不修改它们。
- 后端启动时创建映射并回灌已发布课程；教师发布/下架事务提交后应用事件更新/删除 ES 文档。搜索命中仍由 MySQL 复核发布状态和学生互动信息。

## 本地运行

1. 在仓库根目录执行 `docker compose up -d elasticsearch`。首次构建会下载 Elasticsearch 与 IK 插件，需要满足 Elasticsearch 对宿主机 `vm.max_map_count` 的要求。
2. 后端默认连接 `http://localhost:9200`，首次成功连接后自动创建 `teacher-custom-course-v1` 索引并回灌数据。自定义地址可通过 Spring 属性 `aitutor.course-search.endpoint` 配置；容器内后端应指向 `http://elasticsearch:9200`。
3. 学生登录后调用下方接口。开发 ES 关闭认证且只绑定本机回环地址，不应照搬到生产；生产必须启用 ES 认证、TLS 和网络隔离。

## 接口契约

`GET /api/v1/student/custom-courses/search?keyword=机器学习&subjectType=1&page=0&size=20`

- 学生角色；`keyword` 必填，最多 100 字；`subjectType` 可选，范围 1–6；`page` 为从 0 开始的页号（0–100），`size` 为 1–50。
- 统一 `Result` 的 `data` 为 `{ results, page, size, total }`。每项含 MySQL 当前课程 `course`、ES 相关度 `score` 和结构化 `highlights`；高亮片段作为文本返回，前端不使用不安全的 HTML 注入。
- ES 按课程名、学院、教师名和简介进行 BM25 相关度排序，课程名权重最高；`subjectType` 为 ES 过滤条件。

## 当前限制

- 本阶段只实现关键词检索。无联想、拼写容错或语义召回；中文错别字容错及混合排序留待后续阶段。
- 当前页号上限是普通浅分页保护，不支持任意深偏移；PIT/search_after 和大规模验收属于独立阶段。
- 首次回灌会将当前已发布课程读入应用内存后分批写 ES；极大课程目录需要单独增加流式/分页回灌。索引中意外残留的下架记录会由 MySQL 过滤，可能令某页少于请求条数。
- 同步采用应用事务提交事件，不运行 Canal。若 ES 在发布事件时不可用，后端会记录错误并使后续搜索触发回灌；未发布文档即使仍残留，也会被 MySQL 二次校验阻止返回。ES 本身不可用时搜索返回统一业务错误，不回退为 MySQL LIKE。
