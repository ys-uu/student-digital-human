# 成员 C 技术答辩与联调手册

基线 HEAD 7201f04 · [36 个接口与逐文件行号](member-c-index.md) · [小组分工第 5 节](五人模块分工与验收计划(全员).md#L119) · [历史验收案例](homework-acceptance.md#L3)

本机 Git 用户 Yuan-Lianyi，bf257c4 写明“成员 C 一期交付”。以下按该身份推定。当前分支该作者有 21 次提交，其中 10 次非合并，涉及 144 个历史路径。合并他人 PR 不作为独立实现证据。评分表《软件工程》期末答辩评分标准（2024级）(定稿).xls 的 Sheet2 第 5–15 行按个人考核 70 分，最高档 57–70 要求找到代码、解释业务、熟悉联调。表中没有个人名单或各类固定分值。

**主责**为试卷浏览、作业与题库回归及完善、错题练习、只读学情数据。最低验收先演示试卷，再走发布到批改。分工中 AI 出题和原卷智能解析属于二期，下面的题解取自题库，不能据此宣称实现 AI 解析。另有提交可证明参与推荐、课程检索、教务、知识库选择、防刷、教师分析及三端导航。公共基础设施只讲调用关系。

## 一、按评分表顺序准备

|行与类别|个人可展示的业务和代码|老师要求验证时怎么做，哪些结论有限制|
|---|---|---|
|6 项目搭建与持久化|主讲。见下方 13 点和发布、交卷链路。|打开页面、请求、服务和 SQL，展示一次成功与一次非法输入。|
|7 RBAC|应用层主讲。团队 [JwtUtil L1](../backend/src/main/java/com/edu/aitutor/framework/jwt/JwtUtil.java#L1) 签发解析、[JwtAuthenticationFilter L1](../backend/src/main/java/com/edu/aitutor/framework/security/JwtAuthenticationFilter.java#L1) 认证、[RbacController L1](../backend/src/main/java/com/edu/aitutor/module/rbac/controller/RbacController.java#L1) 角色授权管理。个人模块 [ExamPaperController L45](../backend/src/main/java/com/edu/aitutor/module/homework/controller/ExamPaperController.java#L45) 同时检查学生角色和 exam:view，[HomeworkAccess L32](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L32) 再核对发布人。|登录看返回权限与后续 Authorization，隐藏令牌。换教师访问学生详情，再用同角色另一教师打开他人作业，分辨接口拒绝和数据范围拒绝。角色维护用测试角色观察保存和重新登录。|
|8 内存数据库|主讲推荐快照和限流。[CourseFeatureStore L35](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L35) 使用 Redis Hash、Lua、过期与原子替换。团队权限缓存看 [PermissionCacheRedisRepository L1](../backend/src/main/java/com/edu/aitutor/module/rbac/repository/PermissionCacheRedisRepository.java#L1)。|核对 TTL、变更事件与回读。定时刷新降低热点并发回源，空快照降级，单一快照过期仍可能影响推荐。穿透可用参数校验和短期空值，击穿可用互斥刷新，雪崩可做过期抖动。后几项是设计选项，勿声称都已部署或 Redis 已分片。|
|9 数据大屏与实时推荐|主讲采集、存储、窗口计算与排序。大屏共用 [EChart.vue L1](../frontend/src/views/admin/dashboard/components/EChart.vue#L1) 和 [useDashboardSocket.js L1](../frontend/src/composables/useDashboardSocket.js#L1)。|切换页面观察图表销毁、窗口缩放、重复订阅和断流状态。推荐通过行为后重新请求验证，不能把定时计算说成 WebSocket 推送。|
|10 日志技术|主讲 [StudentHomeworkWorkService L182](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L182) 与 [TeacherHomeworkService L173](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L173) 的业务日志。共用 [TraceIdFilter L1](../backend/src/main/java/com/edu/aitutor/framework/log/TraceIdFilter.java#L1)、[OperationLogAspect L1](../backend/src/main/java/com/edu/aitutor/module/audit/aspect/OperationLogAspect.java#L1)、[logback-spring.xml L1](../backend/src/main/resources/logback-spring.xml#L1)。|按请求 TraceId 查运行日志和 operation_log，核对操作者、提交号和结果。AOP 统一记录操作，业务日志解释分支。恢复数据库需要备份和 binlog 等独立机制，审计日志不足以还原全库。|
|11 安全策略|主讲防刷、数据越权、参数化 SQL、答案隐藏。[AntiCrawlerFilter L55](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L55)、[HomeworkMapper L46](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L46)、[HomeworkViewAssembler L1](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkViewAssembler.java#L1)。|合法测试账号验证跨人访问被拒、草稿无答案。SQL 值用参数绑定，动态排序需白名单。XSS 看输出转义，CSRF 看凭证是否自动携带，SSRF 看目标地址限制，上传看类型、大小和路径。环境变量不等同密文，未据此认领配置加密、字段加密或解密注解。|
|12 文件分片与续传|团队文件入口 [FileController L1](../backend/src/main/java/com/edu/aitutor/module/file/controller/FileController.java#L1)、[FileStorageService L1](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java#L1)。成员 C 试卷详情返回 analysisUrl。|打开附件看真实请求。未从该业务确认分块校验重传、按序合并、断点保存或秒传，不能用普通下载证明。|
|13 全文检索|参与课程搜索，[CourseSearchService L147](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L147) 游标、[CourseSearchService L486](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L486) 多字段匹配、[CourseSearchService L680](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L680) 分词与映射。|搜课程、翻页、修改发布状态再搜，核对结果与数据库。具体见第三节。|
|14 消息队列|关联课程索引同步，团队 [CourseSearchCanalConsumer L45](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L45)、[CourseSearchKafkaConfig L1](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchKafkaConfig.java#L1)。|对照事件、消费日志、索引。核查生产确认、Broker 副本、消费位点，按业务 ID 幂等和同键分区，积压看 lag。这些是检查项，消费者代码本身无法证明三端保证。|
|15 实时聊天与 WebSocket|参与课程知识库选择。团队 [WebSocketHandshakeInterceptor L1](../backend/src/main/java/com/edu/aitutor/framework/web/WebSocketHandshakeInterceptor.java#L1)、[PrivateWebSocketHandler L1](../backend/src/main/java/com/edu/aitutor/module/privatechat/websocket/PrivateWebSocketHandler.java#L1)。|Network 的 WS 看 101 和帧，断网后观察心跳、重连间隔、恢复历史。HTTP 200 不能证明升级。多实例广播和离线补发需单独验证，不归为 C 的已实现成果。|

### 第 6 行逐项定位

1. [HomeworkForms L39](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L39) 校验题号、答案和 is_final，[HomeworkForms L53](../backend/src/main/java/com/edu/aitutor/module/homework/dto/HomeworkForms.java#L53) 约束成绩精度。负数验证 DTO，超满分验证业务层。
2. [AitutorApplication L1](../backend/src/main/java/com/edu/aitutor/AitutorApplication.java#L1) 启动 Spring Boot，Vue 调 [homework.js L1](../frontend/src/api/v1/homework.js#L1)，再由 [request.js L1](../frontend/src/utils/request.js#L1) 发请求。具体步骤见末节。
3. Controller 取当前身份，Service 编排事务，Mapper 执行 SQL，VO 控制响应。举 MyBatis 接口代理、Spring 事务代理为例。
4. [HomeworkRules L1](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkRules.java#L1) 复用判分规则，[AnswerField.vue L1](../frontend/src/views/homework/AnswerField.vue#L1) 复用答题控件，[CourseFilter.vue L1](../frontend/src/views/homework/CourseFilter.vue#L1) 复用筛选。
5. 展示构造注入、BigDecimal 分数、参数化日志和异常转换。全量阿里规范合规需要独立检查报告。
6. [HomeworkRequestAdvice L21](../backend/src/main/java/com/edu/aitutor/module/homework/controller/HomeworkRequestAdvice.java#L21) 处理请求异常，观察前端提示和服务日志，避免对外暴露堆栈。
7. GET 查询、POST 发布、PUT 编辑、PATCH 批改、DELETE 归档。完整路径看附录。
8. [AntiCrawlerFilter L55](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L55) 请求进入业务前匹配规则，[SecurityConfig L1](../backend/src/main/java/com/edu/aitutor/framework/security/SecurityConfig.java#L1) 看安全链。
9. [HomeworkMapper L46](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkMapper.java#L46) 展示 MyBatis 注解 SQL 与参数绑定。[pom.xml L116](../backend/pom.xml#L116) 是依赖位置。
10. 在 IDEA 查看运行时 DataSource 类型与连接池配置。仅由依赖无法确认实际池参数。作业并发依靠数据库事务和行锁，系统按模块组织，勿称微服务分布式锁。
11. homework_question 连接作业与题目，homework_submission 连接作业与学生，answer_record 保存作答，wrong_question 聚合错题。[StudentHomeworkWorkService L195](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L195) 拒绝重复或不属于本次作业的题号，[HomeworkQuestionService L76](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L76) 查看删除保护。逻辑关联需服务端验证。
12. [StudentHomeworkWorkService L135](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L135) READ_COMMITTED 写事务。提交包含合法题和非法题的草稿，核对原记录未部分更新。默认非受检异常会触发 Spring 回滚，正常返回不会自动回滚。
13. [FileStorageService L1](../backend/src/main/java/com/edu/aitutor/module/file/service/FileStorageService.java#L1) 查看存储适配和当前 profile，结合试卷附件演示实际访问。未验证跨环境本地路径自动切换。

## 二、从页面一路跟到数据库

以下接口均省略 /api/v1。浏览器 Network 保留请求，IDEA 打开文件按 Ctrl+G 输入行号。先记 courseId、homeworkId、questionId，再记开始作答返回的 submissionId。后者标识某个学生的一次提交，不能用作业 ID 替代。

### 1 试卷浏览 · 最低验收

学生 [ExamPapers.vue L1](../frontend/src/views/homework/ExamPapers.vue#L1) 按课程、年份、类型筛选 → [examPapers.js L1](../frontend/src/api/v1/examPapers.js#L1) → GET /exam-papers → [ExamPaperService L27](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java#L27) → [ExamPaperMapper L16](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/ExamPaperMapper.java#L16)。核对有效课程、班级、已发布且未删除的试卷。点 [ExamPaperDetail.vue L1](../frontend/src/views/homework/ExamPaperDetail.vue#L1) → GET /exam-papers/{paperId} → [ExamPaperService L40](../backend/src/main/java/com/edu/aitutor/module/homework/service/ExamPaperService.java#L40)。无权或不存在返回不可访问。Mapper 将 exam_paper.question_ids 展成带顺序的行，同课程关联 question 和 knowledge_point，按 paper_order 返回。检查原卷顺序、选项、答案、解析、考点，换不可见课程复测。样例见 [exam-papers.sql L1](../docs/sql/demo/exam-papers.sql#L1)。

### 2 题库 → 教师发布

[QuestionBank.vue L1](../frontend/src/views/teacher/homework/QuestionBank.vue#L1) 维护题目，[SharedQuestionPicker.vue L1](../frontend/src/views/teacher/homework/SharedQuestionPicker.vue#L1) 选公共题 → /teacher/questions/batch-import 或 /shared/copy（后者接在 /teacher/questions 后）→ [HomeworkQuestionService L83](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L83) 批量导入、[HomeworkQuestionService L137](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkQuestionService.java#L137) 复制。检查有效与非法项、重复复制、已引用题删除。再打开 [TeacherHomeworkForm.vue L222](../frontend/src/views/teacher/homework/TeacherHomeworkForm.vue#L222) → publishHomework → POST /homeworks → [TeacherHomeworkController L54](../backend/src/main/java/com/edu/aitutor/module/homework/controller/TeacherHomeworkController.java#L54) → [TeacherHomeworkService L68](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L68)。检查任教关系、选题和分值，跟进 HomeworkMapper 的主表及关联表写入。编辑走 L88，归档走 L119。用另一教师验证无法修改。

### 3 学生开始 → 暂存 → 交卷

- [StudentHomeworkDetail.vue L148](../frontend/src/views/homework/StudentHomeworkDetail.vue#L148) → POST /homeworks/{homeworkId}/start → [StudentHomeworkWorkService L64](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L64)。连续点两次核对同一提交号。刷新通过详情或 /homeworks/{homeworkId}/submission 读回。
- [StudentHomeworkDetail.vue L155](../frontend/src/views/homework/StudentHomeworkDetail.vue#L155) → POST /homeworks/submissions/{submissionId}/answers → [StudentHomeworkWorkService L84](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L84)。页面给 question_id、user_answer、is_final=0。暂存应回显自己的答案且不泄露标准答案。L113 是 is_final=1 的逐题提交分支，不能把普通暂存讲成判分。
- [StudentHomeworkDetail.vue L176](../frontend/src/views/homework/StudentHomeworkDetail.vue#L176) → POST /homeworks/submissions/{submissionId}/submit → [StudentHomeworkController L75](../backend/src/main/java/com/edu/aitutor/module/homework/controller/StudentHomeworkController.java#L75) → [StudentHomeworkWorkService L136](../backend/src/main/java/com/edu/aitutor/module/homework/service/StudentHomeworkWorkService.java#L136)。L203 先验归属，再经 [HomeworkAccess L37](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L37) 锁 homework 主记录并复读。同一作业的不同学生也会竞争这把锁，适合解释一致性与并发代价。L140 已交直接返回。L149 合并草稿，L163 判未判题，非空错答才 addWrong，correct=3 标记待批。L177 按截止时间写状态 2 或 3，允许迟交还要看 [HomeworkAccess L47](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkAccess.java#L47)。待批时总分为空，客观分单独保存。核对 [HomeworkSubmissionMapper L1](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkSubmissionMapper.java#L1) 和 [HomeworkWrongMapper L1](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkWrongMapper.java#L1)。重复交卷不应重复增加错题次数。

### 4 教师批改 → 统计 → 学情

[Submissions.vue L217](../frontend/src/views/teacher/homework/Submissions.vue#L217) → PATCH /homeworks/submissions/{submissionId}/grade → [TeacherHomeworkService L152](../backend/src/main/java/com/edu/aitutor/module/homework/service/TeacherHomeworkService.java#L152)。校验已提交、发布人、主观上限和总分。服务端使用 BigDecimal 相加，不能信任浏览器传来的 total_score。L130 看提交名单，L142 看答卷，L178 看统计。学生刷新详情核对评语与成绩。

用 4 分客观题和 8 分主观题做对照。第一人客观 0、主观 7，第二人待批时均分仍为 7。第二人得 12 后均分 9.5，改成 9 后均分 8。只有整卷主观分时不能推导逐题正确率。此为仓库历史验收样例，现场 ID 以请求为准。

[HomeworkStudyStatisticsService L24](../backend/src/main/java/com/edu/aitutor/module/studystat/service/HomeworkStudyStatisticsService.java#L24) → [HomeworkStudyService L24](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkStudyService.java#L24) → [HomeworkStudyMapper L1](../backend/src/main/java/com/edu/aitutor/module/homework/mapper/HomeworkStudyMapper.java#L1)。按学生、课程、时间范围检查提交量、有效判题和成绩。暂存不算交卷，迟交算提交，练习可进入学习活动口径，不改变正式作业分数。教师侧另看 [TeacherAnalyticsService L78](../backend/src/main/java/com/edu/aitutor/module/studystat/service/TeacherAnalyticsService.java#L78) 总览、L116 班级、L160 学生画像，核对相同范围，避免混用每日汇总与单次作业。

### 5 错题 → 重做或同类练习 → 掌握度

[WrongBook.vue L1](../frontend/src/views/homework/WrongBook.vue#L1) 查询 /wrong-book、/wrong-book/topics 和 /wrong-book/stats，按课程、知识点、掌握度核对列表与计数。[PracticeDialog.vue L1](../frontend/src/views/homework/PracticeDialog.vue#L1) 请求 /questions/{id}/retry 或 /similar，提交 POST /questions/{id}/practice → [HomeworkWrongService L73](../backend/src/main/java/com/edu/aitutor/module/homework/service/HomeworkWrongService.java#L73)。路径是来源题，表单是目标题。后端重新查本人来源与候选，防止继续提交已失效的旧题。答对时若目标题已有错题记录则置掌握度 2，答错累加目标题。用待交作业占用候选题，复测旧题被拒。手动更新走 PATCH /wrong-book/{id}/mastery。

## 三、其他有提交证据的功能

|功能|页面、技术及流转|现场联调|
|---|---|---|
|教务与班级 4cd5501|[TeachingSetup.vue L1](../frontend/src/views/admin/TeachingSetup.vue#L1)、[EnrollmentWorkspace.vue L1](../frontend/src/components/EnrollmentWorkspace.vue#L1) → [enrollment.js L1](../frontend/src/api/v1/enrollment.js#L1) → [EnrollmentController L87](../backend/src/main/java/com/edu/aitutor/module/enrollment/controller/EnrollmentController.java#L87) 课程模板，L118 授课分配，L145 学生班级，L157 申请，L186 教师审核 → [EnrollmentService L45](../backend/src/main/java/com/edu/aitutor/module/enrollment/service/EnrollmentService.java#L45)、[ClassJoinMapper L1](../backend/src/main/java/com/edu/aitutor/module/enrollment/mapper/ClassJoinMapper.java#L1)。|按管理员、教师、学生切换，核对学院、课程、班级和授课人。申请前后分别刷新学生班级与教师名单。|
|自建课 f89910b|[CustomCourses.vue L1](../frontend/src/views/teacher/CustomCourses.vue#L1) → [courses.js L1](../frontend/src/api/v1/courses.js#L1) → [CourseController L121](../backend/src/main/java/com/edu/aitutor/module/course/CourseController.java#L121) 新建、L150 编辑、L157 发布 → [CourseService L1](../backend/src/main/java/com/edu/aitutor/module/course/CourseService.java#L1)、[CourseMapper L1](../backend/src/main/java/com/edu/aitutor/module/course/CourseMapper.java#L1)。|记录自建课 ID，发布前后用学生端搜索和查看详情，检查学院筛选，区分模板、授课实例和自建课。|
|行为与推荐 f89910b、c9f2043|[RecommendedCourses.vue L146](../frontend/src/views/student/RecommendedCourses.vue#L146) → [track.js L1](../frontend/src/utils/track.js#L1) → POST /track/batch → [TrackController L36](../backend/src/main/java/com/edu/aitutor/module/track/controller/TrackController.java#L36) → [TrackService L38](../backend/src/main/java/com/edu/aitutor/module/track/service/TrackService.java#L38) 校验事件，L78 持久化，L101 事务提交后处理。|Network 看曝光与点击，核对 track_event。[FeatureService L45](../backend/src/main/java/com/edu/aitutor/module/track/service/FeatureService.java#L45) 是通用行为窗口，GET /track/feature/mine 查看个人特征。课程排序另走下方快照。|
|课程全文检索|GET /student/custom-courses/search 或 /search/cursor（同前缀）→ [CourseSearchService L101](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchService.java#L101)。索引用 ik_max_word，查询用 ik_smart，字符 ngram 辅助。id 用 keyword，courseName 用 text。L502 模糊匹配，L544 向量候选。|连续翻页检查 search_after 的排序值。团队 Canal → Kafka → [CourseSearchCanalConsumer L45](../backend/src/main/java/com/edu/aitutor/module/course/CourseSearchCanalConsumer.java#L45) 收集受影响 ID，再看数据库与 ES。索引有延时，需核对组件和消费状态。向量分支是否启用以当前配置为准。|
|课程知识库 df80fb3|[aiChatApi.js L1](../frontend/src/api/aiChatApi.js#L1) → [ChatController L1](../backend/src/main/java/com/edu/aitutor/module/chat/controller/ChatController.java#L1) → [ChatService L442](../backend/src/main/java/com/edu/aitutor/module/chat/service/ChatService.java#L442) 可选课程、L455 查询知识库、L288 切换 → [CourseKnowledgeBaseMapper L1](../backend/src/main/java/com/edu/aitutor/module/chat/mapper/CourseKnowledgeBaseMapper.java#L1)。|用已入班有知识库、没有可用知识库的课程分别创建和切换，观察后端与下拉状态。贡献范围为可用性校验，不认领模型、向量入库或整个聊天。|
|反爬防刷 af3426c|[AntiCrawlerFilter L55](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerFilter.java#L55) → [AntiCrawlerGuard L101](../backend/src/main/java/com/edu/aitutor/framework/security/AntiCrawlerGuard.java#L101) → [AntiCrawlerRedisRepository L1](../backend/src/main/java/com/edu/aitutor/framework/security/redis/AntiCrawlerRedisRepository.java#L1)。L35 检查封禁，L126 登录限制，L151 失败记录，L184 清除。|看 [AntiCrawlerProperties L1](../backend/src/main/java/com/edu/aitutor/framework/config/AntiCrawlerProperties.java#L1) 的规则，在 [AntiCrawlerFilterTest L1](../backend/src/test/java/com/edu/aitutor/security/AntiCrawlerFilterTest.java#L1) 跑模拟请求，对比放行和被限流的状态与响应头。避免对共享服务压测。|
|三端工作台 539d8e3|[RoleConsole.vue L1](../frontend/src/components/RoleConsole.vue#L1) → [menus.js L1](../frontend/src/config/menus.js#L1) → [consoleNav.js L1](../frontend/src/utils/consoleNav.js#L1)。group 和 from 保留来源，按角色和合法分组选择返回地址。|从教师作业组进入提交页再返回，检查来源。直接打开无来源链接，核对回退首页。运行 [test-console-nav.mjs L1](../scripts/test-console-nav.mjs#L1)。|

### 推荐为什么会变

[CourseFeatureStore L98](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureStore.java#L98) 默认每次任务完成后延迟 2 秒检查，有无新事件和空闲刷新间隔决定是否重算。L113 从 [CourseFeatureMapper L1](../backend/src/main/java/com/edu/aitutor/module/course/CourseFeatureMapper.java#L1) 按 24 小时、60 分钟、5 分钟窗口聚合物品和学生兴趣。L158 写临时 Hash，Lua 设置 45 秒 TTL 后 RENAME 替换正式键，避免读到半份快照。L132 读取超时或执行失败退回空特征。GET /student/custom-courses/recommendations → [CourseRecommendationService L28](../backend/src/main/java/com/edu/aitutor/module/course/CourseRecommendationService.java#L28) 读取 → L56 排序，L88 分数为热度 + min(2, 2 × 5分钟点击 / (5分钟曝光 + 5)) + min(6, 学科兴趣)。L61 还有新课替补逻辑。一次点击未必改变名次，应比较特征和候选得分。

## 四、现场联调顺序

1. 先确认演示依赖已运行。已有隔离库按 [README](../README.md#L36) 在 IDEA 以 dev,demo-db 启动 AitutorApplication 的 Debug，MySQL 13306、Redis 16379、MongoDB 37017。普通开发库使用 dev。同步脚本会覆盖演示库，不要在展示中直接重置。前端目录是 frontend，已有依赖时在仓库根执行 `npm --prefix frontend run dev`。重新登录，教师与学生使用两个浏览器会话。
2. F12 → Network → Fetch/XHR，打开 Preserve log。先看请求方法、真实 URL、参数、业务码和响应，再在 Controller 与 Service 断点 Step Over。401 先查登录，403 查权限，查不到记录先看用户、班级、发布状态和软删除。若断点没停，先确认代理指向调试实例、过滤器是否放行。
3. 现场用教师 T20001、学生 S2024001 作为历史样例，先确认当前库中同班同课。演示试卷，再发布两题作业。暂存一题后刷新，交卷后教师批改，切回学生核对成绩与错题。断点停在事务内时，另一个数据库连接可能还看不到变更，放行提交后再查。
4. 在隔离 MySQL 会话把下列 0 替换成刚抓到的 submissionId，查询均为只读。对比暂存、提交、批改三次结果。

```sql
SET @sid = 0;
SELECT id, homework_id, user_id, submit_status, grade_status,
       objective_score, subjective_score, total_score
FROM homework_submission WHERE id = @sid;
SELECT question_id, is_correct, score FROM answer_record
WHERE submission_id = @sid AND is_deleted = 0 ORDER BY id;
SELECT w.question_id FROM wrong_question w
JOIN homework_submission s ON s.user_id = w.user_id
WHERE s.id = @sid AND w.question_id IN
 (SELECT question_id FROM answer_record WHERE submission_id = @sid);
```

5. 先运行只读或单元测试。Maven 要装入 PATH 或换成本机 mvn.cmd 全路径。本次仓库缺少 wrapper 配置。本机用 Maven 3.9.9，显式加载 Mockito 5.23.0 避免动态挂载失败。四组后端测试 14 项通过，导航自测 16 项通过。

```powershell
node scripts/test-console-nav.mjs
mvn -o -f backend/pom.xml "-DargLine=-javaagent:$HOME/.m2/repository/org/mockito/mockito-core/5.23.0/mockito-core-5.23.0.jar" "-Dtest=HomeworkRulesTest,HomeworkRequestAdviceTest,HomeworkServiceLoggingTest,HomeworkStudyStatisticsServiceTest" test
```

6. 完整回归见 [member-c-phase1-smoke.mjs L4](../scripts/member-c-phase1-smoke.mjs#L4)。仅在隔离演示库配置 HOMEWORK_SMOKE_URL（后端根地址）和 HOMEWORK_SMOKE_PASSWORD（演示账号密码）后运行 `node scripts/member-c-phase1-smoke.mjs`，会新增测试数据。数据库集成测试需要 HOMEWORK_TEST_JDBC_URL、HOMEWORK_TEST_DB_USER、HOMEWORK_TEST_DB_PASSWORD，详见 [复验说明](homework-acceptance.md)。历史通过记录和本次实测应分开说明。

**答辩开场可直接说** “我负责成员 C 的作业、错题和试卷模块。我先按学生身份展示试卷可见范围和原卷顺序，再用一份含主观题的作业展示暂存、判分、批改与错题。请看这次请求里的提交号，前端、后端事务和数据库记录都可以用它对应起来。”

