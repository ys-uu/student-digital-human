package com.edu.aitutor.module.homework.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.BindParam;

public record HomeworkListQuery(
        @BindParam("course_id") @Positive Long courseId,
        @Min(0) @Max(2) Integer status,
        @BindParam("homework_type") @Min(1) @Max(2) Integer homeworkType,
        @Min(1) Integer page,
        @BindParam("page_size") @Min(1) @Max(100) Integer pageSize
) {
}
