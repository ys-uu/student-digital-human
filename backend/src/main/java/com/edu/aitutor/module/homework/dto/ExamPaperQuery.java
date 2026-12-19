package com.edu.aitutor.module.homework.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.BindParam;

public record ExamPaperQuery(
        @BindParam("course_id") @Positive Long courseId,
        @BindParam("paper_type") @Min(1) @Max(3) Integer paperType,
        @Min(1) @Max(9999) Integer year,
        @Min(1) Integer page,
        @BindParam("page_size") @Min(1) @Max(100) Integer pageSize
) {
}
