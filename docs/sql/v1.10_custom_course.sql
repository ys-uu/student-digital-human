SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `teacher_custom_course` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `teacher_id` BIGINT UNSIGNED NOT NULL,
  `request_id` CHAR(36) NOT NULL,
  `source_catalog_id` BIGINT UNSIGNED DEFAULT NULL,
  `course_name` VARCHAR(100) NOT NULL,
  `subject_type` TINYINT UNSIGNED NOT NULL,
  `college` VARCHAR(100) DEFAULT NULL,
  `credit` DECIMAL(3,1) DEFAULT NULL,
  `intro` TEXT DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_custom_course_request` (`teacher_id`, `request_id`),
  KEY `idx_custom_course_source` (`source_catalog_id`),
  FOREIGN KEY (`teacher_id`) REFERENCES `sys_user` (`id`),
  FOREIGN KEY (`source_catalog_id`) REFERENCES `course_catalog` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
