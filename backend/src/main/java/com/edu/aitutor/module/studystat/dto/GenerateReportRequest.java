package com.edu.aitutor.module.studystat.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.LocalDate;

/**
 * 生成成长报告请求（API 文档 11.3）。
 * 一期仅支持周报（reportType=1）；period_start 自动归一到所在周的周一，
 * period_end 缺省为该周周日，填写时必须与 period_start 同周。
 */
public record GenerateReportRequest(
        @Min(1) @Max(2)
        Integer reportType,
        LocalDate periodStart,
        LocalDate periodEnd
) {
}
