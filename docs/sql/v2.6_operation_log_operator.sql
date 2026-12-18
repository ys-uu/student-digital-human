-- ============================================================
-- v2.6 操作日志增加操作人账号（迁移脚本）
-- 依赖：须先执行 v2.0_log_management.sql（sys_operation_log 建表）
-- 说明：本脚本幂等，可重复执行
-- 目标库：ai_tutor（MySQL 3307）
--
-- 背景：sys_operation_log 原来只有 user_id，排查时得先查 sys_user 才知道是谁；
--       用户被删除后 user_id 变成悬挂引用，永久丢失「是谁操作的」。
--
-- 设计：user_id 保留为关联键，新增 operator_account 作可读标识，两者并存：
--       1) user_id 供程序关联与统计；
--       2) operator_account 存学号/工号，供人工排查，且用户行删除后仍可追溯；
--       3) 匿名接口（如账号激活）由业务方通过 OperationContext.putOperator 写入。
--
-- 内容：
--   1) sys_operation_log 增加 operator_account 列（位于 user_id 之后）；
--   2) 增加普通索引，支持按账号查询；
--   3) 导入后核对。
-- 备注：列允许 NULL，历史记录保持为空，页面以 “-” 展示，不做历史回填。
-- ============================================================
set names utf8mb4;
use `ai_tutor`;

-- ------------------------------------------------------------
-- 一、operator_account 列：不存在时添加
-- ------------------------------------------------------------
set @col_exists := (
  select count(*) from information_schema.columns
  where table_schema = database()
    and table_name = 'sys_operation_log'
    and column_name = 'operator_account');
set @ddl := if(
  @col_exists = 0,
  'alter table `sys_operation_log` add column `operator_account` varchar(64) null comment ''操作人账号（学号/工号），匿名接口由业务方写入'' after `user_id`',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 二、operator_account 索引：不存在时添加
-- ------------------------------------------------------------
set @idx_exists := (
  select count(*) from information_schema.statistics
  where table_schema = database()
    and table_name = 'sys_operation_log'
    and index_name = 'idx_operation_operator');
set @ddl := if(
  @idx_exists = 0,
  'alter table `sys_operation_log` add index `idx_operation_operator` (`operator_account`)',
  'select 1');
prepare s from @ddl;
execute s;
deallocate prepare s;

-- ------------------------------------------------------------
-- 三、导入后核对
-- ------------------------------------------------------------
select
  (select count(*) from information_schema.columns
     where table_schema = database() and table_name = 'sys_operation_log'
       and column_name = 'operator_account')
  as `operator_account_column`,
  (select count(*) from information_schema.statistics
     where table_schema = database() and table_name = 'sys_operation_log'
       and index_name = 'idx_operation_operator')
  as `operator_account_index`;
