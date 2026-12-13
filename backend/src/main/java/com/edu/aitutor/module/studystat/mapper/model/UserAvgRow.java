package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 学生掌握度平均分行（教师端预警共用）。
 */
@Data
public class UserAvgRow {

    /** 学生 user_id */
    private Long userId;

    /** 掌握度平均分 */
    private BigDecimal avgScore;
}
