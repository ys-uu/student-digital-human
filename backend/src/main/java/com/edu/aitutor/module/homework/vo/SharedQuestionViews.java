package com.edu.aitutor.module.homework.vo;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

public final class SharedQuestionViews {
    private SharedQuestionViews() {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Category(String categoryKey, String label) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BankCourse(String id, String courseName, String className, boolean customCourse) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Item(String questionId, int questionType, int difficulty, String content, Object options,
                       String answer, String analysis, String categoryKey, String categoryLabel, boolean inCourse) {}

    public record CopyResult(int copied, int skipped) {}
}
