package com.edu.aitutor.module.studystat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studystat.dto.GenerateReportRequest;
import com.edu.aitutor.module.studystat.service.GrowthReportService;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.GenerateResult;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.ReportDetail;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.ReportItem;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.TaskProgress;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 成长报告（API 文档 11.1 列表 / 11.2 详情 / 11.3 生成 + 4.9 任务进度）。
 */
@RestController
@RequestMapping("/api/v1")
public class GrowthReportController {

    private static final String STUDENT = "@ss.hasRole('student')";

    private final GrowthReportService service;

    public GrowthReportController(GrowthReportService service) {
        this.service = service;
    }

    /** 11.1 报告列表 */
    @GetMapping("/growth-reports")
    @PreAuthorize(STUDENT)
    public Result<List<ReportItem>> list(
            @RequestParam(name = "report_type", required = false) @Min(1) @Max(2) Integer reportType) {
        return Result.success(service.list(SecurityUtils.currentUserId(), reportType));
    }

    /** 11.2 报告详情（学生只能看自己的报告） */
    @GetMapping("/growth-reports/{id}")
    @PreAuthorize(STUDENT)
    public Result<ReportDetail> detail(@PathVariable @Positive Long id) {
        return Result.success(service.detail(SecurityUtils.currentUserId(), id));
    }

    /** 11.3 生成报告：返回 report_id（已存在）或 task_id（异步生成中，经任务进度查询） */
    @OperationLog(title = "生成成长报告", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping("/growth-reports/generate")
    @PreAuthorize(STUDENT)
    public Result<GenerateResult> generate(@Valid @RequestBody GenerateReportRequest request) {
        return Result.success(service.generate(SecurityUtils.currentUserId(), request));
    }

    /** 生成进度查询（对齐 4.9：0 待处理 1 处理中 2 成功 3 失败） */
    @GetMapping("/growth-reports/tasks/{taskNo}")
    @PreAuthorize(STUDENT)
    public Result<TaskProgress> taskProgress(@PathVariable String taskNo) {
        return Result.success(service.taskProgress(SecurityUtils.currentUserId(), taskNo));
    }
}
