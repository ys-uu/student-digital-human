package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

import java.time.LocalDate;

/**
 * 班级内单个学生近 N 天的汇总行（教师端班级分析与预警共用）。
 */
@Data
public class StudentWindowRow {

    /** 学生 user_id */
    private Long userId;

    /** 窗口内有学习记录的天数（跨课程去重） */
    private Integer activeDays;

    /** 窗口内学习时长（分钟） */
    private Long totalMinutes;

    /** 窗口内提交作业数 */
    private Long homeworkCount;

    /** 窗口内已判题数 */
    private Long exerciseCount;

    /** 窗口内答对数 */
    private Long correctCount;

    /** 窗口内最近一次学习日期，窗口内无记录时为 null */
    private LocalDate lastDate;
}
