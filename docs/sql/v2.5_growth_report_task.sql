-- =============================================================
-- v2.5 成长报告生成任务表（成员D：学情统计与报告）
-- 依据：《学情统计口径基线(成员D)》5.4 节
-- 说明：
--   1) growth_report 只有唯一键 uk_user_period，没有生成过程状态，
--      前端提交生成后无法感知“计算中/成功/失败”，故补本表。
--   2) status 对齐接口文档 4.9 节：0 待处理，1 处理中，2 成功，3 失败。
--   3) task_no 是返回给前端的 task_id（字符串），主键 id 仅内部使用。
-- =============================================================
CREATE TABLE IF NOT EXISTS `growth_report_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '任务ID，主键',
  `task_no` VARCHAR(32) NOT NULL COMMENT '任务编号（UUID 简写），返回给前端的 task_id',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '学生 user_id',
  `report_type` TINYINT UNSIGNED NOT NULL COMMENT '报告类型：1 周报，2 月报',
  `period_start` DATE NOT NULL COMMENT '统计周期开始日期',
  `period_end` DATE NOT NULL COMMENT '统计周期结束日期',
  `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0 待处理，1 处理中，2 成功，3 失败',
  `report_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '成功后关联 growth_report.id',
  `error_msg` VARCHAR(500) NULL DEFAULT NULL COMMENT '失败原因（仅失败时写入）',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '任务创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '任务最近更新时间',
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_growth_report_task_user_id` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_user_status` (`user_id`, `status`),
  KEY `idx_report_id` (`report_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='成长报告生成任务表';
