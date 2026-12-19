# 作业与题库验收记录

## 全科题库到整卷批改

2026-12-11 15:45（北京时间），在 `ad7d9b8` 加本次变更的本地开发环境中，通过真实后端接口验收大学英语课程（ID `8`）和软件工程演示班（ID `20`）。教师为 `T20002`，学生为 `S2024001`，验收作业 ID 为 `23`，提交 ID 为 `91`。

| 环节 | 实际结果 |
| --- | --- |
| 全科选题 | 从「数据结构」分类将题目 `194` 复制到大学英语题库，新题 ID 为 `197`，题干与选项保持一致。重复选题返回新增 0、跳过 1。 |
| 发布与交卷 | 发布选择题 `197`（1.5 分）和简答题 `182`（3.5 分）。学生交卷前可见题干和选项，参考答案为空。两题答案通过一次请求提交。单选答错得 0 分，简答待批，此时总分为空。 |
| 教师批改 | 简答给 3 分后，学生可查看成绩和评语。教师统计显示 1 份提交，班级均分 3 分，学生总分 3 / 5。 |
| 错题本 | 错题 `8` 自动收录为「待掌握」。切换为「复习中」后，可通过状态筛选找到该条记录。 |
| 操作审计 | 管理员操作日志的数据表共查到 7 条成功记录，均与运行日志按 `X-Trace-Id` 对应。交卷答案和批改评语未写入这两类日志。本次从后端和数据库核对，未登录管理员网页。 |

| 操作 | 操作账号 | TraceId |
| --- | --- | --- |
| 从全科题库选题 | T20002 | `7dd0b0dbb64f487b` |
| 重复选题 | T20002 | `05a85dd05dcb4286` |
| 发布作业 | T20002 | `3d634f8864684141` |
| 开始作答 | S2024001 | `a11cf63b6c9044e5` |
| 提交作业 | S2024001 | `75c9c6465d964b8f` |
| 批改作业 | T20002 | `87e16c916fa9462f` |
| 更新错题复习状态 | S2024001 | `65f3f28a89fb473c` |

## 作业数据与学情统计联调

`HomeworkStudyStatisticsService.summarize` 调用 `HomeworkStudyService.read`，通过 Spring 只读事务和 MyBatis 读取作业 `23` 的真实 MySQL 数据。统计范围为北京时间 `[2026-12-11 00:00, 2026-12-12 00:00)`。

| 指标 | 实际值 | 统计口径 |
| --- | --- | --- |
| 提交量 | 1 份 | 提交 `91` 于 15:45:44 按时交卷。按时提交和迟交均计入，暂存不计入。 |
| 作答正确率 | 0.0%（0 / 1） | 每次提交中同一题只统计最新有效判分，错、对、半对计入分母，完全正确计入分子。暂存、待人工逐题判定及历史同类练习排除。没有有效判分时正确率为空。 |
| 最终成绩 | 3 / 5 分 | 客观题 0 分、主观题 3 分。汇总服务返回已批改的总分，满分由作业详情提供。 |

切换到其他课程或下一统计日时，结果为 0 份，正确率和成绩为空。后端只读汇总已验证，学情页面和每日统计入库尚未接入。

## 复验

- 在已有开发库依次核对 [操作日志](sql/v2.0_log_management.sql)、[操作日志链路字段](sql/v2.1_operation_log_trace.sql)、[登录日志链路字段](sql/v2.2_auth_login_log_trace.sql) 和 [全科题库迁移](sql/v2.4_shared_question_bank.sql)。全科题库迁移依赖教师自建课表。空演示库由 [Compose](../docker-compose.demo.yml) 加载试卷、日志表和 [全科题库样题](sql/demo/shared-bank-questions.sql)。
- 设置 `HOMEWORK_TEST_JDBC_URL`、`HOMEWORK_TEST_DB_USER`、`HOMEWORK_TEST_DB_PASSWORD` 后执行 `mvn -f backend/pom.xml "-Dtest=HomeworkRulesTest,HomeworkStudyServiceMySqlTest,HomeworkStudyStatisticsServiceTest" test`。本次 6 项通过。
- 在隔离演示库用 `HOMEWORK_SMOKE_URL` 和 `HOMEWORK_SMOKE_PASSWORD` 配置 [一期验收脚本](../scripts/member-c-phase1-smoke.mjs)。执行 `node scripts/member-c-phase1-smoke.mjs`，脚本会创建测试作业和作答记录。
- 在 `frontend` 执行 `npm run build`。本次前端构建通过。
