package com.edu.aitutor.module.system.vo;

import java.util.List;

/**
 * 按 traceId + 日期定位运行日志的结果。
 *
 * <p>state 三种取值：
 * <ul>
 *   <li>FOUND     命中，file 为实际所在文件，lines 为完整日志条目</li>
 *   <li>NOT_FOUND 该日期文件存在，但没有该 traceId（被级别过滤或落在其他链路）</li>
 *   <li>EXPIRED   该日期的文件已不存在（超过保留期或触发总量上限被裁剪）</li>
 * </ul>
 */
public record LogLocateResult(
        String state,
        String file,
        String date,
        List<String> lines,
        String message) {

    public static LogLocateResult found(String file, String date, List<String> lines) {
        return new LogLocateResult("FOUND", file, date, lines, "已定位到 " + file);
    }

    public static LogLocateResult notFound(String date, String message) {
        return new LogLocateResult("NOT_FOUND", null, date, List.of(), message);
    }

    public static LogLocateResult expired(String date, String message) {
        return new LogLocateResult("EXPIRED", null, date, List.of(), message);
    }
}
