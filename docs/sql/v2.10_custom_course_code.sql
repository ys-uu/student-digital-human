-- 自建课程号：每门教师自建课分配唯一课程号（6 位数字），学生可按课程号或课程名称查找课程并申请加入对应班级。
-- 可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'teacher_custom_course' AND column_name = 'course_code'
), 'SELECT 1',
   'ALTER TABLE teacher_custom_course ADD COLUMN course_code VARCHAR(32) NULL AFTER teacher_id'
);
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

-- 为历史自建课回填唯一课程号（6 位数字，700000 + id）
UPDATE teacher_custom_course
SET course_code = LPAD(700000 + id, 6, '0')
WHERE course_code IS NULL OR course_code = '';

SET @idx = IF(EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'teacher_custom_course' AND index_name = 'uk_custom_course_code'
), 'SELECT 1',
   'ALTER TABLE teacher_custom_course MODIFY COLUMN course_code VARCHAR(32) NOT NULL, ADD UNIQUE KEY uk_custom_course_code (course_code)'
);
PREPARE statement_handle FROM @idx;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;
