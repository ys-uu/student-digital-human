package com.edu.aitutor.module.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新个人信息 / 修改密码（接口文档 3.5）。
 */
@Data
public class UserUpdateDTO {

    @Size(max = 50, message = "姓名长度不能超过50")
    private String realName;

    private String avatarUrl;

    @Min(value = 1, message = "请选择男或女")
    @Max(value = 2, message = "请选择男或女")
    private Integer gender;

    @Pattern(regexp = "^1[3-9][0-9]{9}$", message = "手机号格式不正确")
    private String phone;

    @Pattern(regexp = "^[0-9]{6}$", message = "请输入6位短信验证码")
    private String smsCode;

    private String email;

    private String oldPassword;

    @Size(min = 8, max = 20, message = "新密码长度需为8-20位")
    private String newPassword;
}
