package com.edu.aitutor.module.knowledge.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 入库结果回调入参，对齐接口文档 17.6.5（Python → Java）。
 */
@Data
public class IngestCallbackDTO {

    /** 2 成功 / 3 失败 */
    @NotNull(message = "入库状态不能为空")
    @Min(value = 2, message = "入库状态只能为 2 或 3")
    @Max(value = 3, message = "入库状态只能为 2 或 3")
    private Integer ingestStatus;

    /** 失败原因（ingestStatus=3 时填写） */
    private String ingestError;

    /** 切片列表（成功时必填） */
    @Valid
    private List<ChunkItem> chunks;

    @Data
    public static class ChunkItem {

        @NotNull(message = "切片序号不能为空")
        @Min(value = 0, message = "切片序号不能为负")
        private Integer chunkIndex;

        @NotBlank(message = "切片正文不能为空")
        private String content;

        private String contentSummary;

        private Integer sourcePage;

        private Integer tokenCount;

        private String vectorId;
    }
}
