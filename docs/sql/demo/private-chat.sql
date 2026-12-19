SET NAMES utf8mb4;
USE ai_tutor;

-- Use one password for the accounts supplied by the dashboard and demo fixtures.
UPDATE sys_user u
JOIN sys_user demo_teacher ON demo_teacher.user_no = 'T20001'
SET u.password_hash = demo_teacher.password_hash
WHERE u.user_no IN ('T20002', 'T20003') OR u.user_no LIKE 'S2024%';

INSERT INTO class_member (class_id, user_id, member_type)
SELECT c.class_id, c.teacher_id, 2 FROM course c
JOIN course_catalog cc ON cc.id = c.catalog_id
WHERE cc.course_code IN ('CS101', 'EN201', 'MA301');

-- The PowerShell sync reads the generated IDs and message metadata for MongoDB.
INSERT INTO private_conversation (
    conversation_no, user_a_id, user_b_id, last_message_id, last_message_at,
    last_message_preview, a_unread_count, b_unread_count
)
SELECT 'DEMO-CS101-CHAT', LEAST(c.teacher_id, s.id), GREATEST(c.teacher_id, s.id),
       1, NOW(), '同学你好，欢迎来讨论数据结构作业。', s.id < c.teacher_id, s.id > c.teacher_id
FROM course c
JOIN course_catalog cc ON cc.id = c.catalog_id
JOIN class_info ci ON ci.id = c.class_id AND ci.class_code = 'SE2401'
JOIN class_member cm ON cm.class_id = c.class_id AND cm.member_type = 1
JOIN sys_user s ON s.id = cm.user_id
WHERE cc.course_code = 'CS101' AND s.user_no = 'S2024001';
