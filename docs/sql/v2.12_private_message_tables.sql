-- ===========================================================================
-- 私信功能表结构补齐（B 组 FR-01 师生私信）
--
-- 背景：private_message 与 message_id_seq 早期是手工建在生产库里的，
--       脚本库里一直没有对应的建表语句。换机器部署（答辩环境）时
--       这两个表不会被创建，师生私信会直接报「表不存在」。
--
-- 本脚本把它们正式纳入版本管理，可重复执行。
-- ===========================================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ---------------------------------------------------------------------------
-- 1) 私信消息表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `private_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '消息ID，主键，兼作游标分页的游标',
  `conversation_id` bigint unsigned NOT NULL COMMENT '关联 private_conversation.id',
  `seq` bigint unsigned NOT NULL COMMENT '会话内单调递增序号，由 Redis INCR 发号，从 1 开始连续',
  `sender_id` bigint unsigned NOT NULL COMMENT '发送者 user_id',
  `receiver_id` bigint unsigned NOT NULL COMMENT '接收者 user_id（冗余，便于补拉）',
  `content` text COLLATE utf8mb4_general_ci NOT NULL COMMENT '消息文本内容',
  `msg_type` tinyint unsigned NOT NULL DEFAULT '1' COMMENT '消息类型：1 文本，2 图片，3 文件',
  `media_url` varchar(255) COLLATE utf8mb4_general_ci DEFAULT NULL COMMENT '图片/文件 URL（msg_type != 1 时使用）',
  `client_msg_id` varchar(64) COLLATE utf8mb4_general_ci NOT NULL COMMENT '客户端生成的幂等ID（UUID）',
  `delivered_at` datetime DEFAULT NULL COMMENT '送达时间（在线推送成功时回写）',
  `read_at` datetime DEFAULT NULL COMMENT '已读时间',
  `recall_status` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '撤回状态：0 正常，1 已撤回（预留）',
  `report_status` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '举报状态：0 无，1 已举报（预留）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录生成时间（仅追加，不修改）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_client` (`sender_id`,`client_msg_id`),
  UNIQUE KEY `uk_conv_seq` (`conversation_id`,`seq`),
  KEY `idx_conv_id` (`conversation_id`,`id`),
  KEY `idx_receiver_unread` (`receiver_id`,`read_at`),
  KEY `idx_sender_id` (`sender_id`),
  KEY `idx_conv_seq` (`conversation_id`,`seq`),
  CONSTRAINT `fk_private_message_conversation` FOREIGN KEY (`conversation_id`) REFERENCES `private_conversation` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_private_message_receiver` FOREIGN KEY (`receiver_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_private_message_sender` FOREIGN KEY (`sender_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_seq_positive` CHECK ((`seq` >= 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='私信消息表';

-- ---------------------------------------------------------------------------
-- 2) 全局消息ID序列（供 MongoDB 消息主键使用）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `message_id_seq` (
  `id` tinyint unsigned NOT NULL COMMENT '固定为 1，保证单行',
  `current_id` bigint unsigned NOT NULL DEFAULT '0' COMMENT '已分配到的最大消息ID',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='全局消息ID序列（供 MongoDB 消息主键使用）';

-- 初始化单行（重复执行不会产生第二行）
INSERT IGNORE INTO `message_id_seq` (`id`, `current_id`) VALUES (1, 0);