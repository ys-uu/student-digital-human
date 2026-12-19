-- ============================================================
-- 私信功能演示数据
-- ============================================================
-- 用途：建立“班级—课程—学生成员”关系，使私信联系人列表可正常展示。
-- 特点：可重复执行，不会重复插入成员。
-- 执行：
--   docker exec -i aitutor-mysql mysql -uroot -p123456 --default-character-set=utf8mb4 ai_tutor < docs/sql/private_chat_demo_data.sql
-- ============================================================

SET NAMES utf8mb4;
USE `ai_tutor`;

START TRANSACTION;

-- 1. 创建演示班级
-- 班主任不再硬编码 id：优先取工号 T10001，否则回退到任意一名未删除教师，
-- 避免换库后 owner_teacher_id 指向不存在的用户而触发外键失败
INSERT INTO `class_info` (
    `class_name`, `class_code`, `college`, `grade`,
    `owner_teacher_id`, `status`, `is_deleted`
)
SELECT '软件工程演示班', 'DEMO-SE-2024', '软件学院', '2024', u.`id`, 1, 0
FROM `sys_user` u
WHERE u.`role` = 2 AND u.`is_deleted` = 0
ORDER BY (u.`user_no` = 'T10001') DESC, u.`id`
LIMIT 1
ON DUPLICATE KEY UPDATE
    `class_name` = VALUES(`class_name`),
    `college` = VALUES(`college`),
    `grade` = VALUES(`grade`),
    `owner_teacher_id` = VALUES(`owner_teacher_id`),
    `status` = 1,
    `is_deleted` = 0;

-- 2. 定位演示班级
SELECT @class_id := `id`
FROM `class_info`
WHERE `class_code` = 'DEMO-SE-2024';

-- 3. 定位每门课程的第一条开课记录，作为旧版演示数据的开课记录。
SELECT MIN(CASE WHEN cc.`course_code` = 'CS101' THEN c.`id` END),
       MIN(CASE WHEN cc.`course_code` = 'EN201' THEN c.`id` END),
       MIN(CASE WHEN cc.`course_code` = 'MA301' THEN c.`id` END)
INTO @demo_cs101_id, @demo_en201_id, @demo_ma301_id
FROM `course` c JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
WHERE cc.`course_code` IN ('CS101', 'EN201', 'MA301');

UPDATE `course`
SET `class_id` = @class_id,
    `status` = 1,
    `is_deleted` = 0
WHERE `id` IN (@demo_cs101_id, @demo_en201_id, @demo_ma301_id) AND @class_id IS NOT NULL;

-- 3.1 让工号 T10001 的教师真正承担 CS101
--     教师端联系人按「我任课班级的学生」推导，若该教师没有任何课程，登录后联系人列表为空。
--     v1.4 造的 T20002/T20003 密码哈希未知、无法登录，因此把 CS101 归到 T10001 名下。
UPDATE `course` c
JOIN `sys_user` u ON u.`user_no` = 'T10001' AND u.`is_deleted` = 0 AND u.`role` = 2
SET c.`teacher_id` = u.`id`
WHERE c.`id` = @demo_cs101_id;

-- 4. 将现有学生加入演示班级（按角色筛选，不再硬编码用户 id）
INSERT INTO `class_member` (
    `class_id`, `user_id`, `member_type`, `joined_at`
)
SELECT @class_id, u.`id`, 1, NOW()
FROM `sys_user` u
WHERE @class_id IS NOT NULL
  AND u.`role` = 1
  AND u.`status` = 1
  AND u.`is_deleted` = 0
ON DUPLICATE KEY UPDATE
    `is_deleted` = 0;

COMMIT;

-- 5. 验证数据
SELECT `id`, `class_name`, `class_code`, `owner_teacher_id`, `status`, `is_deleted`
FROM `class_info`
WHERE `class_code` = 'DEMO-SE-2024';

SELECT c.`id`, cc.`course_code`, cc.`course_name`, c.`class_id`, c.`teacher_id`, c.`status`, c.`is_deleted`
FROM `course` c JOIN `course_catalog` cc ON cc.`id` = c.`catalog_id`
WHERE c.`id` IN (@demo_cs101_id, @demo_en201_id, @demo_ma301_id)
ORDER BY c.`id`;

SELECT cm.`class_id`, cm.`user_id`, u.`user_no`, u.`real_name`,
       cm.`member_type`, cm.`is_deleted`
FROM `class_member` cm
JOIN `sys_user` u ON u.`id` = cm.`user_id`
WHERE cm.`class_id` = @class_id
ORDER BY cm.`member_type`, cm.`user_id`;
