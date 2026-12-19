package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.module.homework.model.HomeworkStudyData;
import com.edu.aitutor.module.homework.model.HomeworkStudyData.JudgedAnswer;
import com.edu.aitutor.module.homework.model.HomeworkStudyData.Submission;
import com.edu.aitutor.module.homework.service.HomeworkStudyService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HomeworkStudyStatisticsServiceTest {
    private static final LocalDateTime FROM = LocalDateTime.of(2026, 12, 11, 0, 0);
    private static final LocalDateTime UNTIL = FROM.plusDays(1);
    private final HomeworkStudyService homework = mock(HomeworkStudyService.class);
    private final HomeworkStudyStatisticsService statistics = new HomeworkStudyStatisticsService(homework);

    @Test
    void limitsCountsToTheRequestedSubmissionAndKeepsFinalScoreSeparate() {
        when(homework.read(8L, 8L, FROM, UNTIL)).thenReturn(new HomeworkStudyData(
                List.of(submission(91, 23, 2, new BigDecimal("3.0")), submission(90, 22, 2, BigDecimal.ONE)),
                List.of(answer(1, 91L, 0), answer(2, 91L, 1), answer(3, 91L, 2), answer(4, 90L, 1)),
                List.of(answer(5, null, 1))));

        var summary = statistics.summarize(8, 8, 23, FROM, UNTIL);

        assertThat(summary.submittedCount()).isEqualTo(1);
        assertThat(summary.judgedCount()).isEqualTo(3);
        assertThat(summary.correctCount()).isEqualTo(1);
        assertThat(summary.correctRate()).isEqualByComparingTo("33.3");
        assertThat(summary.finalScore()).isEqualByComparingTo("3.0");
    }

    @Test
    void keepsPendingGradeAndEmptyDenominatorDistinctFromZero() {
        when(homework.read(8L, 8L, FROM, UNTIL)).thenReturn(new HomeworkStudyData(
                List.of(submission(91, 23, 3, null)), List.of(), List.of()));

        var summary = statistics.summarize(8, 8, 23, FROM, UNTIL);
        var missing = statistics.summarize(8, 8, 24, FROM, UNTIL);

        assertThat(summary.submittedCount()).isEqualTo(1);
        assertThat(summary.judgedCount()).isZero();
        assertThat(summary.correctRate()).isNull();
        assertThat(summary.finalScore()).isNull();
        assertThat(missing.submittedCount()).isZero();
        assertThat(missing.correctRate()).isNull();
        assertThat(missing.finalScore()).isNull();
    }

    private static Submission submission(long id, long homeworkId, int submitStatus, BigDecimal score) {
        return new Submission(id, homeworkId, 8, 20L, 1, FROM, submitStatus, score == null ? 0 : 2,
                BigDecimal.ZERO, score, score);
    }

    private static JudgedAnswer answer(long id, Long submissionId, int correctness) {
        return new JudgedAnswer(id, submissionId, 8, 190 + id, null, submissionId == null ? 3 : 1,
                correctness, BigDecimal.ZERO, FROM);
    }
}
