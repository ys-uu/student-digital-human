SET NAMES utf8mb4;
USE ai_tutor;

-- Seed the teacher required by the dashboard fixture and the admin used to view it.
SET @demo_password_hash = '$2a$10$74OJ41Bimth0csaIfX6wYO3fjBSj9/Z4jdC2mpglWrvHPB4AH5sjm';

INSERT INTO sys_user (user_no, password_hash, real_name, role, status)
VALUES ('T20001', @demo_password_hash, '数据结构演示教师', 2, 1),
       ('DEMO_ADMIN', @demo_password_hash, '演示管理员', 3, 1);

INSERT INTO sys_user_role (user_id, role_id)
SELECT id, role FROM sys_user WHERE user_no IN ('T20001', 'DEMO_ADMIN');

INSERT INTO teacher_profile (user_id, teacher_no, college, department, title)
SELECT id, user_no, '计算机学院', '计算机系', '讲师'
FROM sys_user WHERE user_no = 'T20001';
