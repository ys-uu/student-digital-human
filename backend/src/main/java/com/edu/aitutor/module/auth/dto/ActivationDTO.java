package com.edu.aitutor.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 账号激活请求：学号/工号 + 初始密码校验通过后，设置新密码并可选绑定手机号。
 */
@Data
public class ActivationDTO {

    @NotBlank(message = "学号/工号不能为空")
    @Size(max = 32, message = "学号/工号长度不能超过32位")
    private String userNo;

    /** 管理员新增/导入时设置的初始密码 */
    @NotBlank(message = "初始密码不能为空")
    private String initialPassword;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 8, max = 20, message = "新密码长度需为8-20位")
    private String newPassword;

    /** 手机号选填；填写时需同时提供短信验证码 */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 绑定手机号时的 6 位短信验证码 */
    private String smsCode;
}
