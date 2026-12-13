package com.edu.aitutor.module.learning.service;

import com.edu.aitutor.module.learning.dto.LearningData;
import com.edu.aitutor.module.learning.mapper.LearningOverviewMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 预习与复习页聚合服务：概览分型计数、连续打卡边界、记忆曲线最弱阶段。
 */
@ExtendWith(MockitoExtension.class)
class LearningOverviewServiceTest {

    private static final long USER_ID = 9L;

    @Mock
    private LearningOverviewMapper learningMapper;

    @InjectMocks
    private LearningOverviewService service;

    @Test
    void overview_aggregates_preview_and_review_counts() {
        stubOverviewBase();
        when(learningMapper.masteryRate(USER_ID)).thenReturn(76);
        when(learningMapper.recentStudyDates(USER_ID))
                .thenReturn(List.of(LocalDate.now(), LocalDate.now().minusDays(1)));
        when(learningMapper.pendingByPlanType(USER_ID)).thenReturn(List.of(
                new LearningData.PlanTypeCount(1, 2, 1),
                new LearningData.PlanTypeCount(2, 3, 2),
                new LearningData.PlanTypeCount(3, 1, 1)));

        LearningData.Overview overview = service.overview(USER_ID);

        // plan_type=1 归入今日预习，2/3 归入今日复习
        assertThat(overview.todayPreviewCount()).isEqualTo(2);
        assertThat(overview.todayReviewCount()).isEqualTo(4);
        assertThat(overview.overdueCount()).isEqualTo(4);
        assertThat(overview.todayMinutes()).isEqualTo(30);
        assertThat(overview.pendingHomework()).isEqualTo(2);
        assertThat(overview.streakDays()).isEqualTo(2);
        assertThat(overview.masteryRate()).isEqualTo(76);
    }

    @Test
    void overview_counts_streak_from_yesterday_when_today_not_studied() {
        stubOverviewBase();
        when(learningMapper.recentStudyDates(USER_ID)).thenReturn(List.of(
                LocalDate.now().minusDays(1),
                LocalDate.now().minusDays(2),
                LocalDate.now().minusDays(3)));
        when(learningMapper.pendingByPlanType(USER_ID)).thenReturn(List.of());

        LearningData.Overview overview = service.overview(USER_ID);

        // 今天还没学习不清零，从昨天往前数 3 天
        assertThat(overview.streakDays()).isEqualTo(3);
        assertThat(overview.todayPreviewCount()).isZero();
        assertThat(overview.todayReviewCount()).isZero();
    }

    @Test
    void overview_passes_null_mastery_when_no_mastery_rows() {
        stubOverviewBase();
        when(learningMapper.masteryRate(USER_ID)).thenReturn(null);
        when(learningMapper.recentStudyDates(USER_ID)).thenReturn(List.of(LocalDate.now()));
        when(learningMapper.pendingByPlanType(USER_ID)).thenReturn(List.of());

        LearningData.Overview overview = service.overview(USER_ID);

        // 无 knowledge_mastery 记录时保持 null，前端显示“暂无”而不是 0%
        assertThat(overview.masteryRate()).isNull();
        assertThat(overview.streakDays()).isEqualTo(1);
    }

    @Test
    void memory_curve_marks_lowest_completion_stage_as_weakest() {
        when(learningMapper.stageStats(USER_ID)).thenReturn(List.of(
                new LearningData.StageRow(1, 10, 9),
                new LearningData.StageRow(2, 0, 0),
                new LearningData.StageRow(3, 5, 1)));
        when(learningMapper.retention(USER_ID)).thenReturn(60);

        LearningData.MemoryCurve curve = service.memoryCurve(USER_ID);

        assertThat(curve.stages()).hasSize(6);
        assertThat(curve.stages().get(0).rate()).isEqualTo(90);
        // total=0 的阶段不参与“最需补强”评选
        assertThat(curve.stages().get(1).total()).isZero();
        assertThat(curve.weakestStage()).isEqualTo(3);
        assertThat(curve.weakestLabel()).isEqualTo("第2天");
        assertThat(curve.retention()).isEqualTo(60);
    }

    @Test
    void memory_curve_returns_six_empty_stages_when_no_reminders() {
        when(learningMapper.stageStats(USER_ID)).thenReturn(List.of());
        when(learningMapper.retention(USER_ID)).thenReturn(null);

        LearningData.MemoryCurve curve = service.memoryCurve(USER_ID);

        assertThat(curve.stages()).hasSize(6);
        assertThat(curve.stages()).allSatisfy(stage -> {
            assertThat(stage.total()).isZero();
            assertThat(stage.rate()).isZero();
        });
        assertThat(curve.weakestStage()).isNull();
        assertThat(curve.weakestLabel()).isNull();
        assertThat(curve.retention()).isNull();
    }

    private void stubOverviewBase() {
        when(learningMapper.todayMinutes(USER_ID)).thenReturn(30);
        when(learningMapper.pendingHomework(USER_ID)).thenReturn(2);
        when(learningMapper.previewPlanCount(USER_ID)).thenReturn(1);
        when(learningMapper.reviewPlanCount(USER_ID)).thenReturn(4);
    }
}
