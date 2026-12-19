-- 自建课与班级关联：教师自建课归属教师，通过班级组织学生；
-- 学生凭班级号（class_code）申请加入班级，审批通过后即加入对应课程。可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'class_info' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE class_info
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER owner_teacher_id,
      ADD KEY idx_class_custom_course (custom_course_id),
      ADD CONSTRAINT fk_class_info_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id)'
);
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;
