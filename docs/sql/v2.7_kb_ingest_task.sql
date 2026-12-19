-- =============================================================
-- v2.7 知识库文档入库任务表（成员 E：知识库管理与资料入库）
-- 依据：《知识库与资料入库开发文档(成员E)》2.7 节、接口文档 4.9 / 17.4.2
-- 说明：
--   1) 接口文档 4.9 的异步任务进度查询 status 口径：0 待处理，1 处理中，2 成功，3 失败；
--   2) task_no 是返回给前端的 task_id（字符串），主键 id 仅内部使用；
--   3) 与成员 D 的 growth_report_task 分表维护，口径一致、互不冲突；
--   4) 需要先执行 docs/sql/ai_tutor.sql 与 v1.3_rag_increment.sql（knowledge_base /
--      knowledge_document / knowledge_chunk 就绪）。
-- 执行：mysql -uroot -p123456 --default-character-set=utf8mb4 < v2.7_kb_ingest_task.sql
-- =============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

CREATE TABLE IF NOT EXISTS `kb_ingest_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '任务ID，主键',
  `task_no` VARCHAR(32) NOT NULL COMMENT '任务编号（返回给前端的 task_id）',
  `document_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 knowledge_document.id',
  `kb_id` BIGINT UNSIGNED NOT NULL COMMENT '关联 knowledge_base.id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '触发人 sys_user.id（任务归属校验）',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 待处理，1 处理中，2 成功，3 失败',
  `progress` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '进度百分比 0~100',
  `msg` VARCHAR(255) NULL DEFAULT NULL COMMENT '进度说明 / 失败原因',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '任务最近更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_document_id` (`document_id`),
  KEY `idx_kb_id` (`kb_id`),
  KEY `idx_user_id` (`user_id`),
  CONSTRAINT `fk_kb_ingest_task_document_id` FOREIGN KEY (`document_id`) REFERENCES `knowledge_document` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_kb_ingest_task_kb_id` FOREIGN KEY (`kb_id`) REFERENCES `knowledge_base` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_kb_ingest_task_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识库文档入库任务表';
