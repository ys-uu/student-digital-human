-- ============================================================
-- v2.2 登录日志增加 trace_id（迁移脚本）
-- 依赖：须先执行 v2.0_log_management.sql（含 auth_login_log 建表）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3306）
-- 内容：
--   1) auth_login_log 增加 trace_id 列（位于 user_agent 之后）；
--   2) 增加 trace_id 普通索引，支持按链路精确查询；
--   3) 导入后核对。
-- 备注：列允许 NULL，历史记录保持为空，页面以 “—” 展示，不做历史回填。
--       写入点唯一：AuthServiceImpl.recordLog(...)，取当前请求的 TraceContext.get()。
-- ============================================================
set names utf8mb4;
use `ai_tutor`;

-- ------------------------------------------------------------
-- 一、trace_id 列：不存在时添加
-- ------------------------------------------------------------
set @col_exists := (
  select count(*) from information_schema.columns
  where table_schema = database()
    and table_name = 'auth_login_log'
    and column_name = 'trace_id');
set @ddl := if(
  @col_exists = 0,
  'alter table `auth_login_log` add column `trace_id` varchar(64) null comment ''链路ID'' after `user_agent`',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 二、trace_id 索引：不存在时添加
-- ------------------------------------------------------------
set @idx_exists := (
  select count(*) from information_schema.statistics
  where table_schema = database()
    and table_name = 'auth_login_log'
    and index_name = 'idx_login_trace');
set @ddl := if(
  @idx_exists = 0,
  'alter table `auth_login_log` add index `idx_login_trace` (`trace_id`)',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 三、导入后核对
-- ------------------------------------------------------------
select
  (select count(*) from information_schema.columns
     where table_schema = database() and table_name = 'auth_login_log' and column_name = 'trace_id')
  as `trace_id_column`,
  (select count(*) from information_schema.statistics
     where table_schema = database() and table_name = 'auth_login_log' and index_name = 'idx_login_trace')
  as `trace_id_index`;
