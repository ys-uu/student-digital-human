package com.edu.aitutor.module.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员手动新增用户：创建后账号为「待激活」，用户凭学号/工号 + 初始密码激活。
 */
@Data
public class UserCreateDTO {

    @NotBlank(message = "学号/工号不能为空")
    @Size(max = 32, message = "学号/工号长度不能超过32位")
    private String userNo;

    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名长度不能超过50")
    private String realName;

    /** 1 学生，2 教师 */
    @NotNull(message = "角色不能为空")
    @Min(value = 1, message = "角色只能是学生或教师")
    @Max(value = 2, message = "角色只能是学生或教师")
    private Integer role;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /** 初始密码，留空使用系统默认初始密码 */
    @Size(min = 8, max = 20, message = "初始密码长度需为8-20位")
    private String initialPassword;
}
