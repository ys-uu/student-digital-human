package com.edu.aitutor.module.knowledge.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 挂载文档到知识库入参，对齐接口文档 17.4.1。
 */
@Data
public class DocumentMountDTO {

    /** file_record.id */
    @NotNull(message = "文件 ID 不能为空")
    private Long fileId;

    @NotBlank(message = "文档名称不能为空")
    @Size(max = 200, message = "文档名称不能超过 200 字")
    private String docName;

    /** 1 教材，2 课件，3 题库，4 真题，5 教师补充 */
    @NotNull(message = "文档类型不能为空")
    @Min(value = 1, message = "文档类型非法")
    @Max(value = 5, message = "文档类型非法")
    private Integer docType;

    /** 关联章节，可选 */
    private Long chapterId;
}
