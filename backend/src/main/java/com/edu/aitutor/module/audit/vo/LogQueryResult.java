package com.edu.aitutor.module.audit.vo;

import java.util.List;

/**
 * 运行日志查询结果，带「检索完整性」信息。
 *
 * <p>只返回日志条目而不说明扫描范围，会让人把「没扫到」误判成「没有」。
 * 因此每个文件是否真的被扫描、命中多少、是否有结果被截断，都一并返回，
 * 前端据此如实提示。
 *
 * @param entries      命中的日志条目，按时间升序；分页时是本页窗口
 * @param totalMatched 本次扫描范围内命中的总条数（不受 limit 限制）
 * @param offset       本次结果相对最新一条的偏移，用于「加载更早」
 * @param limit        请求的返回条数上限
 * @param truncated    true 表示还有更早的命中未返回
 * @param files        本次涉及的日志文件及扫描情况
 * @param skippedFiles 因超限未扫描的文件数
 * @param notes        给用户看的说明（仅扫尾部、跳过超大文件、格式不匹配等）
 */
public record LogQueryResult(
        List<LogEntry> entries,
        long totalMatched,
        int offset,
        int limit,
        boolean truncated,
        List<LogFileScan> files,
        int skippedFiles,
        List<String> notes) {

    /**
     * 单个日志文件的扫描情况。
     *
     * @param name    文件名
     * @param size    字节数，读取失败为 -1
     * @param scanned 是否真正扫描过
     * @param matched 该文件命中条数
     * @param reason  未扫描或异常时的原因
     */
    public record LogFileScan(
            String name,
            long size,
            boolean scanned,
            long matched,
            String reason) {
    }

    public static LogQueryResult empty(int offset, int limit, List<String> notes) {
        return new LogQueryResult(List.of(), 0, offset, limit, false, List.of(), 0, notes);
    }
}
