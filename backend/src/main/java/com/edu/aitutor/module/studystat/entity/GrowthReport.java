package com.edu.aitutor.module.studystat.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 成长报告（growth_report 表）。
 *
 * <p>唯一键 uk_user_period(user_id, report_type, period_start)：
 * 同一学生同一周期只有一份，重复生成走 upsert 更新同一行。
 * JSON 字段（radar_data / weak_subjects / trend_data）在库中为字符串，
 * 出入库由 service 层做解析与序列化。</p>
 */
@Data
public class GrowthReport {

    /** 主键 */
    private Long id;

    /** 学生 user_id */
    private Long userId;

    /** 报告类型：1 周报，2 月报（一期仅支持周报） */
    private Integer reportType;

    /** 统计周期开始日期（周报 = 周一） */
    private LocalDate periodStart;

    /** 统计周期结束日期（周报 = 周日） */
    private LocalDate periodEnd;

    /** 周期内总学习时长（分钟） */
    private Integer totalMinutes;

    /** 雷达图五维得分 JSON：专注力 / 坚持度 / 掌握度 / 作业完成 / 复习巩固 */
    private String radarData;

    /** 薄弱知识点列表 JSON */
    private String weakSubjects;

    /** 按日趋势 JSON */
    private String trendData;

    /** 学情诊断结论 */
    private String diagnosis;

    /** 个性化提升建议（一行一条） */
    private String suggestions;

    /** 生成方式：1 系统生成，2 教师补充 */
    private Integer generateType;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}
