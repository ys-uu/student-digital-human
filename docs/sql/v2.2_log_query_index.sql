-- ============================================================
-- v2.2 日志审计查询索引
-- 目的：支撑「某天、某人、某结果」的审计查询与 traceId 精确定位。
-- 适用：MySQL 8.0，库名 ai_tutor。
-- 幂等：MySQL 不支持 ADD INDEX IF NOT EXISTS，这里用 information_schema
--       判断后动态拼 ALTER，重复执行不会报 Duplicate key name。
-- ============================================================
SET NAMES utf8mb4;
USE `ai_tutor`;

-- ---------- sys_operation_log ----------
SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_create_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_create_time (create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_user_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_user_time (user_id, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_status_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_status_time (status, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_business_time'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_business_time (business_type, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'sys_operation_log' AND index_name = 'idx_oplog_trace'),
  'SELECT 1', 'ALTER TABLE sys_operation_log ADD INDEX idx_oplog_trace (trace_id)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

-- ---------- auth_login_log ----------
SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'auth_login_log' AND index_name = 'idx_login_create_time'),
  'SELECT 1', 'ALTER TABLE auth_login_log ADD INDEX idx_login_create_time (create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'auth_login_log' AND index_name = 'idx_login_ip_time'),
  'SELECT 1', 'ALTER TABLE auth_login_log ADD INDEX idx_login_ip_time (ip, create_time)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;

SET @ddl = IF(EXISTS (SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'auth_login_log' AND index_name = 'idx_login_trace'),
  'SELECT 1', 'ALTER TABLE auth_login_log ADD INDEX idx_login_trace (trace_id)');
PREPARE s FROM @ddl; EXECUTE s; DEALLOCATE PREPARE s;