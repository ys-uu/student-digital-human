-- MySQL 8.0. 停止旧版写入后执行，再启动新版应用。
-- 可重复执行。保留 course.id 和历史关联，旧列允许为空以便新版写入。
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `course_catalog` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '课程主档ID，主键',
  `course_code` VARCHAR(32) NOT NULL COMMENT '课程编码，唯一',
  `course_name` VARCHAR(100) NOT NULL COMMENT '课程名称',
  `college` VARCHAR(100) NULL DEFAULT NULL COMMENT '开课学院',
  `credit` DECIMAL(3,1) NULL DEFAULT NULL COMMENT '学分',
  `course_category` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '课程类别：1 公共课，2 专业课，3 选修课',
  `subject_type` TINYINT UNSIGNED NULL DEFAULT 6 COMMENT '学科门类：1 理工，2 文史，3 经管，4 艺术，5 教育，6 其他',
  `cover_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '课程封面 URL',
  `intro` TEXT NULL DEFAULT NULL COMMENT '课程简介',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '主档状态：0 停用，1 正常',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '记录最近更新时间',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0 未删除，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_course_code` (`course_code`),
  KEY `idx_course_name` (`course_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='课程主档表';

DROP PROCEDURE IF EXISTS `expand_course_catalog`;
DELIMITER $$
CREATE PROCEDURE `expand_course_catalog`()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = 'course' AND column_name = 'catalog_id') THEN
    ALTER TABLE `course`
      ADD COLUMN `catalog_id` BIGINT UNSIGNED NULL COMMENT '课程主档 course_catalog.id' AFTER `id`,
      ADD COLUMN `academic_term` VARCHAR(32) NULL DEFAULT NULL COMMENT '开课学期，历史记录可为空' AFTER `catalog_id`;
  END IF;

  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'course' AND column_name = 'course_code') THEN
    INSERT INTO `course_catalog` (`course_code`, `course_name`, `college`, `credit`, `course_category`,
                                  `subject_type`, `cover_url`, `intro`, `create_time`, `update_time`, `is_deleted`)
    SELECT c.`course_code`, c.`course_name`, c.`college`, c.`credit`, c.`course_category`,
           c.`subject_type`, c.`cover_url`, c.`intro`, c.`create_time`, c.`update_time`, c.`is_deleted`
    FROM `course` c
    LEFT JOIN `course_catalog` cc ON cc.`course_code` = c.`course_code`
    WHERE c.`catalog_id` IS NULL AND cc.`id` IS NULL;

    UPDATE `course` c JOIN `course_catalog` cc ON cc.`course_code` = c.`course_code`
    SET c.`catalog_id` = cc.`id`, c.`update_time` = c.`update_time`
    WHERE c.`catalog_id` IS NULL;

    IF EXISTS (SELECT 1 FROM `course` WHERE `catalog_id` IS NULL) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Course catalog backfill is incomplete';
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'course'
                 AND column_name = 'course_code' AND is_nullable = 'NO') THEN
      ALTER TABLE `course`
        MODIFY COLUMN `catalog_id` BIGINT UNSIGNED NOT NULL COMMENT '课程主档 course_catalog.id',
        MODIFY COLUMN `course_code` VARCHAR(32) NULL DEFAULT NULL COMMENT '旧课程编码，待清理',
        MODIFY COLUMN `course_name` VARCHAR(100) NULL DEFAULT NULL COMMENT '旧课程名称，待清理',
        ADD KEY `idx_course_catalog_id` (`catalog_id`),
        ADD CONSTRAINT `fk_course_catalog_id` FOREIGN KEY (`catalog_id`) REFERENCES `course_catalog` (`id`)
          ON DELETE RESTRICT ON UPDATE RESTRICT;
    END IF;
  END IF;
END$$
DELIMITER ;
CALL `expand_course_catalog`();
DROP PROCEDURE `expand_course_catalog`;
