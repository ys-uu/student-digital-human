-- ============================================================
-- v2.2 日志审计查询索引
-- 目的：支撑「某天、某人、某结果」的审计查询与 traceId 精确定位。
-- 适用：MySQL 8.0，库名 ai_tutor。
-- 说明：MySQL 不支持 ADD INDEX IF NOT EXISTS，本脚本只执行一次；
--       重复执行会报 Duplicate key name，可忽略。
-- ============================================================

-- 操作日志：时间范围是最高频条件，其次按操作人/结果收窄
ALTER TABLE sys_operation_log
    ADD INDEX idx_oplog_create_time (create_time),
    ADD INDEX idx_oplog_user_time (user_id, create_time),
    ADD INDEX idx_oplog_status_time (status, create_time),
    ADD INDEX idx_oplog_business_time (business_type, create_time),
    ADD INDEX idx_oplog_trace (trace_id);

-- 登录日志：按时间、IP、traceId 排查撞库与异常登录
ALTER TABLE auth_login_log
    ADD INDEX idx_login_create_time (create_time),
    ADD INDEX idx_login_ip_time (ip, create_time),
    ADD INDEX idx_login_trace (trace_id);
