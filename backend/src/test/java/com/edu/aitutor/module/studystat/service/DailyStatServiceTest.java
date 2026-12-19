package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.module.studystat.mapper.HomeworkFactReadMapper;
import com.edu.aitutor.module.studystat.mapper.StudyStatDailyMapper;
import com.edu.aitutor.module.studystat.mapper.TeacherRelationMapper;
import com.edu.aitutor.module.studystat.mapper.model.JudgedAggRow;
import com.edu.aitutor.module.studystat.mapper.model.UserCourseValueRow;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 学情统计口径单测：正确率空分母、四舍五入、连续学习天数、日结合并。
 */
class DailyStatServiceTest {

    private final StudyStatDailyMapper dailyMapper = mock(StudyStatDailyMapper.class);
    private final HomeworkFactReadMapper factMapper = mock(HomeworkFactReadMapper.class);
    private final TeacherRelationMapper relationMapper = mock(TeacherRelationMapper.class);
    private final DailyStatService service = new DailyStatService(dailyMapper, factMapper, relationMapper);

    @Test
    void correctRateIsNullWhenDenominatorIsZero() {
        assertThat(DailyStatService.correctRate(0, 0)).isNull();
        assertThat(DailyStatService.correctRate(3, 0)).isNull();
    }

    @Test
    void correctRateKeepsOneDecimalWithHalfUp() {
        // 1/3 = 33.33...% → 33.3
        assertThat(DailyStatService.correctRate(1, 3)).isEqualTo(33.3);
        // 2/3 = 66.66...% → 66.7（HALF_UP）
        assertThat(DailyStatService.correctRate(2, 3)).isEqualTo(66.7);
        // 0/5：全做错是 0.0%，与「没做题」的 null 区分开
        assertThat(DailyStatService.correctRate(0, 5)).isEqualTo(0.0);
    }

    @Test
    void streakCountsConsecutiveDaysEndingTodayOrYesterday() {
        LocalDate today = LocalDate.of(2026, 12, 11);
        // 今天学了：从今天往回数 3 天
        assertThat(DailyStatService.currentStreak(
                List.of(today, today.minusDays(1), today.minusDays(2)), today)).isEqualTo(3);
        // 今天没学、昨天学了：从昨天往回数（基线 #8：昨日无记录则今日从 1 起）
        assertThat(DailyStatService.currentStreak(
                List.of(today.minusDays(1)), today)).isEqualTo(1);
        // 今天、昨天都没学：0
        assertThat(DailyStatService.currentStreak(
                List.of(today.minusDays(3)), today)).isZero();
        assertThat(DailyStatService.currentStreak(List.of(), today)).isZero();
        // 跨课程去重：同一天多行只算一天
        assertThat(DailyStatService.currentStreak(
                List.of(today, today, today), today)).isEqualTo(1);
    }

    @Test
    void recomputeMergesFactsPerUserCourseAndUpserts() {
        var from = java.time.LocalDateTime.of(2026, 12, 11, 0, 0);
        var until = from.plusDays(1);

        when(factMapper.answerSecondsDaily(any(), any())).thenReturn(List.of(
                valueRow(8L, 23L, 120L)));                      // 2 分钟作答
        when(factMapper.submissionJudgedDaily(any(), any())).thenReturn(List.of(
                judgedRow(8L, 23L, 1, 0, 30L)));                 // 判 1 题、错、30 秒
        when(factMapper.practiceJudgedDaily(any(), any())).thenReturn(List.of(
                judgedRow(8L, 23L, 2, 1, 90L)));                // 练习判 2 题、对 1
        when(factMapper.submissionCountDaily(any(), any())).thenReturn(List.of(
                valueRow(8L, 23L, 1L)));                        // 提交 1 份作业
        when(factMapper.reviewFinishedDaily(any(), any())).thenReturn(List.of(
                valueRow(8L, 23L, 2L)));
        when(factMapper.qaDaily(any(), any())).thenReturn(List.of(
                valueRow(8L, 23L, 4L)));

        int rows = service.recompute(LocalDate.of(2026, 12, 11));

        assertThat(rows).isEqualTo(1);
        // 抓取 upsert 入参核对合并结果：题数 1+2=3，答对 1，用时 30+90=120 → 平均 40 秒
        var captor = org.mockito.ArgumentCaptor.forClass(com.edu.aitutor.module.studystat.entity.StudyStatDaily.class);
        verify(dailyMapper).upsert(captor.capture());
        var row = captor.getValue();
        assertThat(row.getUserId()).isEqualTo(8L);
        assertThat(row.getCourseId()).isEqualTo(23L);
        assertThat(row.getEffectiveMinutes()).isEqualTo(2);
        assertThat(row.getQaCount()).isEqualTo(4);
        assertThat(row.getHomeworkCount()).isEqualTo(1);
        assertThat(row.getExerciseCount()).isEqualTo(3);
        assertThat(row.getCorrectCount()).isEqualTo(1);
        assertThat(row.getReviewFinished()).isEqualTo(2);
        assertThat(row.getAvgAnswerSeconds()).isEqualTo(40);
        assertThat(row.getFocusScore()).isNull();
    }

    private static UserCourseValueRow valueRow(Long userId, Long courseId, long value) {
        UserCourseValueRow row = new UserCourseValueRow();
        row.setUserId(userId);
        row.setCourseId(courseId);
        row.setValue(value);
        return row;
    }

    private static JudgedAggRow judgedRow(Long userId, Long courseId, long judged, long correct, long seconds) {
        JudgedAggRow row = new JudgedAggRow();
        row.setUserId(userId);
        row.setCourseId(courseId);
        row.setJudged(judged);
        row.setCorrect(correct);
        row.setTotalSeconds(seconds);
        return row;
    }
}
