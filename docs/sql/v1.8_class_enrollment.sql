-- MySQL 8.0. 在 ai_tutor.sql 和 RBAC 初始化后执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `class_join_request` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `class_id` BIGINT UNSIGNED NOT NULL,
  `student_id` BIGINT UNSIGNED NOT NULL,
  `status` VARCHAR(10) NOT NULL DEFAULT 'PENDING',
  `requested_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `reviewer_id` BIGINT UNSIGNED NULL,
  `reviewed_at` DATETIME NULL,
  PRIMARY KEY (`id`),
  KEY `idx_join_student_class` (`student_id`, `class_id`, `id`),
  KEY `idx_join_class_status` (`class_id`, `status`, `id`),
  CONSTRAINT `fk_join_class` FOREIGN KEY (`class_id`) REFERENCES `class_info` (`id`),
  CONSTRAINT `fk_join_student` FOREIGN KEY (`student_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_join_reviewer` FOREIGN KEY (`reviewer_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `chk_join_request_status` CHECK (`status` IN ('PENDING', 'APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
