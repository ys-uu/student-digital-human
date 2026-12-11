package com.edu.aitutor.module.homework.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record HomeworkStudyData(
        List<Submission> submissions,
        List<JudgedAnswer> submissionAnswers,
        List<JudgedAnswer> practiceAnswers
) {
    public record Submission(
            long submissionId, long homeworkId, long courseId, Long classId, int homeworkType,
            LocalDateTime submittedAt, int submitStatus, int gradeStatus,
            BigDecimal objectiveScore, BigDecimal subjectiveScore, BigDecimal finalScore
    ) {}

    public record JudgedAnswer(
            long answerId, Long submissionId, long courseId, long questionId, Long kpId,
            int sourceType, int isCorrect, BigDecimal score, LocalDateTime activityAt
    ) {}
}
