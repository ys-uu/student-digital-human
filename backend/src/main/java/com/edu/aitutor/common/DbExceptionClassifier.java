package com.edu.aitutor.common;

import java.sql.SQLException;
import java.util.Locale;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;

/**
 * 数据库异常分类：把「数据问题」和「连接/配置问题」分开，避免一刀切成 1001。
 *
 * <p>依据 SQLState 前两位判断，见《异常处理与日志分级工作卡片》2.2 节：
 *
 * <ul>
 *   <li>{@code 23xxx} 完整性约束（唯一键/外键/非空/超长）→ 数据问题，WARN + 1001；</li>
 *   <li>{@code 08xxx} 连接失败/中断、{@code 42xxx} 语法或表不存在、{@code 28xxx} 认证失败
 *       → 基础设施/配置问题，ERROR + 9999；</li>
 *   <li>{@code 40001} 死锁/序列化冲突 → 可重试，重试耗尽后按 ERROR；</li>
 *   <li>拿不到 SQLState → {@link DbIssue#UNKNOWN}，由调用方按「宁可当故障」处理。</li>
 * </ul>
 *
 * <p>注意 Spring 常把驱动异常包成 {@code DataAccessResourceFailureException} 等外层类型，
 * 所以这里沿 cause 链找最内层的 {@link SQLException}，不能只看最外层类型。
 */
public final class DbExceptionClassifier {

    /** 数据库问题归类 */
    public enum DbIssue {
        /** 23xxx：完整性约束冲突，属于调用方数据问题 */
        DATA_INTEGRITY,
        /** 08xxx：连接失败或连接中断 */
        CONNECTION,
        /** 42xxx：SQL 语法错误、表/列不存在、权限不足 */
        SQL_CONFIG,
        /** 28xxx：认证失败（账号/密码/库权限） */
        AUTH,
        /** 40001：死锁、序列化冲突，可重试 */
        RETRYABLE,
        /** 拿不到 SQLState，无法判断 */
        UNKNOWN;

        /** 是否属于「环境坏了」：要 ERROR + 堆栈，返回 9999 */
        public boolean isInfrastructure() {
            return this == CONNECTION || this == SQL_CONFIG || this == AUTH || this == RETRYABLE;
        }
    }

    /** 完整性约束的具体冲突类型，决定给用户的提示语 */
    public enum Conflict {
        UNIQUE("数据已存在，请勿重复提交"),
        FOREIGN_KEY("关联的记录不存在或已被删除，请检查后重试"),
        NOT_NULL("必填内容不能为空，请检查后重试"),
        TOO_LONG("输入内容超长，请精简后重试"),
        OTHER("提交的数据不符合约束，请检查后重试");

        private final String hint;

        Conflict(String hint) {
            this.hint = hint;
        }

        public String hint() {
            return hint;
        }
    }

    private DbExceptionClassifier() {
    }

    /** 按 SQLState 归类；没有 SQLException 或没有 SQLState 时返回 {@link DbIssue#UNKNOWN} */
    public static DbIssue classify(Throwable throwable) {
        String state = sqlStateOf(throwable);
        if (state == null || state.isBlank()) {
            return DbIssue.UNKNOWN;
        }
        if (state.startsWith("23")) {
            return DbIssue.DATA_INTEGRITY;
        }
        if (state.startsWith("08")) {
            return DbIssue.CONNECTION;
        }
        if (state.startsWith("42")) {
            return DbIssue.SQL_CONFIG;
        }
        if (state.startsWith("28")) {
            return DbIssue.AUTH;
        }
        if ("40001".equals(state)) {
            return DbIssue.RETRYABLE;
        }
        return DbIssue.UNKNOWN;
    }

    /** 取最内层 SQLException 的 SQLState，用于日志字段；取不到返回 null */
    public static String sqlStateOf(Throwable throwable) {
        SQLException sql = findSqlException(throwable);
        return sql == null ? null : sql.getSQLState();
    }

    /**
     * 判断异常链里是否存在「数据库连接/配置」类故障，供兜底分支使用。
     *
     * <p>为什么必须看整条 cause 链：MyBatis 取不到连接时抛的是
     * {@code org.mybatis.spring.MyBatisSystemException}，真正的
     * {@code CannotGetJdbcConnectionException} 埋在 cause 里。只看最外层类型，
     * 这类故障就会被当成普通「系统异常」，日志里丢掉「数据库故障」这个归类。
     */
    public static boolean isDatabaseConfigFailure(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < 12; depth++) {
            if (current instanceof CannotGetJdbcConnectionException
                    || current instanceof DataAccessResourceFailureException
                    || current instanceof BadSqlGrammarException
                    || current instanceof ConcurrencyFailureException) {
                return true;
            }
            if (current instanceof SQLException sql) {
                String state = sql.getSQLState();
                if (state != null && isConfigFailureState(state)) {
                    return true;
                }
            }
            Throwable cause = current.getCause();
            if (cause == current) {
                break;
            }
            current = cause;
        }
        return false;
    }

    /** 08 连接、42 语法/表不存在、28 认证、40001 死锁，都算环境问题 */
    private static boolean isConfigFailureState(String state) {
        return state.startsWith("08")
                || state.startsWith("42")
                || state.startsWith("28")
                || "40001".equals(state);
    }

    /** 按驱动返回的约束详情判断是唯一键、外键、非空还是超长 */
    public static Conflict conflictOf(String detail) {
        if (detail == null || detail.isBlank()) {
            return Conflict.OTHER;
        }
        String text = detail.toLowerCase(Locale.ROOT);
        if (text.contains("duplicate entry") || text.contains("duplicate key")) {
            return Conflict.UNIQUE;
        }
        if (text.contains("foreign key")) {
            return Conflict.FOREIGN_KEY;
        }
        if (text.contains("cannot be null")
                || text.contains("doesn't have a default value")
                || text.contains("has no default value")) {
            return Conflict.NOT_NULL;
        }
        if (text.contains("data too long") || text.contains("out of range")) {
            return Conflict.TOO_LONG;
        }
        return Conflict.OTHER;
    }

    /** 沿 cause 链找最内层 SQLException，深度封顶避免循环引用 */
    private static SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        SQLException found = null;
        for (int depth = 0; current != null && depth < 12; depth++) {
            if (current instanceof SQLException sql) {
                found = sql;
            }
            Throwable cause = current.getCause();
            if (cause == current) {
                break;
            }
            current = cause;
        }
        return found;
    }
}
