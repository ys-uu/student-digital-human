package com.edu.aitutor.module.studystat.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 成长报告响应视图（API 文档第 11 章）。
 * JSON 字段（radarData / weakSubjects / trendData）在 service 层已解析为对象再返回。
 */
public final class GrowthReportViews {

    private GrowthReportViews() {
    }

    /** 11.3 生成报告返回：报告已存在时 reportId 直接返回；否则只返回 taskId 供轮询 */
    public record GenerateResult(
            Long reportId,
            String taskId
    ) {
    }

    /** 生成进度（对齐 API 文档 4.9 的 status：0 待处理 1 处理中 2 成功 3 失败） */
    public record TaskProgress(
            Integer status,
            Integer progress,
            String msg,
            Long reportId
    ) {
    }

    /** 11.1 报告列表行 */
    public record ReportItem(
            Long id,
            Integer reportType,
            LocalDate periodStart,
            LocalDate periodEnd,
            Integer totalMinutes,
            LocalDateTime createTime
    ) {
    }

    /** 11.2 报告详情 */
    public record ReportDetail(
            Long id,
            Integer reportType,
            LocalDate periodStart,
            LocalDate periodEnd,
            Integer totalMinutes,
            Object radarData,
            Object weakSubjects,
            Object trendData,
            String diagnosis,
            String suggestions,
            Integer generateType,
            LocalDateTime createTime
    ) {
    }
}
