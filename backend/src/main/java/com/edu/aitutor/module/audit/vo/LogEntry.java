package com.edu.aitutor.module.audit.vo;

import java.util.List;

/**
 * 一条运行日志（日志头 + 其后的堆栈/补充行）。
 *
 * <p>之所以按条目返回而不是整块文本：前端可以按级别着色、折叠堆栈、单条复制，
 * 也不会出现堆栈被分页拦腰截断的问题。字段与 {@code logback-spring.xml} 的
 * pattern 一一对应，格式若调整必须同步 {@code LogEntryParser}。
 *
 * @param time     时间，格式 yyyy-MM-dd HH:mm:ss.SSS
 * @param level    TRACE / DEBUG / INFO / WARN / ERROR
 * @param thread   线程名
 * @param traceId  链路 ID，老日志或启动阶段可能为空
 * @param logger   日志组件名
 * @param message  日志正文
 * @param stack    该条目后续的非日志头行（异常堆栈、SQL、补充信息），可能为空
 */
public record LogEntry(
        String time,
        String level,
        String thread,
        String traceId,
        String logger,
        String message,
        List<String> stack) {

    /** 还原成一行行原始文本，供复制/下载使用 */
    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append(time)
                .append(" [").append(thread).append(']')
                .append(" [").append(traceId == null ? "" : traceId).append(']')
                .append(' ').append(level)
                .append(' ').append(logger)
                .append(" - ").append(message);
        if (stack != null) {
            for (String line : stack) {
                sb.append(System.lineSeparator()).append(line);
            }
        }
        return sb.toString();
    }
}
