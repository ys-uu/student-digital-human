# 组员 C 任务清单与验收表

> 对应文档：《四人模块分工与验收计划》第 5 章  
> 模块：作业题库、错题本与课堂备考（FR-04、FR-06、FR-07）  
> 接口文档范围：第 7 章、第 8 章、第 12 章、14.4、14.7  
> 分支：`feature/homework-exam`  
> 代码核对基线：`dev` @ `642abc1`（`refactor/redis-repository` 已合入，无需再等）  
> 表格状态图例：⬜ 未开始 / 🟨 进行中 / ✅ 已完成 / ⛔ 阻塞 / 🔁 返工

---

## 0. 30 秒结论：我要做的事

1. **从零新建作业域后端**：现在仓库里 `module` 下没有 homework / question / wrongbook 任何包，只有教师端一个“一键布置随堂练习”的演示接口，15 个一期接口全部要写。
2. **从零新建前端页面**：没有作业、错题本、题库的任何页面、路由和 API 文件，只有 `menus.js` 里的占位文案。
3. **表已经建好，不用建表**：`question`、`homework`、`homework_question`、`homework_submission`、`answer_record`、`wrong_question`、`exam_paper`、`courseware` 在 `docs/sql/ai_tutor.sql` 中已存在；但 `wrong_question`、`exam_paper`、`courseware` 一条演示数据都没有。
4. **真正的工作量在业务规则**：判分、幂等、截止与迟交、错题自动收录、成绩汇总、教师归属校验——这些文档没写细则，需要我先定义并回写文档。
5. **必须先谈妥 3 件事**：班级/学生归属谁提供、作业智能分析的薄弱提示数据从哪来、AI 出题与课堂解析谁提供。谈不妥就先做不依赖它们的部分（题库、错题本、判分引擎）。

---

## 1. 现状核对表（已逐项查证）

| # | 检查项 | 核查结论 | 证据 |
| --- | --- | --- | --- |
| 1 | 后端作业域代码 | 不存在。`module` 下仅 `auth/dashboard/file/privatechat/qr/rbac/teacher/user` | `backend/src/main/java/com/edu/aitutor/module` |
| 2 | 现有作业相关代码 | 仅 `POST /api/v1/teacher/homework/quick`（演示用），写 `homework` 后发大屏 MQ 事件 | `TeacherController`、`TeacherWorkbenchService` |
| 3 | 前端作业页面 | 不存在。`views` 下无 homework / wrongbook / question | `frontend/src/views` |
| 4 | 前端作业 API | 不存在。`api/v1` 下仅 auth、dashboard、private、qr、rbac、teacher、user | `frontend/src/api/v1` |
| 5 | 前端路由/菜单 | 无作业相关路由；`menus.js` 学生「作业与习题」、教师「作业管理」均为无 `path` 的占位卡 | `router/index.js`、`config/menus.js` |
| 6 | 数据表 | 8 张表全部已存在，含外键与唯一键（`uk_hw_user`、`uk_user_question`、`uk_hw_question`） | `docs/sql/ai_tutor.sql` L327–593 |
| 7 | 演示数据 | `question/homework/homework_question/homework_submission/answer_record` 有大屏演示数据；`wrong_question/exam_paper/courseware` 无 | `docs/sql/v1.4_dashboard_demo.sql` |
| 8 | 权限码 | 已有 `homework:list/view/create/update/delete/submit/grade`、`question:list/view/create`、`exam:list/view`；缺错题本、题目改删、课件/试卷解析类权限 | `docs/sql/rbac.sql` L88–154 |
| 9 | 统一响应/分页 | `Result`、`PageResult(total,list)`、`ErrorCode` 可复用，不要另造 | `common/` |
| 10 | 当前登录用户 | `SecurityUtils.currentUserId()`；鉴权用 `@PreAuthorize("@ss.hasPerm('xxx')")` | `framework/security` |
| 11 | 测试基线 | 仅 3 个测试类（反爬 2、JWT 1），无作业域测试；`JwtUtilTest` 存在环境变量污染问题（归 D 修） | `backend/src/test` |
| 12 | ID 字符串化 | 文档第 7 章约定“JSON 中 ID 按字符串”，但当前**没有**全局 Long→String 配置，现有接口返回数字 | `application.yaml` 无 Jackson 配置 |
| 13 | 公式渲染能力 | 前端依赖只有 element-plus / echarts / axios / pinia，**没有** katex 或 markdown 渲染器 | `frontend/package.json` |
| 14 | 工作区卫生 | 当前有未提交的 `docker-compose.yml` 修改和未跟踪的 `.run/`，不是我改的，**不要提交** | `git status` |

---

## 2. 职责边界表（做什么 / 不做什么）

| 事项 | 我做 | 不做的原因 / 归属 |
| --- | --- | --- |
| 课程、章节、知识点查询 | 调组员 A 的 Service | 表和 Mapper 归 A，禁止直接查 |
| 文件上传下载（课件、试卷原文件） | 调 A 的 `file` 模块预签名接口 | 不重写 MinIO 逻辑 |
| 大模型调用、AI 出题、OCR、ASR | 调组员 B 的 `ai-service` 契约 | 计划第 7 章明确“C 不得另写一套大模型客户端” |
| 作业完成数、正确率、错题分布 | 通过 Service 方法/事件**提供**给 D | D 不得反改我的表；我只读自己的表 |
| 登录身份、角色权限判断 | 用 `@PreAuthorize` + `SecurityUtils` | 不自行解析角色、不绕 RBAC |
| 通知/提醒 | 发布作业时调 A 的通知能力 | 通知表归 A |
| 掌握度雷达图、成长报告 | 不做 | 归 D |

---

## 3. 交付物清单

| 类别 | 路径 | 说明 |
| --- | --- | --- |
| 后端包 | `backend/src/main/java/com/edu/aitutor/module/homework/**` | 一期：题目、作业、作答、判分、错题、统计 |
| 后端包（二期） | `.../module/exam/**` | 试卷、课件；避免与 homework 混成巨型包 |
| 增量 SQL | `docs/sql/v1.8_homework_increment.sql` | 索引/字段/权限补齐，可重复执行 |
| 演示数据 | `docs/sql/v1.8_homework_demo.sql` | 题目、作业、提交、答题、错题，可重复执行 |
| 前端 API | `frontend/src/api/v1/{homework,question,wrongbook}.js` | 二期加 `exam.js` |
| 前端页面 | `frontend/src/views/homework/`、`views/wrongbook/`、`views/teacher/homework/`、`views/teacher/question/` | 见任务表 |
| 路由/菜单 | `router/index.js`、`config/menus.js` | **小步提交**，只加自己条目 |
| 测试 | `backend/src/test/java/com/edu/aitutor/homework/**` | 判分、幂等、越权、状态机 |
| 文档 | 接口文档第 7/8/12/14.4/14.7 状态列；`docs/demo/C模块演示脚本.md` | 有源码才可标 ✅ |
| 演示 | 3～5 分钟演示脚本 + 可复现数据 | 期末统一验收第 7 条 |

---

## 4. 一期任务表（核心表单）

> 预估工时为建议值，按 1 人全职计。P0 = 一期闭环必须，P1 = 一期加分，P2 = 二期。

### 4.1 准备与数据（0.5～1 天）

| 编号 | 任务 | 层 | 具体内容 | 依赖 | 完成判据 | 预估 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-01 | 建分支与基线验证 | Git | 从 `dev`@`642abc1` 拉 `feature/homework-exam`；跑通 `mvn compile`、`mvn test`、`npm run build` | 无 | 三条命令结果记录在案，失败项确认是既有问题 | 0.2d | ⬜ |
| C-02 | 增量 SQL：权限与索引 | SQL | 补 `wrongbook:list/resolve`、`question:update/delete`、`courseware:*`、`exam:parse` 等权限码；补 `answer_record(user_id,answer_time)`、`wrong_question(user_id,mastery_status)` 等查询索引 | 与 D 确认权限码命名 | 脚本在已有库与空库各执行一次均不报错 | 0.3d | ⬜ |
| C-03 | 演示数据脚本 | SQL | 2 门课 × 每课 10 题（覆盖单选/多选/判断/填空/简答/计算）、3 份作业、12 名学生提交、若干错题 | C-02；A 的课程/知识点数据 | 重复执行不产生脏数据；一条命令可复现演示现场 | 0.5d | ⬜ |
| C-04 | 契约对齐会 | 协作 | 与 A 定课程/知识点/班级查询接口；与 B 定 AI 出题与解析契约；与 D 定学情取数方式 | 无 | 第 8 节“待确认事项”全部有结论并写进接口文档 | 0.3d | ⬜ |

### 4.2 后端：题库与作业（4～5 天）

| 编号 | 任务 | 层 | 具体内容 | 依赖 | 完成判据 | 预估 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-10 | 题目详情 7.1 | BE | `GET /questions/{id}`；作答前**不返回** `answer`/`analysis`；教师/已提交才返回 | A 的 kp 查询 | 学生视角响应无答案字段 | 0.3d | ⬜ |
| C-11 | 同类题推荐 7.2 | BE | `GET /questions/{id}/similar?limit=`；按 `kp_id + difficulty ±1 + source_type` 排序，排除自身 | 无 | 返回 5 条以内且知识点一致 | 0.3d | ⬜ |
| C-12 | 题目列表/维护（文档缺口，需补） | BE | `GET /questions`（分页/课程/知识点/题型/难度/关键词）、`PUT/DELETE /questions/{id}`；**先更新接口文档再写码** | 与全组确认新增接口 | 教师题库页可完成增删改查 | 0.5d | ⬜ |
| C-13 | 题库批量导入 14.7 | BE | `POST /teacher/questions/batch-import`；逐条校验必填/题型/难度；返回成功数、失败行号与原因，**部分成功不整体回滚** | A 的课程/知识点 | 100 条导入有明确成功/失败统计 | 0.4d | ⬜ |
| C-14 | 教师发布作业 7.11 | BE | `POST /homeworks`；创建即发布（`status=1`）；校验 `deadline>now`、题目属于同课程、分值合计；写 `homework` + `homework_question` | C-12、A 的课程 | 发布后学生端立即可见 | 0.5d | ⬜ |
| C-15 | 学生作业列表 7.4 | BE | `GET /homeworks`；按 `course_id/status/homework_type` 筛选；左连本人 `homework_submission` 输出 `submission_status`、`total_score`；分页 | 无 | 进行中/已截止筛选正确，未提交显示“未开始” | 0.5d | ⬜ |
| C-16 | 作业详情 7.5 | BE | `GET /homeworks/{id}`；返回题目清单（不含答案）+ `analysis`：难度分布、涉及知识点、`weak_hint` | D 的掌握度接口（缺失则降级） | 学生可见难度分布；`weak_hint` 无数据时不报错 | 0.6d | ⬜ |
| C-17 | 开始作答 7.6（幂等） | BE | `POST /homeworks/{id}/start`；`uk_hw_user` 冲突时返回已有 `submission_id`，不重复插入；校验截止与 `allow_late` | C-15 | 连点 3 次只产生 1 条提交记录 | 0.3d | ⬜ |
| C-18 | 逐题提交 7.7 | BE | `POST /submissions/{id}/answers`；`is_final=0` 只暂存，`=1` 判分并写 `answer_record`；客观题即时判分，主观题 `is_correct=3` 待批；答错 `upsert wrong_question`（`uk_user_question` 累加 `wrong_count`） | C-17、判分引擎 C-21 | 暂存不判分；答错自动进错题本且计数累加 | 0.8d | ⬜ |
| C-19 | 整份提交 7.8 | BE | `POST /submissions/{id}/submit`；汇总客观分、`submit_at/used_seconds`、`submit_status`（2 按时 / 3 迟交）、`grade_status=1`（全部客观）或 0；**幂等**，重复提交返回同一结果 | C-18 | 重复提交不重复计分 | 0.4d | ⬜ |
| C-20 | 提交记录查询 7.9 | BE | `GET /homeworks/{id}/submission`；返回本人提交、得分、批阅状态；无记录返回空而非 404 | C-19 | 未作答时不报错 | 0.2d | ⬜ |
| C-21 | 判分引擎 | BE | 独立 `GradingService`：单选全等、多选（**定义**漏选给不给分）、判断、填空（去空格/大小写/多答案分隔）、数值容差；主观题不自动判 | 规则需写进接口文档 | 单测覆盖每种题型 ≥3 例 | 0.8d | ⬜ |
| C-22 | 教师批改 7.10 | BE | `PATCH /submissions/{id}/grade`；主观分 + 总分（不填自动累加）+ 评语；`grade_status=2`；`homework:grade` 鉴权 + **只能批自己发布/本课程的作业** | C-19 | 批改他人作业返回 1004 | 0.4d | ⬜ |
| C-23 | 作业统计 14.4 | BE | `GET /teacher/homeworks/{id}/stats`；提交数/总人数、均分/最高/最低、`top_errors`（按题错率） | C-22 | 与手工 SQL 核对一致 | 0.4d | ⬜ |
| C-24 | 教师作业列表（文档缺口） | BE | `GET /teacher/homeworks`；只返回自己发布的，含提交进度 | C-14 | 教师端能选作业进批改页 | 0.3d | ⬜ |
| C-25 | 现有快捷入口保留 | BE | `POST /teacher/homework/quick` 保持可用，**不删除**；内部改为复用新 Service 或加注释说明仅演示 | 无 | 大屏“今日布置作业”指标仍增长 | 0.2d | ⬜ |

### 4.3 后端：错题本（1～1.5 天）

| 编号 | 任务 | 层 | 具体内容 | 依赖 | 完成判据 | 预估 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-30 | 错题列表 8.1 | BE | `GET /wrong-book`；按 `course_id`（join question）、`mastery_status` 筛选；返回 `similar_question_ids`（取前 3） | C-18 | 列表只含本人错题 | 0.5d | ⬜ |
| C-31 | 标记已掌握 8.2 | BE | `POST /wrong-book/{id}/resolve`；`mastery_status=2`、写 `resolved_at`；校验记录属于本人 | C-30 | 改他人错题返回 1004 | 0.2d | ⬜ |
| C-32 | 错题统计 8.3 | BE | `GET /wrong-book/stats`；总数/未掌握/复习中/已掌握 + `by_kp` TopN | C-30 | 数字与列表筛选结果一致 | 0.3d | ⬜ |
| C-33 | 同类题练习 | BE | 从错题进入练习：复用 7.7 作答入口，`answer_record.source_type=3`，不生成 `submission` | C-30 | 练习记录不污染作业成绩 | 0.3d | ⬜ |

### 4.4 前端（4～5 天）

| 编号 | 任务 | 层 | 具体内容 | 依赖 | 完成判据 | 预估 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-40 | API 层 | FE | `api/v1/homework.js`、`question.js`、`wrongbook.js`；统一走 `utils/request`，错误提示统一 | C-14 起 | 无硬编码 mock | 0.3d | ⬜ |
| C-41 | 学生作业列表 `/homework` | FE | 卡片/表格、状态标签、截止倒计时、筛选；空态与骨架屏 | C-15 | 真实请求，切筛选有变化 | 0.6d | ⬜ |
| C-42 | 作业详情与作答 `/homework/:id` | FE | 题目导航、逐题暂存、整份提交、提交结果、解析展示；未提交前不显示答案 | C-16~C-19 | 刷新后可续答（后端有记录） | 1.2d | ⬜ |
| C-43 | 错题本 `/wrongbook` | FE | 统计卡、筛选、列表、标记掌握、同类题练习入口 | C-30~C-33 | 标记后列表与统计同步变化 | 0.8d | ⬜ |
| C-44 | 教师发布作业 `/teacher/homework/publish` | FE | 选课程/班级、选题目（题库弹窗）、设分值/截止/迟交 | C-14 | 发布后学生端可见 | 0.8d | ⬜ |
| C-45 | 教师提交与批改 `/teacher/homework/:id/submissions` | FE | 提交列表、得分、逐份批改、评语、统计区 | C-22~C-24 | 批改后学生端成绩更新 | 0.8d | ⬜ |
| C-46 | 题库维护 `/teacher/questions` | FE | 列表筛选、新增/编辑、上下架、批量导入（粘贴 JSON 或上传文件）与失败明细 | C-13 | 导入 10 条可看到逐条结果 | 1d | ⬜ |
| C-47 | 路由与菜单 | FE | 只加自己条目；`meta.roles/permissions` 与权限码一致 | D 的权限码 | 学生看不到教师页，反之亦然 | 0.3d | ⬜ |

### 4.5 测试、文档、演示（2 天）

| 编号 | 任务 | 层 | 具体内容 | 依赖 | 完成判据 | 预估 | 状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| C-50 | 单元测试 | Test | 判分引擎、错题 upsert 累加、开始/整份提交幂等、状态机、越权 | C-21 等 | `mvn test` 全绿，新增用例 ≥15 | 0.8d | ⬜ |
| C-51 | 三类基本验证 | Test | 正常流程、参数异常（缺字段/超长/负分/不存在 ID）、未登录与越权 | 全部接口 | 有截图或记录表 | 0.4d | ⬜ |
| C-52 | 接口文档更新 | Doc | 第 7/8/12/14.4/14.7 状态；补 3 个文档缺口接口、判分规则、错误码 | 接口定稿 | 只有源码存在才标 ✅ | 0.3d | ⬜ |
| C-53 | 演示脚本 | Doc | 3～5 分钟：业务价值 → 调用链路 → 本人完成内容 | 闭环跑通 | 能照着念完不卡壳 | 0.3d | ⬜ |
| C-54 | 构建与合入前检查 | Test | `mvn compile`、`mvn test`、`npm run build`；SQL 双环境执行；`git diff` 确认无共享文件大改 | 全部 | 三项通过且有输出记录 | 0.2d | ⬜ |

### 4.6 二期（一期闭环验收后再排）

| 编号 | 任务 | 层 | 具体内容 | 依赖 | 状态 |
| --- | --- | --- | --- | --- | --- |
| C-60 | 试卷列表/详情 12.1、12.2 | BE+FE | `exam_paper` 查询 + 逐题解析 | 无 | ⬜ |
| C-61 | 试卷智能解析 12.3 | BE+FE | 上传 → OCR + AI 拆题 → 入库；异步任务进度 | B 的 OCR/解析 + A 的 4.9 任务接口 | ⬜ |
| C-62 | 课件上传/列表 12.4、12.6 | BE+FE | **统一走 A 的预签名上传**，Java 只登记 `file_url`，不落本地盘 | A 的文件接口 | ⬜ |
| C-63 | 课件解析 12.5 | BE+FE | 触发 ASR 转写 + 重点提取，回写 `transcript_text/key_points` | B 的 ASR/解析服务 | ⬜ |
| C-64 | AI 智能出题 7.3 | BE+FE | 调 B 的契约拿 `task_id`，轮询进度后写 `question(source_type=4)` | B 的 AI 出题契约 | ⬜ |

---

## 5. 接口实现清单

| 章节 | 方法 | 路径 | 权限码 | 阶段 | 备注 |
| --- | --- | --- | --- | --- | --- |
| 7.1 | GET | `/api/v1/questions/{id}` | `question:view` | P0 | 未提交不返答案 |
| 7.2 | GET | `/api/v1/questions/{id}/similar` | `question:view` | P0 | 📌 必做 |
| 7.3 | POST | `/api/v1/questions/ai-generate` | `question:create` | P2 | 调 B |
| 7.4 | GET | `/api/v1/homeworks` | `homework:list` | P0 | 📌 必做 |
| 7.5 | GET | `/api/v1/homeworks/{id}` | `homework:view` | P0 | 📌 必做 |
| 7.6 | POST | `/api/v1/homeworks/{id}/start` | `homework:submit` | P0 | 幂等 |
| 7.7 | POST | `/api/v1/homeworks/submissions/{id}/answers` | `homework:submit` | P0 | 判分 + 错题收录 |
| 7.8 | POST | `/api/v1/homeworks/submissions/{id}/submit` | `homework:submit` | P0 | 📌 必做，幂等 |
| 7.9 | GET | `/api/v1/homeworks/{id}/submission` | `homework:view` | P0 | 无记录返空 |
| 7.10 | PATCH | `/api/v1/homeworks/submissions/{id}/grade` | `homework:grade` | P0 | 提前到一期 |
| 7.11 | POST | `/api/v1/homeworks` | `homework:create` | P0 | 提前到一期 |
| 8.1 | GET | `/api/v1/wrong-book` | `wrongbook:list`（新增） | P0 | 📌 必做 |
| 8.2 | POST | `/api/v1/wrong-book/{id}/resolve` | `wrongbook:resolve`（新增） | P0 | 本人校验 |
| 8.3 | GET | `/api/v1/wrong-book/stats` | `wrongbook:list` | P0 | |
| 12.1 | GET | `/api/v1/exam-papers` | `exam:list` | P2 | |
| 12.2 | GET | `/api/v1/exam-papers/{id}` | `exam:view` | P2 | |
| 12.3 | POST | `/api/v1/exam-papers/smart-parse` | `exam:parse`（新增） | P2 | 依赖 B |
| 12.4 | POST | `/api/v1/courses/{id}/courseware` | `courseware:create`（新增） | P2 | 建议改预签名 |
| 12.5 | POST | `/api/v1/courseware/{id}/parse` | `courseware:parse`（新增） | P2 | 📌 依赖 B |
| 12.6 | GET | `/api/v1/courses/{id}/courseware` | `courseware:list`（新增） | P2 | |
| 14.4 | GET | `/api/v1/teacher/homeworks/{id}/stats` | `homework:view` | P0 | 📌 必做 |
| 14.7 | POST | `/api/v1/teacher/questions/batch-import` | `question:create` | P0 | |
| 补-1 | GET | `/api/v1/questions`（文档未定义） | `question:list` | P0 | 题库页必需 |
| 补-2 | PUT/DELETE | `/api/v1/questions/{id}`（文档未定义） | `question:update/delete` | P0 | 题库页必需 |
| 补-3 | GET | `/api/v1/teacher/homeworks`（文档未定义） | `homework:list` | P0 | 教师选作业进批改页 |

---

## 6. 数据表职责表

| 表 | 归属 | 一期我要做的事 | 注意 |
| --- | --- | --- | --- |
| `question` | C | 增删改查、批量导入、同题推荐 | 与 A 的 `knowledge_point` 外键；知识点必须属于同课程 |
| `homework` | C | 创建即发布、截止判定、归档 | `class_id` 可空；学生可见性靠班级 |
| `homework_question` | C | 组卷、排序、分值合计 | 有 `uk(homework_id,question_id)` |
| `homework_submission` | C | 幂等开始、状态机、成绩汇总 | 有 `uk(homework_id,user_id)`，一人一条 |
| `answer_record` | C | 每次作答落一条；判分结果与用时 | **跨组风险**：B 的同类题练习、D 的学情都会用这张表，必须约定写入口 |
| `wrong_question` | C | 答错 upsert、累加 `wrong_count`、标记掌握 | 有 `uk(user_id,question_id)`；不能插重 |
| `exam_paper` | C（P2） | 试卷与题目 JSON 列表 | 无演示数据，需自备 |
| `courseware` | C（P2） | 课件登记、解析状态、转写结果 | 文件存 MinIO，表只存 URL |

---

## 7. 验收闭环分解（我的 7 步演示动线）

| 步 | 操作 | 预期 | 涉及接口 | 落表 |
| --- | --- | --- | --- | --- |
| 1 | 教师选题库发布作业 | 学生端立刻出现该作业 | 7.11 | `homework`、`homework_question` |
| 2 | 学生打开作业看到题目与智能分析 | 难度分布/知识点正确，未提交看不到答案 | 7.4、7.5、7.1 | 只读 |
| 3 | 学生开始作答 | 生成一条进行中提交 | 7.6 | `homework_submission` |
| 4 | 逐题提交（含暂存与最终） | 客观题即时判分，暂存不判 | 7.7 | `answer_record`、`wrong_question` |
| 5 | 整份提交 | 客观分汇总，主观题待批 | 7.8 | `homework_submission` |
| 6 | 教师批改主观题 | 总分更新，学生端可见 | 7.10 | `homework_submission` |
| 7 | 学生看错题本并完成同类题练习 | 错题自动收录，练习不污染作业成绩 | 8.1、8.2、8.3、7.2、7.7 | `wrong_question`、`answer_record` |

---

## 8. 必须先确认的事项（谈不妥就会返工）

| # | 问题 | 我的建议 | 找谁 | 阻塞什么 |
| --- | --- | --- | --- | --- |
| 1 | 学生与班级归属、班级成员查询谁提供？`homework.class_id` 要判断学生是否属于该作业 | 由 A 在 FR-02 基础数据里提供 `class_member` 查询 Service | A | C-14、C-15 的可见性 |
| 2 | `analysis.weak_hint`（薄弱知识点提示）数据从哪来？需要 D 的 `knowledge_mastery` | D 提供只读 `MasteryQueryService`；拿不到时降级为“按错题数排序” | D | C-16 |
| 3 | `answer_record` 谁来写？B 的同类题练习也会产生作答 | **统一由 C 提供内部写入口**，B 调 C 的 internal 接口；D 只读 | B、D | C-33、跨组数据一致性 |
| 4 | 判分细则：多选漏选是否给分、填空大小写/多答案、数值容差 | 多选漏选 0 分（严格）；填空去空格+忽略大小写；数值容差 1e-6；写进接口文档 | 我定，告知全组 | C-21 |
| 5 | 新增 3 个文档未定义接口（题目列表、题目改删、教师作业列表）是否同意 | 同意并先改文档再写码，符合“先文档后代码”约定 | 全组 | C-12、C-24 |
| 6 | ID 是否统一按字符串返回？当前全局返回数字 | 新接口 VO 用 String 输出 `id`，存量接口列入联调整改 | 全组（D 牵头） | 前端精度隐患 |
| 7 | 题目含 LaTeX，前端是否引入 katex？当前无渲染依赖 | 一期纯文本 + 上下标简化展示；二期再评估 katex（需评估包体积） | 我定 | C-42 |
| 8 | 课件/试卷上传：12.4 是 multipart，A 的 17.3 是预签名直传 | 统一走预签名 + 登记 `file_url`，Java 不接 multipart | A | C-62 |
| 9 | 作业完成提醒走 A 的通知模块，触发点在哪 | 发布作业时调 A 的 `NotificationService` 或发事件 | A | FR-04 完成提醒 |
| 10 | 4.9 异步任务进度 `/tasks/{id}` 归谁 | 归 A（第 4 章），C 只消费 | A | C-61、C-64 |

---

## 9. 提交前自检清单

- [ ] `cd backend && mvn compile -DskipTests` 通过
- [ ] `cd backend && mvn test` 通过（新增用例计入，且不引入环境变量依赖）
- [ ] `cd frontend && npm run build` 通过，无新增警告
- [ ] 增量 SQL 在“已有库”和“空库”各执行一次，均可重复执行
- [ ] 演示数据一条命令可复现，且第二次执行不产生重复
- [ ] 三类验证齐全：正常、参数异常、未登录/越权
- [ ] 学生看不到教师接口、教师批不了别人作业（实测）
- [ ] 所有接口均有 `@PreAuthorize`，无裸露接口
- [ ] 接口文档状态已更新，只有源码存在才 ✅
- [ ] `git status` 干净，未误提交 `docker-compose.yml`、`.run/`
- [ ] 共享文件（`router/index.js`、`config/menus.js`）为小步提交
- [ ] 演示脚本可 3～5 分钟讲完，含业务价值与调用链路

---

## 10. 风险表

| 风险 | 影响 | 应对 |
| --- | --- | --- |
| A 的课程/知识点/班级接口未就绪 | 作业无法绑定课程，闭环断 | 先按接口文档写 DTO 与自测数据，A 就绪后只换数据源；每日同步一次 |
| D 的掌握度接口延迟 | 7.5 智能分析缺一块 | 降级实现，字段保留，后续接入不改前端 |
| 班级归属无服务 | 学生看到不属于自己的作业 | 一期先按 `class_id` 为空或“课程内全部学生”简化，并把限制写进文档，二期补 |
| 判分规则反复 | 返工 | 第 2 天前定稿并写入接口文档，后续只加不改 |
| 共享路由/菜单冲突 | 合并困难 | 只增不改，独立小提交，冲突当场解决 |
| 前端无 LaTeX 渲染 | 数学题显示难看 | 一期纯文本兜底，演示选题避开复杂公式 |
| 与 B/D 重复写 `answer_record` | 数据口径不一致 | 第 8 节第 3 条必须落地为契约 |

---

## 11. 建议排期（可按实际压缩）

| 时间 | 内容 | 里程碑 |
| --- | --- | --- |
| 第 1 天 | C-01～C-04：分支、SQL、演示数据、契约对齐 | 能空跑，数据可复现 |
| 第 2～4 天 | C-10～C-16：题库、发布、列表、详情 | 教师能发、学生能看 |
| 第 5～6 天 | C-17～C-25：作答、判分、提交、批改、统计 | 后端闭环通 |
| 第 6～8 天 | C-30～C-33：错题本 | 错题自动收录可演示 |
| 第 7～10 天 | C-40～C-47：前端四组页面 | 全链路可点 |
| 第 11～12 天 | C-50～C-54：测试、文档、演示、构建 | 可合入 `dev` |
| 之后 | C-60～C-64 二期 | 视时间取舍 |

> 若工期紧，砍的顺序建议：题库维护页（C-46）→ 教师统计（C-23）→ 同类题练习（C-33）→ 二期全部。**不可砍**：发布、作答、提交、判分、错题收录、批改。