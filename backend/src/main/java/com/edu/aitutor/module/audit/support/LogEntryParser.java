package com.edu.aitutor.module.audit.support;

import com.edu.aitutor.module.audit.vo.LogEntry;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 运行日志行解析：把一行日志头拆成结构化字段，非日志头行（堆栈、SQL）返回 null。
 *
 * <p><b>与 logback-spring.xml 强耦合</b>：正则对应
 * {@code %d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] [%X{traceId:--}] %-5level %logger{36} - %mask(%msg%n)}。
 * 调整 pattern 时必须同步修改这里，否则所有行都会被当成堆栈续行，
 * 表现为「日志查不到」而不是报错。运行期有格式自检（见 {@link LogFileScanner}）兜底。
 *
 * <p>另兼容一类历史脏数据：早期 pattern 把 {@code %n} 写在脱敏转换器外面，
 * 换行被当成普通文本输出，导致一条物理行里塞进多条日志。解析前用
 * {@link #splitEmbeddedLines(String)} 按字面量 {@code %n} 再切一次，老日志也能正常展示。
 */
public final class LogEntryParser {

    /** 历史上的错误换行字面量：pattern 里 %n 被当成普通文本写出 */
    private static final String BROKEN_NEWLINE = "%n";

    /** 日志头：时间 [线程] [traceId] 级别 正文 */
    public static final Pattern HEAD = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3}) \\[([^\\]]*)] \\[([^\\]]*)] "
                    + "(TRACE|DEBUG|INFO|WARN|ERROR) (.*)$");

    /** 日志组件与正文的分隔符，%logger{36} 与 %msg 之间固定为 " - " */
    private static final String LOGGER_SEPARATOR = " - ";

    public static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private static final int RANK_TRACE = 0;
    private static final int RANK_DEBUG = 1;
    private static final int RANK_INFO = 2;
    private static final int RANK_WARN = 3;
    private static final int RANK_ERROR = 4;

    private LogEntryParser() {
    }

    /**
     * 解析一行日志头；不是日志头（堆栈、SQL 续行、空行）时返回 null。
     */
    public static LogEntry parse(String line) {
        if (line == null || line.isEmpty()) {
            return null;
        }
        Matcher matcher = HEAD.matcher(line);
        if (!matcher.matches()) {
            return null;
        }
        String time = matcher.group(1);
        String thread = matcher.group(2);
        String traceId = matcher.group(3);
        String level = matcher.group(4);
        String rest = matcher.group(5);

        int sep = rest.indexOf(LOGGER_SEPARATOR);
        String logger;
        String message;
        if (sep > 0) {
            logger = rest.substring(0, sep).trim();
            message = rest.substring(sep + LOGGER_SEPARATOR.length());
        } else {
            logger = "";
            message = rest.trim();
        }
        return new LogEntry(time, level, thread, traceId, logger, message, List.of());
    }

    /** 把日志头与后续堆栈行组装成完整条目 */
    public static LogEntry withStack(LogEntry head, List<String> stack) {
        return new LogEntry(head.time(), head.level(), head.thread(), head.traceId(),
                head.logger(), head.message(), List.copyOf(stack));
    }

    /** 判断一行是否为日志头 */
    public static boolean isHead(String line) {
        return line != null && HEAD.matcher(line).find();
    }

    /**
     * 解析日志级别排序；未知或为空按 WARN 处理，
     * 与历史行为保持一致（宁可多显示，也不把可疑行当 INFO 过滤掉）。
     */
    public static int rankOf(String level) {
        if (level == null) {
            return RANK_WARN;
        }
        return switch (level.trim().toUpperCase(Locale.ROOT)) {
            case "TRACE" -> RANK_TRACE;
            case "DEBUG" -> RANK_DEBUG;
            case "INFO" -> RANK_INFO;
            case "ERROR" -> RANK_ERROR;
            default -> RANK_WARN;
        };
    }

    /** 解析日志时间；失败返回 null，由调用方决定跳过还是报错 */
    public static LocalDateTime parseTime(String time) {
        try {
            return LocalDateTime.parse(time, TIME_FORMAT);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** 把日志条目按时间区间过滤时使用 */
    public static boolean within(LogEntry entry, LocalDateTime from, LocalDateTime to) {
        if (from == null && to == null) {
            return true;
        }
        LocalDateTime at = parseTime(entry.time());
        if (at == null) {
            return true;
        }
        if (from != null && at.isBefore(from)) {
            return false;
        }
        return to == null || !at.isAfter(to);
    }

    /** 拼接用于关键字匹配的文本，避免在扫描循环里反复拼串 */
    public static String searchableText(LogEntry entry) {
        StringBuilder sb = new StringBuilder(entry.message() == null ? "" : entry.message());
        if (entry.logger() != null && !entry.logger().isEmpty()) {
            sb.append('\n').append(entry.logger());
        }
        if (entry.thread() != null) {
            sb.append('\n').append(entry.thread());
        }
        if (entry.traceId() != null && !entry.traceId().isEmpty()) {
            sb.append('\n').append(entry.traceId());
        }
        if (entry.stack() != null) {
            for (String line : entry.stack()) {
                sb.append('\n').append(line);
            }
        }
        return sb.toString();
    }

    /**
     * 把一条物理行按字面量 {@code %n} 拆成多行，兼容历史上换行写错的日志。
     * 正常行不含 {@code %n}，原样返回，不额外拷贝。
     */
    public static List<String> splitEmbeddedLines(String line) {
        if (line == null) {
            return List.of();
        }
        if (!line.contains(BROKEN_NEWLINE)) {
            return List.of(line);
        }
        List<String> parts = new ArrayList<>();
        int start = 0;
        int idx;
        while ((idx = line.indexOf(BROKEN_NEWLINE, start)) >= 0) {
            parts.add(line.substring(start, idx));
            start = idx + BROKEN_NEWLINE.length();
        }
        parts.add(line.substring(start));
        return parts;
    }

    /** 批量展开物理行：把含 {@code %n} 的行拆开，其余原样保留 */
    public static List<String> splitEmbeddedLines(List<String> lines) {
        List<String> expanded = new ArrayList<>(lines.size());
        for (String line : lines) {
            expanded.addAll(splitEmbeddedLines(line));
        }
        return expanded;
    }

    /** 批量解析一段行，按日志头聚合为条目 */
    public static List<LogEntry> parseEntries(List<String> lines) {
        List<LogEntry> entries = new ArrayList<>();
        LogEntry head = null;
        List<String> stack = new ArrayList<>();
        for (String line : splitEmbeddedLines(lines)) {
            LogEntry parsed = parse(line);
            if (parsed != null) {
                if (head != null) {
                    entries.add(withStack(head, stack));
                }
                head = parsed;
                stack = new ArrayList<>();
            } else if (head != null) {
                stack.add(line);
            }
        }
        if (head != null) {
            entries.add(withStack(head, stack));
        }
        return entries;
    }
}
