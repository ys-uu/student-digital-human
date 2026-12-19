-- 学习计划关联课程：除正式开课记录 course.id 外，支持关联教师自建课 teacher_custom_course.id。
-- 可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'study_plan' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE study_plan
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER course_id,
      ADD KEY idx_study_plan_custom_course (custom_course_id),
      ADD CONSTRAINT fk_study_plan_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id)'
);
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;
