package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 班级花名册行（学生基本信息）。
 */
@Data
public class RosterRow {

    /** 学生 user_id */
    private Long userId;

    /** 登录账号（学号） */
    private String userNo;

    /** 真实姓名 */
    private String realName;

    /** 档案学号 */
    private String studentNo;

    /** 专业 */
    private String major;
}
