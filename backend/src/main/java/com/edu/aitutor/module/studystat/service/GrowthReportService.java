package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.dto.GenerateReportRequest;
import com.edu.aitutor.module.studystat.entity.GrowthReport;
import com.edu.aitutor.module.studystat.entity.GrowthReportTask;
import com.edu.aitutor.module.studystat.mapper.GrowthReportMapper;
import com.edu.aitutor.module.studystat.mapper.GrowthReportTaskMapper;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.GenerateResult;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.ReportDetail;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.ReportItem;
import com.edu.aitutor.module.studystat.vo.GrowthReportViews.TaskProgress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 成长报告：生成入口、进度查询、列表与详情。
 *
 * <p>周期规则（《学情统计口径基线(成员D)》第 3 节第 13 条）：
 * 一期仅支持周报（reportType=1），周期为周一～周日，period_start 自动归一为周一。</p>
 */
@Service
public class GrowthReportService {

    private static final Logger log = LoggerFactory.getLogger(GrowthReportService.class);

    private final GrowthReportMapper reportMapper;
    private final GrowthReportTaskMapper taskMapper;
    private final ObjectMapper objectMapper;
    private final ReportBuilder reportBuilder;
    /** 自代理：@Async 方法经代理调用才生效，避免同类自调用绕过线程池 */
    private final ObjectProvider<GrowthReportService> self;

    public GrowthReportService(GrowthReportMapper reportMapper,
                               GrowthReportTaskMapper taskMapper,
                               ObjectMapper objectMapper,
                               ReportBuilder reportBuilder,
                               ObjectProvider<GrowthReportService> self) {
        this.reportMapper = reportMapper;
        this.taskMapper = taskMapper;
        this.objectMapper = objectMapper;
        this.reportBuilder = reportBuilder;
        this.self = self;
    }

    /**
     * 提交周报生成。
     * 同一学生同一周重复提交不产生第二份报告（唯一键 uk_user_period），
     * 已有报告时直接返回 report_id；否则创建任务并异步生成，返回 task_id 供轮询。
     */
    public GenerateResult generate(Long userId, GenerateReportRequest request) {
        int reportType = request.reportType() == null ? 1 : request.reportType();
        if (reportType != 1) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "一期仅支持周报（report_type=1）");
        }
        LocalDate anchor = request.periodStart() == null ? StudystatRules.today() : request.periodStart();
        LocalDate[] week = StudystatRules.weekRange(anchor);
        LocalDate monday = week[0];
        LocalDate sunday = week[1];
        if (request.periodEnd() != null && !request.periodEnd().equals(sunday)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    "周报周期为周一～周日，period_end 必须与 period_start 同一自然周");
        }
        if (monday.isAfter(StudystatRules.today())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "不能生成未来周次的周报");
        }

        GrowthReport existing = reportMapper.selectByPeriod(userId, reportType, monday);
        if (existing != null) {
            GrowthReportTask task = newTask(userId, reportType, monday, sunday);
            task.setStatus(GrowthReportTask.STATUS_SUCCESS);
            task.setReportId(existing.getId());
            taskMapper.insert(task);
            log.info("周报已存在，复用报告：userId={}, reportId={}, periodStart={}", userId, existing.getId(), monday);
            return new GenerateResult(existing.getId(), task.getTaskNo());
        }

        GrowthReportTask task = newTask(userId, reportType, monday, sunday);
        task.setStatus(GrowthReportTask.STATUS_PENDING);
        taskMapper.insert(task);
        log.info("周报生成任务已提交：userId={}, taskNo={}, periodStart={}", userId, task.getTaskNo(), monday);
        // 经代理调用，异步线程池执行，接口立即返回
        self.getObject().buildReport(task.getTaskNo(), userId, monday, sunday);
        return new GenerateResult(null, task.getTaskNo());
    }

    /** 异步生成执行体（@Async("reportExecutor") 见方法注解，经自代理进入） */
    @org.springframework.scheduling.annotation.Async("reportExecutor")
    public void buildReport(String taskNo, Long userId, LocalDate monday, LocalDate sunday) {
        try {
            taskMapper.updateStatus(taskNo, GrowthReportTask.STATUS_RUNNING, null, null);
            reportBuilder.build(taskNo, userId, monday, sunday);
        } catch (Exception e) {
            log.error("周报生成失败：taskNo={}, userId={}", taskNo, userId, e);
            taskMapper.updateStatus(taskNo, GrowthReportTask.STATUS_FAILED, null, abbreviate(e.getMessage()));
        }
    }

    /** 生成进度查询（对齐 4.9：0 待处理 1 处理中 2 成功 3 失败） */
    public TaskProgress taskProgress(Long userId, String taskNo) {
        GrowthReportTask task = taskMapper.selectByTaskNo(taskNo, userId);
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "生成任务不存在");
        }
        int status = task.getStatus() == null ? GrowthReportTask.STATUS_PENDING : task.getStatus();
        int progress = switch (status) {
            case GrowthReportTask.STATUS_SUCCESS -> 100;
            case GrowthReportTask.STATUS_FAILED -> 100;
            case GrowthReportTask.STATUS_RUNNING -> 50;
            default -> 0;
        };
        String msg = switch (status) {
            case GrowthReportTask.STATUS_SUCCESS -> "生成完成";
            case GrowthReportTask.STATUS_FAILED -> task.getErrorMsg() == null ? "生成失败" : task.getErrorMsg();
            case GrowthReportTask.STATUS_RUNNING -> "计算中";
            default -> "排队中";
        };
        return new TaskProgress(status, progress, msg, task.getReportId());
    }

    /** 报告列表 */
    public List<ReportItem> list(Long userId, Integer reportType) {
        return reportMapper.selectList(userId, reportType).stream()
                .map(r -> new ReportItem(r.getId(), r.getReportType(), r.getPeriodStart(),
                        r.getPeriodEnd(), r.getTotalMinutes(), r.getCreateTime()))
                .collect(Collectors.toList());
    }

    /** 报告详情（JSON 字段解析为对象返回，前端免二次解析） */
    public ReportDetail detail(Long userId, Long id) {
        GrowthReport report = reportMapper.selectById(id, userId);
        if (report == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "报告不存在或无权查看");
        }
        return new ReportDetail(
                report.getId(),
                report.getReportType(),
                report.getPeriodStart(),
                report.getPeriodEnd(),
                report.getTotalMinutes(),
                readJson(report.getRadarData()),
                readJson(report.getWeakSubjects()),
                readJson(report.getTrendData()),
                report.getDiagnosis(),
                report.getSuggestions(),
                report.getGenerateType(),
                report.getCreateTime());
    }

    private Object readJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (JacksonException e) {
            log.warn("报告 JSON 字段解析失败，按原文返回：{}", json, e);
            return json;
        }
    }

    private GrowthReportTask newTask(Long userId, int reportType, LocalDate monday, LocalDate sunday) {
        GrowthReportTask task = new GrowthReportTask();
        task.setTaskNo("RPT" + UUID.randomUUID().toString().replace("-", "").toUpperCase().substring(0, 20));
        task.setUserId(userId);
        task.setReportType(reportType);
        task.setPeriodStart(monday);
        task.setPeriodEnd(sunday);
        task.setStatus(GrowthReportTask.STATUS_PENDING);
        return task;
    }

    private static String abbreviate(String msg) {
        if (msg == null) {
            return "生成失败";
        }
        return msg.length() > 480 ? msg.substring(0, 480) : msg;
    }
}
