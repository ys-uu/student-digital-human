-- ============================================================
-- v1.8 埋点 + 实时特征 + 用户画像 + 学习提醒（迁移脚本）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3306）
-- 内容：
--   1) track_event        埋点原始事件流水（已存在则跳过）
--   2) user_portrait_tag  用户画像标签（已存在则跳过）
--   3) notification.uk_biz 幂等唯一键（不存在时添加）
SET NAMES utf8mb4;
-- 备注：review_reminder / notification / knowledge_point / study_plan 已存在，无需重建
-- ============================================================
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `track_event` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`     BIGINT UNSIGNED NOT NULL                COMMENT '用户ID，取自 JWT，不信任前端传值',
  `event_type`  VARCHAR(20)     NOT NULL                COMMENT '事件类型：click/like/favorite/share/stay',
  `target_type` VARCHAR(30)     DEFAULT NULL            COMMENT '目标对象类型：course/homework/question',
  `target_id`   BIGINT UNSIGNED DEFAULT NULL            COMMENT '目标对象ID',
  `page_path`   VARCHAR(200)    DEFAULT NULL            COMMENT '页面路径',
  `stay_ms`     INT UNSIGNED    DEFAULT NULL            COMMENT '停留时长(ms)，仅 stay 事件使用',
  `client_ts`   BIGINT UNSIGNED DEFAULT NULL            COMMENT '客户端时间戳(ms)，用于校正上报延迟',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '服务端接收时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_time`   (`user_id`, `create_time`)   COMMENT '按用户查时间区间：实时特征/画像聚合',
  KEY `idx_type_time`   (`event_type`, `create_time`) COMMENT '按事件类型统计：活跃度分档',
  KEY `idx_target`      (`target_type`, `target_id`)  COMMENT '按目标对象统计：内容热度'
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci
  COMMENT = '埋点原始事件流水';

CREATE TABLE IF NOT EXISTS `user_portrait_tag` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`         BIGINT UNSIGNED NOT NULL                COMMENT '用户ID，唯一',
  `active_level`    VARCHAR(10)     NOT NULL DEFAULT 'LOW'  COMMENT '活跃档位：LOW/MID/HIGH',
  `pref_type`       VARCHAR(20)     NOT NULL DEFAULT 'viewer' COMMENT '偏好类型：like/favorite/share/viewer',
  `avg_stay_ms`     BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '近窗口平均停留时长(ms)',
  `total_events`    INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口总事件数',
  `click_count`     INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口点击数',
  `like_count`      INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口点赞数',
  `favorite_count`  INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口收藏数',
  `share_count`     INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '近窗口分享数',
  `stat_date`       DATE            NOT NULL                COMMENT '统计窗口截止日期（含当天前 N 天）',
  `window_days`     INT UNSIGNED    NOT NULL DEFAULT 7      COMMENT '聚合窗口天数',
  `update_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`),
  KEY `idx_active_level` (`active_level`) COMMENT '按活跃档位筛选用户',
  KEY `idx_stat_date` (`stat_date`)       COMMENT '按统计日期排查补算'
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci
  COMMENT = '用户画像标签（离线聚合结果）';

-- notification 幂等唯一键：仅当不存在且无重复数据时添加
SET @idx_exists := (SELECT COUNT(*) FROM information_schema.statistics
                    WHERE table_schema = DATABASE() AND table_name = 'notification' AND index_name = 'uk_biz');
SET @dup_count := (SELECT COUNT(*) FROM (SELECT biz_type, biz_id FROM notification WHERE biz_id IS NOT NULL GROUP BY biz_type, biz_id HAVING COUNT(*) > 1) t);
SET @ddl := IF(@idx_exists = 0 AND @dup_count = 0,
               'ALTER TABLE `notification` ADD UNIQUE KEY `uk_biz` (`biz_type`,`biz_id`)',
               'SELECT 1');
PREPARE s FROM @ddl;
EXECUTE s;
DEALLOCATE PREPARE s;
