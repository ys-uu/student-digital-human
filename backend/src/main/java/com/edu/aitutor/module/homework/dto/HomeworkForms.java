package com.edu.aitutor.module.homework.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class HomeworkForms {
    private HomeworkForms() {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Form(
            @NotNull @Positive Long courseId,
            @Positive Long classId,
            @NotBlank @Size(max = 100) String title,
            @Size(max = 10000) String description,
            @Min(1) @Max(2) Integer homeworkType,
            @NotNull OffsetDateTime deadline,
            @Min(1) @Max(1440) Integer estimatedMinutes,
            @NotNull @Min(0) @Max(1) Integer allowLate,
            @Min(1) @Max(2) Integer status,
            @Size(max = 100) List<@NotNull @Valid Choice> questions
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Choice(
            @NotNull @Positive Long questionId,
            @NotNull @DecimalMin("0") @Digits(integer = 4, fraction = 1) BigDecimal score,
            @Min(1) @Max(100) Integer sortOrder,
            @Min(0) @Max(1) Integer requireGuide
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Answer(
            @NotNull @Positive Long questionId,
            @NotNull @Size(max = 10000) String userAnswer,
            @Min(0) Integer usedSeconds,
            @Min(0) Integer guideRounds,
            @NotNull @Min(0) @Max(1) Integer isFinal
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Draft(@NotNull @Positive Long questionId, @NotNull @Size(max = 10000) String userAnswer) {}

    public record Submit(@Size(max = 100) List<@NotNull @Valid Draft> answers) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Grade(
            @DecimalMin("0") @Digits(integer = 4, fraction = 1) BigDecimal subjectiveScore,
            @DecimalMin("0") @Digits(integer = 4, fraction = 1) BigDecimal totalScore,
            @Size(max = 10000) String teacherComment
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record QuestionForm(
            @NotNull @Min(1) @Max(8) Integer questionType,
            @NotNull @Min(1) @Max(5) Integer difficulty,
            @NotBlank @Size(max = 10000) String content,
            @Size(max = 26) Map<@Pattern(regexp = "[A-Z]") String, @NotBlank @Size(max = 1000) String> options,
            @Size(max = 10000) String answer,
            @Size(max = 10000) String analysis,
            @Positive Long kpId
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Import(
            @NotNull @Positive Long courseId,
            Boolean customCourse,
            @NotEmpty @Size(max = 100) List<QuestionForm> questions
    ) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record SharedCopy(
            @NotNull @Positive Long courseId,
            Boolean customCourse,
            @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> questionIds
    ) {}
}
