# 学情统计与报告口径基线（成员D）

> 核对基线：`dev` 分支 2026-12-12 工作区代码
> 用法：✅ 是代码里已有实现或约束，直接沿用，不再讨论；⚠️ 是代码没落地，给出建议默认值，A / B / C 回一句确认即可。
> 相关文档：[五人模块分工与验收计划](五人模块分工与验收计划(全员).md) 第 6 章、[作业模块使用与验收](homework-acceptance.md)

## 0. 现状盘点

- 表已建齐：`study_stat_daily`、`knowledge_mastery`、`growth_report`，唯一键都已定好。
- 作业侧的事实读取和汇总已经写好：`HomeworkStudyService.read` + `HomeworkStudyStatisticsService.summarize`，有单测、有真实库验收记录，但**只到 Service 层，没有 Controller**。这套是 C 的代码，D 只把它当口径依据，实际不注入、不复用（见第 5.6 节与第 6 节）。
- 统计表目前只有演示数据在写：`docs/sql/v1.4_dashboard_demo.sql`（30 天）、`v1.5_dashboard_daily.sql`（当天）、`DashboardDemoSimulator`（默认关闭）。
- **已经存在的耦合**：`dashboard` 模块的模拟器会直接写 `study_stat_daily`（`ensureTodayStudyStat` / `increaseTodayStudyStat`），演示脚本也写 30 天数据。这是 D 要切断的第一条耦合。
- 学生学情页、周报、教师班级学情、日结任务、掌握度计算、报告生成：**全部为空**。前端菜单里 `成长报告`（FR-08）和 `班级学情`（FR-10）只有占位项，没有路由。

结论：口径不是从零约定，一半已经被 C 的代码定死了，下面先把这部分固化。

## 1. 已定口径 ✅

### 1.1 时间与日期

| 项 | 口径 | 依据 |
| --- | --- | --- |
| 业务时区 | `Asia/Shanghai` | `HomeworkRules` 显式定义 `ZONE`；MySQL 容器 `TZ: Asia/Shanghai` |
| 区间 | 左闭右开 `[from, until)`，日统计 = `[当日 00:00, 次日 00:00)` | `HomeworkStudyService.read` 的区间校验；`HomeworkStudyStatisticsService` 注释“半开区间的北京时间”（口径参照，D 不依赖这两个类） |
| 日期字段 | 日粒度用 `stat_date DATE`，不做时分秒 | `study_stat_daily.stat_date` |
| 日期归属 | 由应用层按 `Asia/Shanghai` 算，SQL 不依赖 `curdate()` | `HomeworkRules.now()` 的做法；大屏 mapper 用 `curdate()` 只适合演示 |

### 1.2 提交与判题

| 项 | 口径 | 依据 |
| --- | --- | --- |
| 已提交 | `submit_status in (2,3)`：2 按时提交、3 迟交；0 未开始、1 暂存不计 | `HomeworkStudyMapper.SUBMITTED_WORK` |
| 提交时间字段 | `submit_at` 落在统计区间内 | 同上 |
| 重复提交 | `homework_submission` 唯一键 `uk_hw_user(homework_id,user_id)`，一人一份，不会重复计数 | 建表语句 |
| 已判题 | `is_correct in (0,1,2)`：0 错、1 对、2 半对；3 待人工判定和 `NULL` 不计 | `HomeworkStudyMapper.submissionAnswers` |
| 同题去重 | 同一提交内同一题只取最新一条（`row_number() over(partition by submission_id, question_id order by id desc)`） | 同上 |
| 作答来源 | 作业 / 模考 `source_type in (1,4)`；同类练习 `source_type=3` 且 `submission_id is null`，按 `answer_time` 计 | 同上、`practiceAnswers` |
| 正确数 | 只算 `is_correct=1`；半对进分母、不进分子 | `HomeworkStudyStatisticsService` 及单测 |
| 正确率 | 正确数 ÷ 已判题数，保留 1 位小数 `HALF_UP`；分母为 0 返回 `null`，**不是 0%** | 同上 |
| 最终成绩 | 仅 `grade_status in (1,2)`（自动批改完成 / 教师批阅完成）返回 `total_score`；待批返回 `null` | `HomeworkStudyMapper` 的 `case when` |

这套口径已经写进 [作业模块使用与验收](homework-acceptance.md)：提交量 1 份、正确率 0/1、最终成绩 3/5 分，就是按上面规则算出来的。

### 1.3 课程、班级与权限归属

| 项 | 口径 | 依据 |
| --- | --- | --- |
| 课程键 | 统一 `course.id`（开课记录），不是 `course_catalog.id` | 各业务表外键；分工文档第 3.3 节 |
| 跨课程统计 | `study_stat_daily.course_id = 0` 表示跨课程 | 字段注释 |
| 学生属于哪些课程 | `class_member(member_type=1)` → `course.class_id` | `EnrollmentMapper.joined` |
| 班级学生范围 | `class_member.member_type=1 and is_deleted=0` | 同上 |
| 任课教师 | `course.teacher_id` | 建表语句 |
| 班主任 | `class_info.owner_teacher_id` | 建表语句 |
| 班级-课程关系 | 一门课挂一个班（`course.class_id` 单值），一个班可有多门课 | 建表语句 |

**课程与班级的实际状态（2026-12-12 核对）**

- 课程有三套身份：`course_catalog`（主档，教务建）、`course`（开课记录，带 `class_id` / `teacher_id` / `academic_term`，教务建）、`teacher_custom_course`（教师自建课，无班级、无学期）。前两者承载教学数据，后者只服务“发布—点赞—收藏—选课”，没有作业和学情。
- 班级是实体：`class_info` + `class_member` + `class_join_request`，学生入班要申请、班主任或任课教师审批；作业可见性和私信权限都按 `class_member` 判定，作业发布还要求 `course.class_id` 非空。
- 没有“开课年份 + 学院 + 班级 + 课程名”的复合字段。学院、年级存在 `class_info` 但页面不用；前端现有的拼法是 `课程名 · 班级 · 学期`（`TeachingSetup.vue`、`ExamPapers.vue`）。
- D 的决定：统计只认 `course.id`；班级只做展示字段，不做聚合维度；`teacher_custom_course` 不进统计；展示名由前端用 `courseName + className + academicTerm` 拼，不落库、不让教师手填整串。

### 1.4 表与唯一键（已建，不新建）

| 表 | 唯一键 | 说明 |
| --- | --- | --- |
| `study_stat_daily` | `uk_user_course_date(user_id, course_id, stat_date)` | 一人一课程一天一行，天然幂等 |
| `knowledge_mastery` | `uk_user_kp(user_id, kp_id)` | 已有 `accuracy_rate`、`review_completion`、`exercise_total`、`weak_flag`、`last_calc_at` 字段 |
| `growth_report` | `uk_user_period(user_id, report_type, period_start)` | 同一学生同一周期只有一份，重复生成应更新同一行 |

知识点表还带 `mastery_threshold`（默认 60，可按知识点配置），这是“薄弱点”的现成阈值来源，不用另定 60 分。

### 1.5 现有大屏口径（外部消费者，不是 D 的交付）

| 指标 | 现有算法 | 位置 |
| --- | --- | --- |
| 今日/区间学习时长 | `sum(effective_minutes)` | `DashboardMapper.selectStudySummary` |
| 活跃学生 | `count(distinct user_id)` | 同上 |
| 大屏正确率 | `sum(correct_count) / sum(exercise_count)` | `DashboardServiceImpl.buildSummary` |
| 掌握度分档 | `<60 薄弱`、`<75 一般`、`<90 良好`、`≥90 优秀` | `DashboardMapper.selectMasteryDistribution` |
| 薄弱知识点 | `avg(mastery_score)` 升序取前 10 | `selectWeakPoints` |
| 预警三条 | 连续 3 天无学习记录 / 平均掌握度 <65 / 近 7 天正确率 <70% | `selectWarnings` |
| 今日答疑数 | `count(chat_session)` | `countQaSessions` |

这几条 SQL 属于 `dashboard` 模块，D 不维护、不对齐、不修改；D 只保证三张表的结构稳定。大屏正确率的分母是“练习题数”，和 1.2 的“已判题数”不是同一个东西，两边不要互相校验。

### 1.6 埋点与画像的边界

- `track_event` 只有 `event_type`（click / like / favorite / share / stay）和 `target_type`（course / homework / question），**没有 course_id、kp_id**。
- 实时特征写 Redis 分钟桶，窗口 1h / 24h，TTL 25 小时；画像按近 7 天滚动，活跃档位按事件总数 200 / 50 分档。
- 结论：这两套只能做活跃度、偏好标签，**不能作为学习时长和日报的事实源**（过期即丢、无课程维度）。

## 2. 现存不一致（要收口）

1. 大屏“今日答疑次数”读 `chat_session`，同屏趋势里的 `qa_count` 读 `study_stat_daily`，两个源会不一致。这是大屏自己的问题，D 不修，也不因此改自己的 `qa_count` 口径。
2. 大屏 mapper 用数据库 `curdate()/now()`，作业统计用 `Asia/Shanghai`；本机跑没问题，换 UTC 容器就会错天。D 侧统一用 `Asia/Shanghai`，不受大屏影响。
3. `growth_report.radar_data` 注释写“五维”，接口文档示例是 6 个键。
4. `study_stat_daily` 的唯一键允许 `course_id=0` 汇总行和课程行同时存在，若两边都写，跨课程查询会重复计数。

## 3. 待约定 ⚠️（按影响面排序）

| # | 事项 | 代码现状 | 建议默认值 | 确认方 |
| --- | --- | --- | --- | --- |
| 1 | `effective_minutes` 来源 | 无生产来源 | 一期 = 当日 `answer_record.used_seconds` 之和（覆盖作业/练习/模考/抽背），按分钟四舍五入；`homework_submission.used_seconds` 只用于核对，不重复加，避免同一作答算两遍；`stay` 埋点二期再补课程字段 | D 定，A/C 知会 |
| 2 | 统计表写入方与时点 | 只有演示脚本和模拟器 | D 每日 02:10 日结前一日（Asia/Shanghai），`insert ... on duplicate key update`；另提供按日期重算入口 | D |
| 3 | 是否写 `course_id=0` 汇总行 | 唯一键允许 | **不写**，跨课程查询时 `SUM` 课程行；0 只留给没有课程归属的行为 | A / C |
| 4 | `qa_count` | 大屏今日用会话数，趋势用 `qa_count` | 统一 = 当日 `chat_message.sender_role=1` 的消息数；要省事就用会话数，但必须全站同源 | B |
| 5 | `homework_count` / `exercise_count` / `correct_count` | 无 | `homework_count` = 当日提交（`submit_status 2/3`）的作业数；`exercise_count` = 当日已判题作答条数（作业 + 练习，同一提交同题取最新）；`correct_count` = 其中 `is_correct=1` 的条数；已批改数另开 `graded_count`，不混用 | D 自定（C 已允许只读） |
| 6 | `review_finished` | `review_reminder.status=1` 可算 | 一期按 `finished_at` 落在当日计数；A 建任务明细后改走 A 的接口 | A |
| 7 | `focus_score` | 无算法 | 一期置 `null`，前端显示“—”，不编造分数 | D |
| 8 | `current_streak_days` | 无 | `effective_minutes > 0` 的连续自然日，跨课程去重；昨日无记录则今日从 1 起 | D |
| 9 | `mastery_score` 公式 | 无 | 正确率×0.6 + 复习完成度×0.2 + 练习量系数×0.2（20 题封顶），取整 0～100；正确率取 1.2 口径（`is_correct=1` ÷ 已判题数），直接读事务表算，不依赖 C 的汇总 | D |
| 10 | `weak_flag` 阈值 | 知识点表有 `mastery_threshold` | `mastery_score < knowledge_point.mastery_threshold`（默认 60），不是全站固定 60 | A |
| 11 | 掌握度重算频率 | 无 | 日结全量重算；交卷后按知识点增量刷新可延后 | D |
| 12 | 报告生成任务状态 | `growth_report` 没有 status 字段；通用 `/api/v1/tasks` 也未实现 | 新增 `growth_report_task`，状态码对齐 4.9（0 待处理 / 1 处理中 / 2 成功 / 3 失败）+ 错误信息 + 报告 ID；D 先提供本模块任务查询，通用任务接口落地后再合并 | D |
| 13 | 周报周期 | 未写死 | 周一～周日，`period_start` = 周一；周一 00:20 自动生成上周，支持手动补生成 | D |
| 14 | 雷达维度 | 注释五维、示例六维 | 定 5 维：专注力 / 坚持度 / 掌握度 / 作业完成 / 复习巩固；“错题减少”放诊断文字，不进雷达 | D |
| 15 | 教师可见范围 | 无代码 | 任课（`course.teacher_id` = 我）∪ 班主任（`class_info.owner_teacher_id` = 我），服务端校验，禁止按 `class_id` 直查 | D |
| 16 | 班级聚合方式 | 无 | 平均时长 = 先按学生 `SUM` 再平均；掌握度 = 按 `exercise_total` 加权平均，避免小样本拉偏 | D |
| 17 | 与大屏的边界 | 模拟器会写 D 的表 | 硬约束见第 4 节：dashboard 对三张表只读；模拟器不得写生产表；D 不引用 dashboard 任何类、主题或缓存键 | 大屏负责人 |
| 18 | 课程唯一性 | `course` 没有 `(catalog_id, class_id, academic_term)` 唯一键 | 由教务补唯一键或发布前校验；D 不替平台合并重复开课 | A / 教务 |
| 19 | `academic_term` 格式 | 自由文本，页面示例“2026 年秋季” | 定成 `2026-2027-1` 或 `2026 秋`，进展示名前统一 | A / 教务 |

## 4. 与数据大屏的隔离（硬约束）

D 的模块不和大屏共享代码、不共享运行时、不共享写入权。大屏怎么改是它负责人的事，D 只保证三张表结构稳定。

| 层面 | 规则 | 怎么验证 |
| --- | --- | --- |
| 数据写入 | `study_stat_daily`、`knowledge_mastery`、`growth_report`（含新增任务表）只由 D 写；dashboard 一律只读 | 全仓检索这三张表的 `insert` / `update`，只应命中 D 的包和 D 的 seed 脚本 |
| 作业事实只读 | 对 `homework_submission`、`answer_record` 只 `SELECT`，不 `insert` / `update`（C 已确认“可以读，不写”） | 检索 `module/studystat` 下这两张表的写语句为空 |
| 代码依赖 | D 的包内不出现 `com.edu.aitutor.module.dashboard` 的 import，不共享 Service / Mapper | `grep -rn "module.dashboard" backend/src/main/java/com/edu/aitutor/module/studystat` 为空 |
| 运行时 | 不订阅 `DashboardKafkaConfig.TOPIC`，不读写 `RedisKeys.DASHBOARD_*`，不依赖大屏 WebSocket | 同上目录检索 |
| 模块位置 | 教师学情 URL 用 `/api/v1/teacher/*`（文档约定），实现类放 `module/studystat`，**不进 `module/teacher`**，避免和 `TeacherWorkbenchService` 的大屏 Kafka 逻辑混在一起 | 包结构检查 |
| 演示数据 | D 的 seed 脚本单独放 `docs/sql/demo/`，带 `seed_key` 标记，可单独清理；不使用 `v1.4` / `v1.5` 的演示行 | 清空演示行后 D 的页面仍能用自带 seed 跑通 |
| 验收环境 | `dashboard.demo-simulator=false` 是 D 的验收前置条件；打开时模拟器会往 `study_stat_daily` 累加假数据 | 启动日志确认模拟器未启动 |

如果大屏要继续读这三张表，前提是接受 D 的字段语义和唯一键，并且不写入；否则它应该改成查事务表，那是它的改造，不是 D 的。

> 落地状态（2026-12-13）：`docs/sql/demo/study-stat.sql` 已创建（seed_key=`studystat_d1`，只写事实表、不写三张统计表，统计表由重算接口生成）。已按第 4 节约束核验：studystat 包内无 `module.dashboard` 引用、不订阅大屏 Topic、不读写 `DASHBOARD_*` 缓存键。

## 5. 开工约定（鉴权、接口、骨架与 SQL）

### 5.1 鉴权规则（不新增权限码）

- 学生接口：`@PreAuthorize("@ss.hasRole('student')")`，用户 ID 只取 `SecurityUtils.currentUserId()`，不接受前端传 userId。
- 教师接口：`@PreAuthorize("@ss.hasRole('teacher')")` + 服务端归属校验（任课 `course.teacher_id` 或班主任 `class_info.owner_teacher_id`），不通过抛 NO_PERMISSION。
- 安全配置默认 `anyRequest().authenticated()`，所以不改 RBAC、不新增权限码、不使用 `@ss.hasPerm`。
- 必测：学生 A 带学生 B 的 id 访问 → 无权限；非任课教师访问班级 → 无权限。

### 5.2 接口清单（对齐 API 文档第 10 / 11 / 14 章）

| 方法 | 路径 | 角色 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/v1/study-stats/today` | student | 今日指标，query course_id 按课程过滤 |
| GET | `/api/v1/study-stats/courses` | student | 学生所属课程下拉（courseId/courseName/className/academicTerm） |
| GET | `/api/v1/study-stats/daily` | student | 区间每日列表，query start/end/course |
| GET | `/api/v1/study-stats/total` | student | 累计指标 |
| GET | `/api/v1/mastery` | student | 掌握度列表（雷达数据源） |
| GET | `/api/v1/growth-reports` | student | 报告列表 |
| GET | `/api/v1/growth-reports/{id}` | student | 报告详情 |
| POST | `/api/v1/growth-reports/generate` | student | 提交生成，返回 task_id |
| GET | `/api/v1/growth-reports/tasks/{task_id}` | student | 生成进度（状态码同 4.9） |
| GET | `/api/v1/teacher/dashboard` | teacher | 任课概览与本班预警 |
| GET | `/api/v1/teacher/classes/{id}/analysis` | teacher | 班级学情 |
| GET | `/api/v1/teacher/students/{id}/profile` | teacher | 学生个人学情 |
| POST | `/api/v1/admin/study-stats/recompute` | admin | 手动重算指定日期的日结（验收/补数用，缺省昨天） |
| POST | `/api/v1/admin/mastery/recompute` | admin | 全量重算掌握度 |

现有 `TeacherController` 已占用 `/api/v1/teacher` base，但其子路径只有 `/homework/quick`，上表路径不冲突；D 的控制器仍放在 `module/studystat` 包。

> 落地状态（2026-12-13）：上表 14 个接口已全部实现（含新增 `/study-stats/courses` 课程下拉），19 个 studystat 单测全绿；两个 admin 接口是基线外补充，用于不依赖凌晨定时任务即可跑验收样例。真实库端到端验收已通过，见《学情模块验收记录(成员D).md》。

### 5.3 后端包结构（全部落在 module/studystat）

- `controller`：StudyStatController、MasteryController、GrowthReportController、TeacherAnalyticsController、AdminStudyStatController
- `service`：DailyStatService、MasteryService、GrowthReportService、ReportBuilder、TeacherAnalyticsService
- `mapper`：StudyStatDailyMapper、KnowledgeMasteryMapper、GrowthReportMapper、GrowthReportTaskMapper、HomeworkFactReadMapper（只读 `answer_record` / `homework_submission`，批量聚合用）、TeacherRelationMapper（教师-班级归属 / 花名册只读）
- `entity` / `dto` / `vo`：按表和接口分组；`mapper/model` 放聚合行
- `job`：DailyStatJob（02:10 日结 + 掌握度重算；周一 00:20 自动生成上周周报，cron 可配置）
- `config`：ReportAsyncConfig，独立 `reportExecutor`（`@EnableAsync` 已开启，不使用 logExecutor）
- `StudystatRules`：业务时区 / 区间 / 周报周期统一规则
- 现有 `HomeworkStudyStatisticsService` 保留原位，不移动。

> 落地状态（2026-12-12）：上述全部已实现，`mvnw -o test` 通过（studystat 模块 17 个新单测 + 存量 2 个）。

### 5.4 新增 SQL：docs/sql/v2.5_growth_report_task.sql

```sql
CREATE TABLE IF NOT EXISTS `growth_report_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_no` VARCHAR(32) NOT NULL COMMENT '任务编号，返回给前端的 task_id',
  `user_id` BIGINT UNSIGNED NOT NULL,
  `report_type` TINYINT UNSIGNED NOT NULL,
  `period_start` DATE NOT NULL,
  `period_end` DATE NOT NULL,
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 待处理，1 处理中，2 成功，3 失败',
  `report_id` BIGINT UNSIGNED NULL COMMENT '成功后关联 growth_report.id',
  `error_msg` VARCHAR(500) NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_user_status` (`user_id`, `status`),
  KEY `idx_report_id` (`report_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='成长报告生成任务表';
```

> 落地状态（2026-12-12）：`docs/sql/v2.5_growth_report_task.sql` 已创建，内容与上方一致；只建这一张新表，不 DROP、不 CREATE DATABASE，其余三张表沿用 `ai_tutor.sql`。

### 5.5 前端改动

- `config/menus.js`：学生「成长报告」三个入口、教师「班级学情」三个入口（除入班审批外）已补 path。
- `router/index.js`：新增 `/student/report`、`/teacher/analytics` 两条路由（student / teacher 角色守卫）。
- `api/v1`：新增 studyStat.js、mastery.js、growthReport.js、teacherAnalytics.js。
- `views`：新增 `student/report`（今日指标 / 近 7 天趋势 / 掌握度雷达 / 周报生成与详情）、`teacher/analytics`（工作台 / 班级分析 / 学生画像），复用现有 EChart 组件画雷达图。

> 落地状态（2026-12-13）：以上前端文件已全部创建，`npm run build` 通过；学生页已补齐「按课程切换」下拉（数据源 `/study-stats/courses`，切换后 today/total/daily/mastery 均带 course_id）和「薄弱知识点」列表（按 mastery 的 weakFlag 筛选，随课程过滤）。

### 5.6 无阻塞结论

- 第一步（日结 + 今日/趋势/累计）只依赖 D 自己的默认值，**现在就能开工**，不需要等任何人回话。
- C 已确认可读不写。**实际落地（2026-12-13 复核代码）**：D 没有注入 C 的 `HomeworkStudyService`，学生单人读取与教师批量聚合都走 `module/studystat` 下自建的只读 `HomeworkFactReadMapper` 直接 `SELECT` 事务表，两边**零代码依赖**，只有表级只读。
- B 的答疑口径、A 的任务明细、教务的课程唯一键都不阻塞第一步；按第 3 节默认值先实现，回话后再调整。

## 6. 需要对方回一句话的最小清单

- **C**：已确认（2026-12-12）——**可以读，不写就行**。实际落地（2026-12-13 复核）：D 统一在 `module/studystat` 下用自建只读 `HomeworkFactReadMapper` 直接 `SELECT answer_record` / `homework_submission` / `homework`，学生单人和教师班级聚合走同一套只读语句，**不注入 C 的 `HomeworkStudyService`、也不复用 `HomeworkStudyStatisticsService`**，双方零代码依赖。D 对这几张表**只读**，不 `insert` / `update`（包括不回写 `used_seconds`、`submit_status`）。
- **C（顺手项，非阻塞）**：`HomeworkStudyStatisticsService` 是 C 的单作业汇总类，代码归属 C，但当前物理落在 `module/studystat/service` 包下，D 未引用。建议 C 迁回 `module/homework/service`，避免包边界混淆。
- **A**：① “今日任务完成”以 `study_plan.finished_count` 为准，还是要建任务明细表？② 课程维度确认只用 `course.id`，没有入口传 `course_catalog.id`。
- **B**：答疑次数用 `chat_message` 学生消息数，还是沿用 `chat_session` 会话数？
- **大屏负责人**：模拟器不要写 `study_stat_daily`（改独立演示表或默认关闭）；如果继续读这三张表，按只读消费者对待，字段语义以本基线为准。

## 7. 口径确认后的落地顺序

1. 日结任务写 `study_stat_daily` → 今日 / 每日趋势 / 累计三个接口（`/api/v1/study-stats/*`）。
2. 掌握度计算写 `knowledge_mastery` → `/api/v1/mastery`，前端雷达图。
3. 报告任务表 + 生成逻辑 → `/api/v1/growth-reports`（列表、详情、生成、任务状态）。
4. 教师工作台、班级分析、学生个人学情（`/api/v1/teacher/*`）。
5. 二期：月报、异常预警；大屏不在 D 的范围内。

## 8. 验收样例（沿用 C 的 2026-12-11 数据）

- 学生 S2024001 提交作业 23（15:45:44 按时交卷）→ 当日 `homework_count +1`，`effective_minutes` 加上该次 `used_seconds`。
- 该次作答已判题 1 条且错误 → 当日 `exercise_count +1`、`correct_count +0`，正确率 0%。
- 同一区间重复跑日结，`study_stat_daily` 不能多出行（唯一键 + upsert 验证）。
- 非任课教师访问该班学情返回无权限；其他学生访问该学生周报返回无权限。
