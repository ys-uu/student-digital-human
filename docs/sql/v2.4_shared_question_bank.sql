-- 全科题库。可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE ai_tutor;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'question' AND column_name = 'author_teacher_id'
), 'SELECT 1',
   'ALTER TABLE question ADD COLUMN author_teacher_id BIGINT UNSIGNED NULL,
      ADD CONSTRAINT fk_question_author_teacher FOREIGN KEY (author_teacher_id) REFERENCES sys_user(id)');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'question' AND column_name = 'shared_origin_id'
), 'SELECT 1',
   'ALTER TABLE question ADD COLUMN shared_origin_id BIGINT UNSIGNED NULL,
      ADD UNIQUE KEY uk_question_course_origin (course_id, shared_origin_id),
      ADD CONSTRAINT fk_question_shared_origin FOREIGN KEY (shared_origin_id) REFERENCES question(id)');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'question' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE question MODIFY course_id BIGINT UNSIGNED NULL,
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL,
      ADD CONSTRAINT fk_question_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id),
      ADD UNIQUE KEY uk_question_custom_origin (custom_course_id, shared_origin_id),
      ADD CONSTRAINT ck_question_one_course CHECK ((course_id IS NULL) <> (custom_course_id IS NULL))');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

-- 历史教师录入题没有作者字段，使用原课程的任课教师。
UPDATE question q
JOIN course c ON c.id = q.course_id
SET q.author_teacher_id = c.teacher_id
WHERE q.source_type = 3 AND q.author_teacher_id IS NULL AND q.shared_origin_id IS NULL;

-- 下架不完整的选择题，保留已发布作业中的题目、答题和错题记录。
UPDATE question
SET status = 0
WHERE status = 1 AND is_deleted = 0 AND question_type IN (1, 2)
  AND (options IS NULL OR JSON_TYPE(options) NOT IN ('OBJECT', 'ARRAY') OR JSON_LENGTH(options) < 2);
