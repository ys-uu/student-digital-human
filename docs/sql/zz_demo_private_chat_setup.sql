-- ============================================================
-- 私信功能最小演示数据
-- 目的：建立「班级 - 学生 - 老师 - 课程」关系，让私信联系人可见
-- 关系链：
--   T20002（李老师，role=2）＝ 授课老师
--   S001 / S002（学生，role=1）同班，且都选了 T20002 的课
-- 结果：
--   S001 ↔ S002     可私信（同学）
--   S001 ↔ T20002   可私信（学生 → 我的老师）
--   S002 ↔ T20002   可私信
--   T20002 ↔ T20003 不可私信（教师之间不开放）
-- ============================================================
SET NAMES utf8mb4;
USE ai_tutor;

-- 1. 班级（owner_teacher_id 指向李老师，先查一下它的 id）
INSERT INTO `class_info` (`class_name`, `class_code`, `college`, `grade`, `owner_teacher_id`, `status`)
SELECT '2024级计算机1班', 'C2024CS01', '计算机学院', '2024',
       (SELECT id FROM sys_user WHERE user_no = 'T20002' LIMIT 1), 1
WHERE NOT EXISTS (SELECT 1 FROM class_info WHERE class_code = 'C2024CS01');

-- 2. 两个学生账号（密码与 T20002 相同：123456）
--    复用 T20002 的 password_hash，避免自己生成 bcrypt
INSERT INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
SELECT 'S001', (SELECT password_hash FROM sys_user WHERE user_no = 'T20002' LIMIT 1), '张同学', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_no = 'S001');

INSERT INTO `sys_user` (`user_no`, `password_hash`, `real_name`, `role`, `status`)
SELECT 'S002', (SELECT password_hash FROM sys_user WHERE user_no = 'T20002' LIMIT 1), '李同学', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_no = 'S002');

-- 3. 学生加入班级（member_type = 1 表示学生）
INSERT INTO `class_member` (`class_id`, `user_id`, `member_type`)
SELECT c.id, u.id, 1
FROM class_info c, sys_user u
WHERE c.class_code = 'C2024CS01'
  AND u.user_no = 'S001'
  AND NOT EXISTS (SELECT 1 FROM class_member cm WHERE cm.class_id = c.id AND cm.user_id = u.id);

INSERT INTO `class_member` (`class_id`, `user_id`, `member_type`)
SELECT c.id, u.id, 1
FROM class_info c, sys_user u
WHERE c.class_code = 'C2024CS01'
  AND u.user_no = 'S002'
  AND NOT EXISTS (SELECT 1 FROM class_member cm WHERE cm.class_id = c.id AND cm.user_id = u.id);

-- 4. 课程主档和李老师在演示班级的开课记录。
INSERT INTO `course_catalog` (`course_code`, `course_name`, `college`, `credit`, `course_category`)
SELECT 'C001', '大学英语（一）', '计算机学院', 3.0, 1
WHERE NOT EXISTS (SELECT 1 FROM course_catalog WHERE course_code = 'C001');

INSERT INTO `course` (`catalog_id`, `class_id`, `teacher_id`)
SELECT cc.id, ci.id, t.id
FROM course_catalog cc
JOIN class_info ci ON ci.class_code = 'C2024CS01' AND ci.is_deleted = 0
JOIN sys_user t ON t.user_no = 'T20002' AND t.role = 2 AND t.is_deleted = 0
WHERE cc.course_code = 'C001' AND cc.status = 1 AND cc.is_deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM course c WHERE c.catalog_id = cc.id AND c.class_id = ci.id
        AND c.teacher_id = t.id AND c.is_deleted = 0
  );

-- 5. 学生端资料（部分业务可能要求）
INSERT INTO `student_profile` (`user_id`, `student_no`, `college`, `major`, `grade`, `class_name`)
SELECT u.id, 'S001', '计算机学院', '计算机科学与技术', '2024', '2024级计算机1班'
FROM sys_user u WHERE u.user_no = 'S001'
  AND NOT EXISTS (SELECT 1 FROM student_profile sp WHERE sp.user_id = u.id);

INSERT INTO `student_profile` (`user_id`, `student_no`, `college`, `major`, `grade`, `class_name`)
SELECT u.id, 'S002', '计算机学院', '计算机科学与技术', '2024', '2024级计算机1班'
FROM sys_user u WHERE u.user_no = 'S002'
  AND NOT EXISTS (SELECT 1 FROM student_profile sp WHERE sp.user_id = u.id);

-- ============================================================
-- 验证查询
-- ============================================================
SELECT '=== 用户 ===' AS section;
SELECT id, user_no, real_name, role FROM sys_user WHERE user_no IN ('T20002','T20003','S001','S002') ORDER BY id;

SELECT '=== 班级 ===' AS section;
SELECT id, class_name, class_code FROM class_info WHERE class_code='C2024CS01';

SELECT '=== 班级成员 ===' AS section;
SELECT cm.id, cm.class_id, u.user_no, u.real_name, cm.member_type
FROM class_member cm JOIN sys_user u ON u.id = cm.user_id
WHERE cm.class_id = (SELECT id FROM class_info WHERE class_code='C2024CS01');

SELECT '=== 课程 ===' AS section;
SELECT c.id, cc.course_code, cc.course_name, c.class_id, c.teacher_id
FROM course c
JOIN course_catalog cc ON cc.id = c.catalog_id
JOIN class_info ci ON ci.id = c.class_id
WHERE cc.course_code = 'C001' AND ci.class_code = 'C2024CS01' AND c.is_deleted = 0;