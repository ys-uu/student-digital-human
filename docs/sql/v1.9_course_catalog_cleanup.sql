-- MySQL 8.0. 新版应用已完成课程读写验证后执行。可重复执行。
SET NAMES utf8mb4;
USE `ai_tutor`;

DROP PROCEDURE IF EXISTS `cleanup_course_catalog`;
DELIMITER $$
CREATE PROCEDURE `cleanup_course_catalog`()
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'course' AND column_name = 'course_code') THEN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'course'
                     AND column_name = 'catalog_id' AND is_nullable = 'NO') THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Run course catalog expansion first';
    END IF;

    ALTER TABLE `course`
      DROP INDEX `uk_course_code`, DROP INDEX `idx_course_name`,
      DROP COLUMN `course_code`, DROP COLUMN `course_name`, DROP COLUMN `college`, DROP COLUMN `credit`,
      DROP COLUMN `course_category`, DROP COLUMN `subject_type`, DROP COLUMN `cover_url`, DROP COLUMN `intro`,
      COMMENT = '开课记录表';
  END IF;
END$$
DELIMITER ;
CALL `cleanup_course_catalog`();
DROP PROCEDURE `cleanup_course_catalog`;
