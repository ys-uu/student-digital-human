package com.edu.aitutor.module.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 启用/禁用账号：只允许 0 禁用、1 正常，待激活状态由激活流程维护。
 */
@Data
public class UserStatusDTO {

    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态只能是 0 禁用或 1 正常")
    @Max(value = 1, message = "状态只能是 0 禁用或 1 正常")
    private Integer status;
}
