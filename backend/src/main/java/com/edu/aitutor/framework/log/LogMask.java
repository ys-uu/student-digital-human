package com.edu.aitutor.framework.log;

/**
 * 日志脱敏工具：日志里要出现手机号、身份证、邮箱、姓名、令牌时，先过这里。
 *
 * <p>原则：只保留排障必需的最小信息。宁可少打，不可泄漏。
 */
public final class LogMask {

    private LogMask() {
    }

    /** 手机号：138****8000；非 11 位原样返回 */
    public static String phone(String value) {
        if (value == null || value.length() != 11) {
            return value;
        }
        return value.substring(0, 3) + "****" + value.substring(7);
    }

    /** 身份证：110101********1234；非 18 位原样返回 */
    public static String idCard(String value) {
        if (value == null || value.length() != 18) {
            return value;
        }
        return value.substring(0, 6) + "********" + value.substring(14);
    }

    /** 邮箱：a***@example.com */
    public static String email(String value) {
        if (value == null) {
            return null;
        }
        int at = value.indexOf('@');
        if (at <= 0) {
            return value;
        }
        return value.charAt(0) + "***" + value.substring(at);
    }

    /** 姓名：张**；空值原样返回 */
    public static String name(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        return value.charAt(0) + "**";
    }

    /** 令牌：只留前 6 位，其余打码 */
    public static String token(String value) {
        if (value == null) {
            return null;
        }
        if (value.length() <= 6) {
            return "***";
        }
        return value.substring(0, 6) + "***";
    }

    /** 兜底截断：避免把整段报文写进日志 */
    public static String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...(" + value.length() + ")";
    }
}
