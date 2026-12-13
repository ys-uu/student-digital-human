package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.dto.GenerateReportRequest;
import com.edu.aitutor.module.studystat.entity.GrowthReport;
import com.edu.aitutor.module.studystat.entity.GrowthReportTask;
import com.edu.aitutor.module.studystat.mapper.GrowthReportMapper;
import com.edu.aitutor.module.studystat.mapper.GrowthReportTaskMapper;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 周报生成入口的口径单测：周期归一、唯一性、异步提交。
 */
class GrowthReportServiceTest {

    private final GrowthReportMapper reportMapper = mock(GrowthReportMapper.class);
    private final GrowthReportTaskMapper taskMapper = mock(GrowthReportTaskMapper.class);
    private final ReportBuilder reportBuilder = mock(ReportBuilder.class);
    private final ObjectProvider<GrowthReportService> self = mock(ObjectProvider.class);
    private final GrowthReportService service =
            new GrowthReportService(reportMapper, taskMapper, new ObjectMapper(), reportBuilder, self);

    @Test
    void normalizesPeriodStartToMondayAndDerivesSunday() {
        when(taskMapper.insert(any(GrowthReportTask.class))).thenReturn(1);
        when(self.getObject()).thenReturn(service);

        // 2026-12-09 是周三，应归一为 2026-12-07（周一）～ 2026-12-13（周日）
        service.generate(8L, new GenerateReportRequest(1, LocalDate.of(2026, 12, 9), null));

        verify(taskMapper).insert(org.mockito.ArgumentMatchers.argThat(task ->
                task.getPeriodStart().equals(LocalDate.of(2026, 12, 7))
                        && task.getPeriodEnd().equals(LocalDate.of(2026, 12, 13))));
    }

    @Test
    void reusesExistingReportInsteadOfCreatingDuplicate() {
        GrowthReport existing = new GrowthReport();
        existing.setId(18001L);
        existing.setUserId(8L);
        existing.setReportType(1);
        existing.setPeriodStart(LocalDate.of(2026, 12, 7));
        when(reportMapper.selectByPeriod(8L, 1, LocalDate.of(2026, 12, 7))).thenReturn(existing);
        when(taskMapper.insert(any(GrowthReportTask.class))).thenReturn(1);

        var result = service.generate(8L, new GenerateReportRequest(1, LocalDate.of(2026, 12, 9), null));

        assertThat(result.reportId()).isEqualTo(18001L);
        assertThat(result.taskId()).isNotBlank();
        verify(self, never()).getObject();
    }

    @Test
    void rejectsPeriodEndOutsideTheSameWeek() {
        // 周二 2026-12-08 起，但把周期结束填到下一周的周日，口径不一致应报参数错误
        assertThatThrownBy(() -> service.generate(8L, new GenerateReportRequest(
                1, LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 20))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("同一自然周");
    }

    @Test
    void rejectsFutureWeekAndNonWeeklyReportType() {
        LocalDate future = StudystatRules.today().plusWeeks(2);
        assertThatThrownBy(() -> service.generate(8L, new GenerateReportRequest(1, future, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未来周次");
        assertThatThrownBy(() -> service.generate(8L, new GenerateReportRequest(2, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅支持周报");
    }

    @Test
    void taskProgressMapsStatusCodesLikeApiDoc49() {
        GrowthReportTask failed = new GrowthReportTask();
        failed.setTaskNo("RPT123");
        failed.setUserId(8L);
        failed.setStatus(GrowthReportTask.STATUS_FAILED);
        failed.setErrorMsg("报告生成超时");
        when(taskMapper.selectByTaskNo("RPT123", 8L)).thenReturn(failed);

        var progress = service.taskProgress(8L, "RPT123");

        assertThat(progress.status()).isEqualTo(3);
        assertThat(progress.progress()).isEqualTo(100);
        assertThat(progress.msg()).isEqualTo("报告生成超时");
    }

    @Test
    void taskProgressNotFoundForOtherUser() {
        when(taskMapper.selectByTaskNo("RPT999", 8L)).thenReturn(null);

        assertThatThrownBy(() -> service.taskProgress(8L, "RPT999"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    // 补一个空参调用避免未使用告警（框架断言风格：仅验证无异常路径）
    @Test
    void acceptsReportTypeDefaultingToWeekly() {
        when(taskMapper.insert(any(GrowthReportTask.class))).thenReturn(1);
        when(self.getObject()).thenReturn(service);

        var result = service.generate(8L, new GenerateReportRequest(null, null, null));

        assertThat(result.taskId()).isNotBlank();
        assertThat(result.reportId()).isNull();
    }
}
