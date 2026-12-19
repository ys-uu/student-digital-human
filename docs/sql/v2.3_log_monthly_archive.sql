-- =====================================================================
-- v2.3 审计日志按月归档
--
-- 背景：sys_operation_log / auth_login_log 只增不删，长期运行后单表膨胀，
-- 拖慢分页查询并占用空间。归档表与主表结构一致，把超过保留期的行
-- 分批搬到 *_archive 表，主表保持小而快；归档表只做低频追溯查询。
--
-- 执行方式：用 mysql 客户端执行本脚本（存储过程依赖 DELIMITER 语法）。
-- 归档动作需人工或运维定时调用，不默认自动执行，避免误删审计数据。
-- =====================================================================

-- 归档表：结构与主表完全一致（含索引），重复执行不报错
CREATE TABLE IF NOT EXISTS sys_operation_log_archive LIKE sys_operation_log;
CREATE TABLE IF NOT EXISTS auth_login_log_archive LIKE auth_login_log;

DELIMITER $$

-- 操作日志归档：把 create_time 早于 cutoff 的行分批搬迁
DROP PROCEDURE IF EXISTS archive_sys_operation_logs$$
CREATE PROCEDURE archive_sys_operation_logs(IN cutoff DATETIME)
BEGIN
    DECLARE rows_deleted INT DEFAULT 1;

    WHILE rows_deleted > 0 DO
        -- 先插入归档表；INSERT IGNORE 保证重复执行时主键冲突不报错
        INSERT IGNORE INTO sys_operation_log_archive
        SELECT *
        FROM sys_operation_log
        WHERE create_time < cutoff
        LIMIT 1000;

        -- 再删除主表同批数据，每批 1000 行，避免大事务长时间锁表
        DELETE FROM sys_operation_log
        WHERE create_time < cutoff
        LIMIT 1000;

        SET rows_deleted = ROW_COUNT();
    END WHILE;
END$$

-- 登录日志归档，逻辑同上
DROP PROCEDURE IF EXISTS archive_auth_login_logs$$
CREATE PROCEDURE archive_auth_login_logs(IN cutoff DATETIME)
BEGIN
    DECLARE rows_deleted INT DEFAULT 1;

    WHILE rows_deleted > 0 DO
        INSERT IGNORE INTO auth_login_log_archive
        SELECT *
        FROM auth_login_log
        WHERE create_time < cutoff
        LIMIT 1000;

        DELETE FROM auth_login_log
        WHERE create_time < cutoff
        LIMIT 1000;

        SET rows_deleted = ROW_COUNT();
    END WHILE;
END$$

DELIMITER ;

-- =====================================================================
-- 手动调用示例：归档 6 个月前的数据（保留窗口可按团队策略调整）
-- =====================================================================
-- CALL archive_sys_operation_logs(DATE_SUB(CURDATE(), INTERVAL 6 MONTH));
-- CALL archive_auth_login_logs(DATE_SUB(CURDATE(), INTERVAL 6 MONTH));

-- =====================================================================
-- 可选：MySQL 事件调度，每月 1 号凌晨自动归档 6 个月前数据。
-- 启用前提：SET GLOBAL event_scheduler = ON;
-- =====================================================================
-- CREATE EVENT IF NOT EXISTS evt_monthly_archive_operation
--     ON SCHEDULE EVERY 1 MONTH STARTS DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 1 MONTH), '%Y-%m-01 02:00:00')
--     DO CALL archive_sys_operation_logs(DATE_SUB(NOW(), INTERVAL 6 MONTH));
--
-- CREATE EVENT IF NOT EXISTS evt_monthly_archive_login
--     ON SCHEDULE EVERY 1 MONTH STARTS DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 1 MONTH), '%Y-%m-01 02:00:00')
--     DO CALL archive_auth_login_logs(DATE_SUB(NOW(), INTERVAL 6 MONTH));

-- 归档后查询示例（直接查归档表，或 UNION 两表）
-- SELECT * FROM sys_operation_log_archive WHERE trace_id = 'xxxx';
