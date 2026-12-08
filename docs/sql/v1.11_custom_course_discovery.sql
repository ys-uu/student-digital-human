SET NAMES utf8mb4;
USE `ai_tutor`;

SET @custom_course_publication_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'teacher_custom_course' AND column_name = 'published_at'),
  'DO 0',
  'ALTER TABLE teacher_custom_course ADD COLUMN published_at DATETIME DEFAULT NULL, ADD KEY idx_custom_course_publication (published_at)'
);
PREPARE custom_course_publication_stmt FROM @custom_course_publication_ddl;
EXECUTE custom_course_publication_stmt;
DEALLOCATE PREPARE custom_course_publication_stmt;

CREATE TABLE IF NOT EXISTS `student_custom_course_action` (
  `student_id` BIGINT UNSIGNED NOT NULL,
  `course_id` BIGINT UNSIGNED NOT NULL,
  `reaction_type` VARCHAR(8) NOT NULL,
  `active` TINYINT(1) NOT NULL DEFAULT 0,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`student_id`, `course_id`, `reaction_type`),
  KEY `idx_custom_course_action_type` (`reaction_type`, `active`, `update_time`),
  KEY `idx_custom_course_action_course` (`course_id`),
  FOREIGN KEY (`student_id`) REFERENCES `sys_user` (`id`),
  FOREIGN KEY (`course_id`) REFERENCES `teacher_custom_course` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
