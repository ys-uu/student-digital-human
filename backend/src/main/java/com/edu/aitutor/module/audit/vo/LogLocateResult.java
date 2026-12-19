package com.edu.aitutor.module.audit.vo;

import java.util.List;

/**
 * 按 traceId + 日期定位运行日志的结果。
 *
 * <p>state 取值：
 * <ul>
 *   <li>FOUND     命中，file 为实际所在文件，lines 为完整日志条目</li>
 *   <li>NOT_FOUND 该日期文件已扫描，但没有该 traceId（被级别过滤或落在其他链路）</li>
 *   <li>EXPIRED   该日期的文件已不存在（超过保留期或触发总量上限被裁剪）</li>
 *   <li>UNSCANNED 文件存在但超过单个文件扫描上限，本次没有真正检索</li>
 * </ul>
 *
 * <p>searchedFiles / skippedFiles / truncated 用于区分「真的没有」和「没查完」，
 * 前端需要如实展示，不能把未扫描说成未命中。
 *
 * @param searchedFiles 实际扫描过的文件名
 * @param skippedFiles  因超限未扫描的文件数
 * @param truncated     命中行数超过返回上限，只保留了最近的一部分
 */
public record LogLocateResult(
        String state,
        String file,
        String date,
        List<String> lines,
        String message,
        List<String> searchedFiles,
        int skippedFiles,
        boolean truncated) {

    public static LogLocateResult found(String file, String date, List<String> lines,
                                        List<String> searchedFiles, boolean truncated) {
        String message = "已定位到 " + file;
        if (truncated) {
            message += "（命中行数超过上限，仅显示最近 200 行）";
        }
        return new LogLocateResult("FOUND", file, date, lines, message, searchedFiles, 0, truncated);
    }

    public static LogLocateResult notFound(String date, String message, List<String> searchedFiles) {
        return new LogLocateResult("NOT_FOUND", null, date, List.of(), message, searchedFiles, 0, false);
    }

    public static LogLocateResult expired(String date, String message) {
        return new LogLocateResult("EXPIRED", null, date, List.of(), message, List.of(), 0, false);
    }

    public static LogLocateResult unscanned(String date, String message, int skippedFiles) {
        return new LogLocateResult("UNSCANNED", null, date, List.of(), message, List.of(), skippedFiles, false);
    }
}
