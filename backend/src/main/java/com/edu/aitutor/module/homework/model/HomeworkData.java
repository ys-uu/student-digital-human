package com.edu.aitutor.module.homework.model;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class HomeworkData {
    private HomeworkData() {}

    @Getter
    @Setter
    public static class GeneratedKey {
        private Long id;
    }

    public record Course(long id, String courseName, Long classId, String className) {}

    public record TeacherSummary(
            long id, long courseId, String courseName, String title, LocalDateTime deadline,
            int status, int homeworkType, long submissionCount, long questionCount
    ) {}

    public record Assignment(
            long id, long courseId, Long classId, long teacherId, String courseName, String title,
            String description, int homeworkType, LocalDateTime publishAt, LocalDateTime deadline,
            Integer estimatedMinutes, int allowLate, int status
    ) {}

    public record Question(
            long id, long courseId, Long kpId, int questionType, int difficulty,
            String content, String options, String answer, String analysis
    ) {}

    public record Item(
            long questionId, Long kpId, int questionType, int difficulty, String content, String options,
            String answer, String analysis, BigDecimal score, int sortOrder, int requireGuide
    ) {
        public boolean isObjective() {
            return questionType <= 4 && answer != null && !answer.isBlank();
        }
    }

    public record Submission(
            long id, long homeworkId, long userId, String studentName, int submitStatus,
            LocalDateTime startAt, LocalDateTime submitAt, BigDecimal objectiveScore,
            BigDecimal subjectiveScore, BigDecimal totalScore, int gradeStatus, String teacherComment
    ) {
        public boolean isSubmitted() {
            return submitStatus >= 2;
        }
    }

    public record Response(
            long id, long questionId, String userAnswer, Integer isCorrect, BigDecimal score
    ) {}

    public record Statistics(long submitted, long total, BigDecimal avgScore, BigDecimal maxScore, BigDecimal minScore) {}

    public record ErrorCount(long questionId, long wrongCount, long judgedCount) {}

    public record WrongItem(
            long id, long questionId, long courseId, String courseName, Long kpId, String kpName,
            String content, int questionType, String options, String userAnswer, String answer, String analysis, int wrongCount,
            int masteryStatus, LocalDateTime lastWrongAt
    ) {}

    public record MasteryCount(int masteryStatus, long count) {}
}
