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
- 首次回灌会将当前已发布课程读入应用内存后分批写 ES；极大课程目录需要单独增加流式/分页回灌。索引中意外残留的下架记录会由 MySQL 过滤，可能令某页少于请求条数。
- 同步采用应用事务提交事件，不运行 Canal。若 ES 在发布事件时不可用，后端会记录错误并使后续搜索触发回灌；未发布文档即使仍残留，也会被 MySQL 二次校验阻止返回。ES 本身不可用时搜索返回统一业务错误，不回退为 MySQL LIKE。
