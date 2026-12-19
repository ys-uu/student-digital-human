-- 日志管理增量脚本（v2.0）
-- 依赖：须先执行 ai_tutor.sql 与 rbac.sql。
-- 内容：
--   1. sys_operation_log 操作日志表，追加型，不做修改与逻辑删除；
--   2. sys_permission 增加 system:log:list 权限码（教务凭 *:* 通配自动放行，无需单独授权）。
-- 约定：SQL 关键字小写；utf8mb4 / utf8mb4_general_ci；InnoDB；幂等可重复执行。
set names utf8mb4;
use `ai_tutor`;

-- ============================================================
-- 一、操作日志表
-- ============================================================
create table if not exists `sys_operation_log` (
  `id` bigint unsigned not null auto_increment comment '主键id',
  `title` varchar(64) not null comment '操作标题，如 新增用户',
  `business_type` tinyint unsigned not null default 5 comment '业务类型：1新增 2修改 3删除 4导出 5其他',
  `request_url` varchar(255) not null comment '请求地址',
  `request_method` varchar(10) not null comment 'HTTP 方法',
  `trace_id` varchar(64) null comment '链路ID，与响应头 X-Trace-Id 对齐',
  `request_param` text null comment '请求参数 JSON',
  `user_id` bigint unsigned null comment '操作人id，未登录场景为空',
  `ip` varchar(45) null comment '操作 IP',
  `status` tinyint unsigned not null default 1 comment '操作结果：0异常 1正常',
  `error_msg` text null comment '异常消息',
  `cost_time` bigint unsigned not null default 0 comment '接口耗时（毫秒）',
  `create_time` datetime not null default current_timestamp comment '操作时间',
  primary key (`id`),
  key `idx_user_id` (`user_id`),
  key `idx_create_time` (`create_time`),
  key `idx_business_type` (`business_type`),
  key `idx_operation_trace` (`trace_id`)
) engine=innodb default charset=utf8mb4 collate=utf8mb4_general_ci comment='操作日志表';

-- ============================================================
-- 二、日志查询权限码
-- ============================================================
insert ignore into `sys_permission`
  (`parent_id`, `perm_code`, `perm_name`, `perm_type`, `path`, `component`, `icon`)
values
  (0, 'system:log:list', '日志查询', 2, null, null, null);

-- ============================================================
-- 三、导入后核对
-- ============================================================
select 'sys_operation_log' as `table_name`, count(*) as `rows` from `sys_operation_log`
union all
select 'sys_permission', count(*) from `sys_permission`;
