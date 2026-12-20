package com.edu.aitutor.module.homework.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class HomeworkViews {
    private HomeworkViews() {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Course(String id, String courseName, String classId, String className) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Summary(
            String homeworkId, Course course, String title, OffsetDateTime deadline, int status,
            int homeworkType, long submissionCount, long questionCount
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Detail(
            String id, Course course, String title, String description, int homeworkType,
            OffsetDateTime publishAt, OffsetDateTime deadline, Integer estimatedMinutes, int allowLate,
            int status, boolean canAnswer, boolean questionsLocked, BigDecimal maxScore,
            List<Item> questions, Analysis analysis, Submission submission
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Analysis(Map<Integer, Long> difficultyDistribution, List<String> involvedKps) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(
            String questionId, String kpId, int questionType, int difficulty, String content, Object options,
            BigDecimal score, int sortOrder, int requireGuide, String userAnswer, Integer isCorrect,
            BigDecimal awardedScore, String answer, String analysis
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Submission(
            String submissionId, String homeworkId, String userId, String studentName, int submitStatus,
            OffsetDateTime startAt, OffsetDateTime submitAt, BigDecimal objectiveScore, BigDecimal subjectiveScore,
            BigDecimal totalScore, int gradeStatus, String teacherComment
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Review(Submission submission, List<Item> questions, BigDecimal maxScore, BigDecimal subjectiveMax) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AnswerResult(String questionId, Integer isCorrect, BigDecimal score, String analysis) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BankQuestion(
            String questionId, String courseId, String kpId, int questionType, int difficulty,
            String content, Object options, String answer, String analysis, boolean locked
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ImportError(int row, String reason) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ImportResult(int successCount, int failCount, List<ImportError> errors) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Statistics(
            long submitted, long total, BigDecimal avgScore, BigDecimal maxScore, BigDecimal minScore,
            List<TopError> topErrors, List<ScoreBand> distribution, List<QuestionRate> questionRates
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record TopError(String questionId, long wrongCount, BigDecimal wrongRate) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record WrongItem(
            String id, String questionId, String courseId, String courseName, String kpId, String kpName,
            String questionContent, int questionType, Object options, String userAnswer, String answer, String analysis,
            int wrongCount, int masteryStatus, OffsetDateTime lastWrongAt
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record WrongStats(long total, long unmastered, long reviewing, long mastered) {}

    public record ScoreBand(String label, long count) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record QuestionRate(String questionId, int sortOrder, long correct, long judged, BigDecimal correctRate) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PracticeItem(String questionId, int questionType, int difficulty, String content,
                               Object options, String kpName) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PracticeResult(boolean correct, String answer, String analysis) {}

    public record Topic(String id, String label) {}
}
