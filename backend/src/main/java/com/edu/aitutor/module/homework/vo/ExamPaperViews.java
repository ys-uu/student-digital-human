package com.edu.aitutor.module.homework.vo;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.util.List;

public final class ExamPaperViews {
    private ExamPaperViews() {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Summary(String id, String courseId, String courseName, String paperName, int paperType, Integer year,
                          String sourceDesc, BigDecimal totalScore, int durationMinutes) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Course(String courseId, String courseName, String className, String academicTerm) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Detail(String id, String courseId, String courseName, String paperName, int paperType, Integer year,
                         String sourceDesc, BigDecimal totalScore, int durationMinutes, String analysisUrl,
                         List<Question> questions) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Question(String questionId, int sortOrder, int questionType, String content, JsonNode options,
                           String answer, String analysis, List<String> examKp, String kpName) {
    }
}
