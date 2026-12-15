package com.edu.aitutor.module.knowledge.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新知识库入参，对齐接口文档 17.2.4；字段为 null 表示不修改。
 */
@Data
public class KbUpdateDTO {

    @Size(max = 100, message = "知识库名称不能超过 100 字")
    private String kbName;

    @Size(max = 500, message = "知识库描述不能超过 500 字")
    private String description;

    /** 状态：0 停用，1 正常 */
    @Min(value = 0, message = "状态只能为 0 或 1")
    @Max(value = 1, message = "状态只能为 0 或 1")
    private Integer status;
}
