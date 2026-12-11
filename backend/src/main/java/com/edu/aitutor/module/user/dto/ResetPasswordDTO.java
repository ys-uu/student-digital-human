package com.edu.aitutor.module.user.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员重置密码：留空重置为系统默认初始密码，账号回到待激活。
 */
@Data
public class ResetPasswordDTO {

    @Size(min = 8, max = 20, message = "密码长度需为8-20位")
    private String newPassword;
}
