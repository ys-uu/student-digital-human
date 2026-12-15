package com.edu.aitutor.module.knowledge.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建知识库入参，对齐接口文档 17.2.1。
 */
@Data
public class KbCreateDTO {

    @NotBlank(message = "知识库名称不能为空")
    @Size(max = 100, message = "知识库名称不能超过 100 字")
    private String kbName;

    @Size(max = 500, message = "知识库描述不能超过 500 字")
    private String description;

    /** 1 私有库，2 公共库，3 课程库 */
    @NotNull(message = "可见范围不能为空")
    @Min(value = 1, message = "可见范围非法")
    @Max(value = 3, message = "可见范围非法")
    private Integer visibility;

    /** 课程 ID；visibility=3 时必填。前端以字符串传递时 Jackson 可自动转为 Long */
    private Long courseId;
}
