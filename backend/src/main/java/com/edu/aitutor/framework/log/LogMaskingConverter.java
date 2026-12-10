package com.edu.aitutor.framework.log;

import ch.qos.logback.core.pattern.CompositeConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志输出侧脱敏 converter：在 pattern 里用 {@code %mask(%msg)} 包裹正文，
 * 对手机号、身份证、密码/token 类字段做兜底替换。
 *
 * <p>定位是「最后一道防线」，不替代业务代码里的 {@code LogMask}：
 * 业务侧负责语义级脱敏（哪些字段该遮），这里只按通用正则兜底，
 * 防止有人忘记调用 LogMask 就把敏感信息写进日志。
 *
 * <p>只处理日志正文（%msg），不处理 throwable 堆栈；
 * 堆栈里的敏感信息仍需在业务代码里避免。
 */
public class LogMaskingConverter extends CompositeConverter<ILoggingEvent> {

    /** 手机号：11 位，前后不能是数字，避免从长数字串里截出 11 位 */
    private static final Pattern PHONE =
            Pattern.compile("(?<![0-9])(1[3-9][0-9]{9})(?![0-9])");

    /** 身份证：17 位数字 + 1 位数字或 X，前后不能是数字 */
    private static final Pattern ID_CARD =
            Pattern.compile("(?<![0-9])([0-9]{17}[0-9Xx])(?![0-9])");

    /**
     * 密码/token 类键值对：兼容 JSON（"password":"abc"，键名后有闭合引号）和文本（token=abc）。
     * 第二组包含可选的键闭合引号、分隔符与可选的左引号，第四组是可选的右引号，保证替换后引号配对。
     */
    private static final Pattern SECRET = Pattern.compile(
            "(?i)(password|passwd|pwd|token|secret|authorization|accessKey|secretKey)"
                    + "(\"?\\s*[=:]\\s*\"?)[^\\s,;&\"']+(\"?)");

    /** 脱敏逻辑独立成静态方法，便于直接单测 */
    public static String mask(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String value = replaceSecret(input);
        value = replacePhone(value);
        value = replaceIdCard(value);
        return value;
    }

    @Override
    protected String transform(ILoggingEvent event, String in) {
        return mask(in);
    }

    private static String replaceSecret(String input) {
        Matcher matcher = SECRET.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String replacement = matcher.group(1) + matcher.group(2) + "***" + matcher.group(3);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String replacePhone(String input) {
        Matcher matcher = PHONE.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String phone = matcher.group(1);
            String replacement = phone.substring(0, 3) + "****" + phone.substring(7);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String replaceIdCard(String input) {
        Matcher matcher = ID_CARD.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String id = matcher.group(1);
            // 18 位：前 6 位 + 8 个星 + 后 4 位
            String replacement = id.substring(0, 6) + "********" + id.substring(14);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
