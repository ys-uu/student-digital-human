package com.edu.aitutor.module.courseguide;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 手动新增知识点请求：为指定章节补充知识点（Excel / Word 导入之外的单条录入来源）。
 */
public record KnowledgePointCreateRequest(
        @NotNull(message = "请选择所属章节") @Positive Long chapterId,
        @NotBlank(message = "知识点名称不能为空") @Size(max = 100) String kpName,
        @Size(max = 32) String kpCode,
        @Min(1) @Max(5) Integer importance,
        @Min(0) @Max(100) Integer masteryThreshold,
        Boolean isKey,
        Boolean isHard,
        Boolean isExamPoint,
        Boolean isErrorProne) {
}
