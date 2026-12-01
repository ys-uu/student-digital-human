package com.edu.aitutor.module.homework.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record HomeworkListItemVO(
        @JsonProperty("homework_id") String homeworkId,
        @JsonProperty("course_id") String courseId,
        @JsonProperty("course_name") String courseName,
        String title,
        @JsonProperty("homework_type") int homeworkType,
        @JsonProperty("publish_at")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+08:00'") LocalDateTime publishAt,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+08:00'") LocalDateTime deadline,
        @JsonProperty("estimated_minutes") Integer estimatedMinutes,
        @JsonProperty("allow_late") int allowLate,
        int status,
        @JsonProperty("question_count") long questionCount,
        @JsonProperty("submission_status") int submissionStatus,
        @JsonProperty("total_score") BigDecimal totalScore
) {
}
