package com.edu.aitutor.module.studystat.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 成长报告生成任务（growth_report_task 表，v2.5 新增）。
 *
 * <p>status 对齐接口文档 4.9：0 待处理，1 处理中，2 成功，3 失败。
 * task_no 是返回给前端的 task_id（字符串），主键 id 仅内部使用。</p>
 */
@Data
public class GrowthReportTask {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_RUNNING = 1;
    public static final int STATUS_SUCCESS = 2;
    public static final int STATUS_FAILED = 3;

    /** 主键 */
    private Long id;

    /** 任务编号（UUID 简写），前端用其轮询进度 */
    private String taskNo;

    /** 学生 user_id */
    private Long userId;

    /** 报告类型：1 周报，2 月报 */
    private Integer reportType;

    /** 统计周期开始日期 */
    private LocalDate periodStart;

    /** 统计周期结束日期 */
    private LocalDate periodEnd;

    /** 状态：0 待处理，1 处理中，2 成功，3 失败 */
    private Integer status;

    /** 成功后关联 growth_report.id */
    private Long reportId;

    /** 失败原因 */
    private String errorMsg;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
