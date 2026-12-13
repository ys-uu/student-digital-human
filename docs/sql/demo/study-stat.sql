-- ============================================================
-- 学情统计与成长报告演示数据（成员 D）
-- 依赖：ai_tutor.sql、rbac.sql、v2.5_growth_report_task.sql 已执行
-- 说明：本脚本只造「事实数据」，不直接写 study_stat_daily / knowledge_mastery；
--       两张统计表由 D 的重算接口落库（见文末验收步骤），以验证真实口径。
--       可重复执行（第二次自动跳过，seed_key=studystat_d1）。
-- 执行：mysql -uroot -p123456 --default-character-set=utf8mb4 < study-stat.sql
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `demo_seed_log` (
  `seed_key` VARCHAR(64) NOT NULL COMMENT '种子标识',
  `applied_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',
  PRIMARY KEY (`seed_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='演示数据执行记录';

DROP PROCEDURE IF EXISTS `seed_studystat_demo`;

DELIMITER $$

CREATE PROCEDURE `seed_studystat_demo`()
BEGIN
  -- 演示账号统一密码 12345678（BCrypt $2a$10，与项目 BCryptPasswordEncoder 兼容）
  DECLARE v_pwd VARCHAR(72) DEFAULT '$2a$10$74OJ41Bimth0csaIfX6wYO3fjBSj9/Z4jdC2mpglWrvHPB4AH5sjm';
  DECLARE v_t1 BIGINT DEFAULT 0;     -- 教师 T20001
  DECLARE v_cls BIGINT DEFAULT 0;    -- 班级 SE2401
  DECLARE v_cat BIGINT DEFAULT 0;    -- 课程主档 CS101
  DECLARE v_course BIGINT DEFAULT 0; -- 开课记录
  DECLARE v_ch BIGINT DEFAULT 0;     -- 章节
  DECLARE v_kp BIGINT DEFAULT 0;     -- 知识点
  DECLARE v_q BIGINT DEFAULT 0;      -- 题目
  DECLARE v_hw BIGINT DEFAULT 0;     -- 作业
  DECLARE v_sub BIGINT DEFAULT 0;    -- 提交
  DECLARE v_stu BIGINT DEFAULT 0;    -- 学生 S2024001
  DECLARE v_date DATE DEFAULT '2026-12-11';

  IF EXISTS (SELECT 1 FROM `demo_seed_log` WHERE `seed_key` = 'studystat_d1') THEN
    SELECT '学情演示数据已存在，跳过' AS message;
  ELSE
    -- ---------- 教师 T20001（历史演示账号，缺失则创建） ----------
    INSERT IGNORE INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
    VALUES ('T20001', v_pwd, '数据结构演示教师', 2, 1);
    SET v_t1 = (SELECT `id` FROM `sys_user` WHERE `user_no` = 'T20001');
    INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`) VALUES (v_t1, 2);
    INSERT INTO `teacher_profile` (`user_id`, `teacher_no`, `college`, `department`, `title`)
    SELECT v_t1, 'T20001', '计算机学院', '计算机系', '讲师'
    WHERE NOT EXISTS (SELECT 1 FROM `teacher_profile` WHERE `user_id` = v_t1);

    -- ---------- 班级 SE2401（任课教师同时为班主任，覆盖两种可见口径） ----------
    INSERT INTO `class_info` (`class_name`, `class_code`, `college`, `grade`, `owner_teacher_id`, `status`)
    SELECT '软件工程2401', 'SE2401', '计算机学院', '2024', v_t1, 1
    WHERE NOT EXISTS (SELECT 1 FROM `class_info` WHERE `class_code` = 'SE2401' AND `is_deleted` = 0);
    SET v_cls = (SELECT `id` FROM `class_info` WHERE `class_code` = 'SE2401' AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    -- ---------- 课程主档 CS101 + 开课记录 ----------
    INSERT INTO `course_catalog` (`course_code`, `course_name`, `college`, `credit`, `course_category`, `subject_type`, `intro`)
    SELECT 'CS101', '数据结构', '计算机学院', 4.0, 2, 1, '线性表、树、图与常用算法'
    WHERE NOT EXISTS (SELECT 1 FROM `course_catalog` WHERE `course_code` = 'CS101' AND `is_deleted` = 0);
    SET v_cat = (SELECT `id` FROM `course_catalog` WHERE `course_code` = 'CS101' AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    INSERT INTO `course` (`catalog_id`, `academic_term`, `class_id`, `teacher_id`, `status`)
    SELECT v_cat, '2026-2027-1', v_cls, v_t1, 1
    WHERE NOT EXISTS (
      SELECT 1 FROM `course`
      WHERE `catalog_id` = v_cat AND `class_id` = v_cls AND `teacher_id` = v_t1 AND `is_deleted` = 0
    );
    SET v_course = (
      SELECT `id` FROM `course`
      WHERE `catalog_id` = v_cat AND `class_id` = v_cls AND `teacher_id` = v_t1 AND `is_deleted` = 0
      ORDER BY `id` LIMIT 1
    );

    -- ---------- 学生 S2024001（验收学生） ----------
    INSERT IGNORE INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
    VALUES ('S2024001', v_pwd, '陈子昂', 1, 1);
    SET v_stu = (SELECT `id` FROM `sys_user` WHERE `user_no` = 'S2024001');
    INSERT IGNORE INTO `sys_user_role` (`user_id`, `role_id`) VALUES (v_stu, 1);
    INSERT INTO `student_profile` (`user_id`, `student_no`, `college`, `major`, `grade`, `class_name`, `enrollment_year`)
    SELECT v_stu, 'S2024001', '计算机学院', '软件工程', '2024', '软件工程2401', 2024
    WHERE NOT EXISTS (SELECT 1 FROM `student_profile` WHERE `user_id` = v_stu);
    INSERT INTO `class_member` (`class_id`, `user_id`, `member_type`)
    SELECT v_cls, v_stu, 1
    WHERE NOT EXISTS (
      SELECT 1 FROM `class_member`
      WHERE `class_id` = v_cls AND `user_id` = v_stu AND `member_type` = 1 AND `is_deleted` = 0
    );

    -- ---------- 章节 / 知识点 / 题目（D 专用编码，不与其它演示脚本冲突） ----------
    INSERT INTO `chapter` (`course_id`, `chapter_no`, `chapter_name`, `sort_order`)
    SELECT v_course, 'D-1', '学情验收章节', 1
    WHERE NOT EXISTS (SELECT 1 FROM `chapter` WHERE `course_id` = v_course AND `chapter_no` = 'D-1' AND `is_deleted` = 0);
    SET v_ch = (SELECT `id` FROM `chapter` WHERE `course_id` = v_course AND `chapter_no` = 'D-1' AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    INSERT INTO `knowledge_point` (`course_id`, `chapter_id`, `kp_code`, `kp_name`, `is_key`, `mastery_threshold`)
    SELECT v_course, v_ch, 'D-KP-01', '顺序表与链表（D验收）', 1, 60
    WHERE NOT EXISTS (SELECT 1 FROM `knowledge_point` WHERE `course_id` = v_course AND `kp_code` = 'D-KP-01' AND `is_deleted` = 0);
    SET v_kp = (SELECT `id` FROM `knowledge_point` WHERE `course_id` = v_course AND `kp_code` = 'D-KP-01' AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    INSERT INTO `question` (`course_id`, `kp_id`, `question_type`, `difficulty`, `content`, `options`, `answer`, `analysis`, `source_type`, `source_desc`)
    SELECT v_course, v_kp, 1, 3, '在单链表中删除一个结点，下列说法正确的是？',
           JSON_OBJECT('A', '需要先找到前驱', 'B', '只能从尾部删除', 'C', '无需修改任何指针', 'D', '必须把链表长度减半'),
           'A', '删除单链表结点需先定位其前驱，再调整指针。', 3, 'D-STUDYSTAT-01'
    WHERE NOT EXISTS (SELECT 1 FROM `question` WHERE `course_id` = v_course AND `source_desc` = 'D-STUDYSTAT-01' AND `is_deleted` = 0);
    SET v_q = (SELECT `id` FROM `question` WHERE `course_id` = v_course AND `source_desc` = 'D-STUDYSTAT-01' AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    -- ---------- 作业 + 题目关联 ----------
    INSERT INTO `homework` (`course_id`, `class_id`, `teacher_id`, `title`, `homework_type`, `publish_at`, `deadline`, `status`)
    SELECT v_course, v_cls, v_t1, 'D 学情验收作业（2026-12-11）', 1, TIMESTAMP(v_date, '08:00:00'), TIMESTAMP(v_date, '23:59:59'), 1
    WHERE NOT EXISTS (SELECT 1 FROM `homework` WHERE `course_id` = v_course AND `title` = 'D 学情验收作业（2026-12-11）' AND `is_deleted` = 0);
    SET v_hw = (SELECT `id` FROM `homework` WHERE `course_id` = v_course AND `title` = 'D 学情验收作业（2026-12-11）' AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    INSERT INTO `homework_question` (`homework_id`, `question_id`, `sort_order`, `score`)
    SELECT v_hw, v_q, 1, 10
    WHERE NOT EXISTS (SELECT 1 FROM `homework_question` WHERE `homework_id` = v_hw AND `question_id` = v_q AND `is_deleted` = 0);

    -- ---------- 提交：15:45:44 按时交卷，用时 300 秒 ----------
    INSERT INTO `homework_submission` (`homework_id`, `user_id`, `submit_status`, `start_at`, `submit_at`, `used_seconds`, `total_score`, `grade_status`)
    SELECT v_hw, v_stu, 2, TIMESTAMP(v_date, '15:40:44'), TIMESTAMP(v_date, '15:45:44'), 300, 0, 1
    WHERE NOT EXISTS (SELECT 1 FROM `homework_submission` WHERE `homework_id` = v_hw AND `user_id` = v_stu AND `is_deleted` = 0);
    SET v_sub = (SELECT `id` FROM `homework_submission` WHERE `homework_id` = v_hw AND `user_id` = v_stu AND `is_deleted` = 0 ORDER BY `id` LIMIT 1);

    -- ---------- 作答明细：答错（is_correct=0）→ 正确率 0 / 1 ----------
    INSERT INTO `answer_record` (`submission_id`, `user_id`, `question_id`, `kp_id`, `source_type`, `user_answer`, `is_correct`, `score`, `used_seconds`, `answer_time`)
    SELECT v_sub, v_stu, v_q, v_kp, 1, 'B', 0, 0, 300, TIMESTAMP(v_date, '15:45:44')
    WHERE NOT EXISTS (
      SELECT 1 FROM `answer_record`
      WHERE `submission_id` = v_sub AND `user_id` = v_stu AND `question_id` = v_q AND `source_type` = 1 AND `is_deleted` = 0
    );

    -- ---------- 复习任务：16:00 完成 → review_finished +1 ----------
    INSERT INTO `review_reminder` (`user_id`, `kp_id`, `stage`, `remind_at`, `remind_content`, `status`, `finished_at`)
    SELECT v_stu, v_kp, 1, TIMESTAMP(v_date, '15:00:00'), '概念默写', 1, TIMESTAMP(v_date, '16:00:00')
    WHERE NOT EXISTS (
      SELECT 1 FROM `review_reminder`
      WHERE `user_id` = v_stu AND `kp_id` = v_kp AND `remind_at` = TIMESTAMP(v_date, '15:00:00') AND `is_deleted` = 0
    );

    -- ---------- 答疑：一条学生消息 → qa_count +1（B 未确认，按基线默认：学生消息数） ----------
    INSERT INTO `chat_session` (`session_no`, `user_id`, `course_id`, `scene_type`, `title`, `status`, `message_count`, `last_message_at`, `create_time`)
    SELECT 'D-STUDYSTAT-CHAT', v_stu, v_course, 1, '学情验收答疑', 1, 1, TIMESTAMP(v_date, '10:00:00'), TIMESTAMP(v_date, '10:00:00')
    WHERE NOT EXISTS (SELECT 1 FROM `chat_session` WHERE `session_no` = 'D-STUDYSTAT-CHAT');

    INSERT INTO `chat_message` (`session_id`, `sender_role`, `msg_type`, `content`, `reply_duration_ms`, `create_time`)
    SELECT s.`id`, 1, 1, '老师，单链表删除为什么要先找前驱？', NULL, TIMESTAMP(v_date, '10:00:00')
    FROM `chat_session` s
    WHERE s.`session_no` = 'D-STUDYSTAT-CHAT'
      AND NOT EXISTS (
        SELECT 1 FROM `chat_message`
        WHERE `session_id` = s.`id` AND `sender_role` = 1 AND `content` = '老师，单链表删除为什么要先找前驱？'
      );

    INSERT INTO `demo_seed_log` (`seed_key`) VALUES ('studystat_d1');
    SELECT '学情演示数据生成完成' AS message;
  END IF;
END$$

DELIMITER ;

CALL `seed_studystat_demo`();
DROP PROCEDURE IF EXISTS `seed_studystat_demo`;

-- ============================================================
-- 验收步骤（口径基线第 8 节）：
-- 1) POST /api/v1/admin/study-stats/recompute?date=2026-12-11
--    预期：study_stat_daily 新增一行 S2024001 × 该课程，
--          effective_minutes=5（300 秒），homework_count=1，
--          exercise_count=1，correct_count=0，正确率 0%，review_finished=1，qa_count=1。
-- 2) 重复执行同一 recompute → 不新增行（唯一键 + upsert 幂等）。
-- 3) POST /api/v1/admin/mastery/recompute
--    预期：knowledge_mastery 出现 S2024001 × D-KP-01，mastery_score < 60，weak_flag=1。
-- 4) 以 S2024001 登录，核对 累计/正确率、按课程切换、薄弱知识点列表、生成本周周报。
-- 5) 越权：T20002（非任课教师）访问该班学情 → 无权限；S2024002（其他学生）查 S2024001 周报 → 无权限。
-- ============================================================
