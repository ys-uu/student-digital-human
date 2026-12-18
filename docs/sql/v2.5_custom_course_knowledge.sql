-- 自建课知识点维护（14.5 / 14.6）：章节与知识点支持绑定自建课。可在已有 ai_tutor 数据库重复执行。
SET NAMES utf8mb4;
USE ai_tutor;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'chapter' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE chapter MODIFY course_id BIGINT UNSIGNED NULL,
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER course_id,
      ADD UNIQUE KEY uk_chapter_custom_course (custom_course_id, chapter_no),
      ADD CONSTRAINT fk_chapter_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id),
      ADD CONSTRAINT ck_chapter_one_course CHECK ((course_id IS NULL) <> (custom_course_id IS NULL))');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;

SET @ddl = IF(EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'knowledge_point' AND column_name = 'custom_course_id'
), 'SELECT 1',
   'ALTER TABLE knowledge_point MODIFY course_id BIGINT UNSIGNED NULL,
      ADD COLUMN custom_course_id BIGINT UNSIGNED NULL AFTER course_id,
      ADD KEY idx_kp_custom_course_id (custom_course_id),
      ADD CONSTRAINT fk_knowledge_point_custom_course FOREIGN KEY (custom_course_id) REFERENCES teacher_custom_course(id),
      ADD CONSTRAINT ck_knowledge_point_one_course CHECK ((course_id IS NULL) <> (custom_course_id IS NULL))');
PREPARE statement_handle FROM @ddl;
EXECUTE statement_handle;
DEALLOCATE PREPARE statement_handle;
