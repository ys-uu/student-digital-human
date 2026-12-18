# 学情统计与成长报告验收记录（成员D）

> 对应《五人模块分工与验收计划(全员).md》第 10.1 节「每人交付项」第 4 条。
> 验收环境：本机 Docker（aitutor-mysql:3307，MySQL 8）；后端 `feature/learning-analytics` 分支，
> Spring Boot 4.1.1 / Java 17 / `application-dev`；验收日期 2026-12-13。

## 1. 版本与角色

| 项 | 值 |
| --- | --- |
| 分支 / 基线 | `feature/learning-analytics`（基于 dev，含学情模块提交 956342f 及后续课程切换/薄弱点改动） |
| 后端 | Spring Boot 4.1.1，Java 17，MySQL 8（jdbc:mysql://127.0.0.1:3307/ai_tutor） |
| 前端 | Vue3 + Element Plus，`npm run build` 通过 |
| 验收学生 | `S2024001`（sys_user id=16，角色 student） |
| 任课教师 | `T20001`（seed 新建，sys_user id=41，角色 teacher，任课 course.id=6 / 班 SE2401） |
| 验收管理员 | 临时账号 `D_ACCEPT_ADMIN`（验后已删除，密码为演示密码 12345678） |
| 演示数据 | `docs/sql/demo/study-stat.sql`（seed_key=`studystat_d1`） |

## 2. 样例数据

`study-stat.sql` 只写事实表，统计表由重算接口生成：

- 课程：CS101「数据结构」× SE2401 × T20001，`academic_term=2026-2027-1`（course.id=6）。
- 学生 S2024001 加入 SE2401（class_member member_type=1）。
- 作业「D 学情验收作业」发布在 2026-12-11，S2024001 于 15:45:44 按时交卷（submit_status=2，used_seconds=300）。
- 该次作答 1 题、答错（is_correct=0，source_type=1，used_seconds=300）。
- 复习任务 1 条，finished_at=2026-12-11 16:00:00。
- 答疑学生消息 1 条（chat_message sender_role=1，create_time=2026-12-11 10:00:00）。

## 3. 预期 vs 实际（联调结果）

### 3.1 日结重算（POST /api/v1/admin/study-stats/recompute?date=2026-12-11）

| 字段 | 预期 | 实际 |
| --- | --- | --- |
| 写入行数 | 1（S2024001 × course.id=6） | 1 |
| effective_minutes | 5（300 秒四舍五入） | 5 |
| homework_count | 1 | 1 |
| exercise_count | 1（已判题 1 条） | 1 |
| correct_count | 0 | 0 |
| qa_count | 1 | 1 |
| review_finished | 1 | 1 |
| focus_score | null | null |
| avg_answer_seconds | 300 | 300 |

- **幂等**：同一日期连续重算两次，`study_stat_daily` 仍只有 1 行（唯一键 `uk_user_course_date` + upsert 生效）。✅

### 3.2 掌握度重算（POST /api/v1/admin/mastery/recompute）

| 字段 | 预期 | 实际 |
| --- | --- | --- |
| 写入行数 | 1（S2024001 × D-KP-01） | 1 |
| mastery_score | 21（正确率 0×0.6 + 复习 100×0.2 + 练习量 1/20×100×0.2） | 21 |
| accuracy_rate | 0.00 | 0.00 |
| review_completion | 100 | 100 |
| exercise_total | 1 | 1 |
| weak_flag | 1（21 < 阈值 60） | 1 |

### 3.3 学生端只读接口（以 S2024001 登录）

| 接口 | 预期 | 实际 |
| --- | --- | --- |
| GET /study-stats/courses | 1 门：courseId=6 / 数据结构 / 软件工程2401 / 2026-2027-1 | 一致 |
| GET /study-stats/total?course_id=6 | totalMinutes=5, totalQa=1, totalHomework=1, totalExercise=1, totalCorrect=0, correctRate=0.0 | 一致 |
| GET /study-stats/daily?start=2026-12-11&end=2026-12-11 | 单行 5/1/1/1/0，correctRate=0.0 | 一致 |
| GET /study-stats/today?course_id=6 | 当日（2026-12-13）无数据，correctRate=null | 一致 |
| GET /mastery?course_id=6 | masteryScore=21, weakFlag=1 | 一致 |

- **正确率口径区分**：`today` 返回 `null`（没做题），`daily`/`total` 返回 `0.0`（全做错）——「没做题」与「全错」可区分。✅

## 4. 三类用例

| 用例 | 操作 | 预期 | 实际 |
| --- | --- | --- | --- |
| 正常 | 教师 T20001 查任课班 SE2401（class_id=4）班级学情 | 200 | 200 |
| 正常 | 学生 S2024001 查课程/累计/趋势/掌握度 | 200 | 200 |
| 未登录 | 无 token 访问 /admin/study-stats/recompute 与 /teacher/dashboard | 401（code 1002） | 401（code 1002） |
| 越权 | T20001 查非任课班 DEMO-SE-2024（class_id=1）班级学情 | 服务端拒绝 | code 1004「仅任课教师或班主任可查看该班级学情」 |
| 参数异常 | 重算日期超出允许回溯范围 / 掌握度分母为 0 | 参数异常 / 返回 null | 由 `DailyStatServiceTest`、`MasteryServiceTest` 单测覆盖 |

## 5. 构建与测试

- 后端：`mvnw.cmd -o -B test`（studystat 模块 19 个测试全绿）；`mvnw.cmd -o -B -q -DskipTests compile` 通过；`spring-boot:run` 冒烟启动 14.6 秒成功。
- 前端：`npm run build` 通过。
- 启动审计仍报告 30 个「未声明 @OperationLog」写接口与 10 个 `requireBizLog=false` 存量接口——两者分别属于全局欠账与另一条分支（PR #66）的处理范围，不在本模块，均已另行跟进。

## 6. 尚未覆盖 / 后续

- 月报、异常预警、大屏真实数据对接：二期，不在本期范围。
- B 的答疑口径（消息数 vs 会话数）、A 的任务完成口径、教务的课程唯一键/学期格式：基线第 6 节待回话，回话后小改对应 Mapper。
- 演示数据清理：`study-stat.sql` 的所有 D 演示行均可按 `seed_key=studystat_d1`（demo_seed_log）与 `D-` 前缀的 source 标记识别；未提供专用清理脚本，需清理时按标记删除即可。
