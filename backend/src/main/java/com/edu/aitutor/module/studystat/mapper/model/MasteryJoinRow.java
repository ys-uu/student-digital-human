package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 知识点掌握度与知识点表 join 行（学生列表 / 班级分布共用）。
 */
@Data
public class MasteryJoinRow {

    /** 学生 user_id（班级分布查询时为 null） */
    private Long userId;

    /** 知识点 id */
    private Long kpId;

    /** 知识点名称 */
    private String kpName;

    /** 课程 course.id */
    private Long courseId;

    /** 掌握度得分（0～100） */
    private Integer masteryScore;

    /** 正确率（百分比） */
    private BigDecimal accuracyRate;

    /** 平均作答用时（秒） */
    private Integer avgAnswerSeconds;

    /** 复习完成度（0～100） */
    private Integer reviewCompletion;

    /** 累计已判题数 */
    private Integer exerciseTotal;

    /** 薄弱标记 */
    private Integer weakFlag;

    /** 知识点达标阈值（join 而来） */
    private Integer masteryThreshold;

    /** 薄弱学生数（班级分布查询时使用） */
    private Integer weakStudents;
}
