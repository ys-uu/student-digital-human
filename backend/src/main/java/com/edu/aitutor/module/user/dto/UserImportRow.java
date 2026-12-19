package com.edu.aitutor.module.user.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * Excel 批量导入行：表头固定五列，角色填「学生/教师」，初始密码留空用系统默认值。
 */
@Data
public class UserImportRow {

    @ExcelProperty(value = "学号/工号", index = 0)
    private String userNo;

    @ExcelProperty(value = "姓名", index = 1)
    private String realName;

    @ExcelProperty(value = "角色", index = 2)
    private String role;

    @ExcelProperty(value = "手机号", index = 3)
    private String phone;

    @ExcelProperty(value = "初始密码", index = 4)
    private String initialPassword;
}
