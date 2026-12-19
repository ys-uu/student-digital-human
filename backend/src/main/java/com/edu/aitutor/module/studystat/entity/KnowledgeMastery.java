package com.edu.aitutor.module.studystat.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 知识点掌握度（knowledge_mastery 表）。
 *
 * <p>唯一键 uk_user_kp(user_id, kp_id)：一人一知识点一行，全量重算时 upsert 覆盖。
 * mastery_score 公式见《学情统计口径基线(成员D)》第 3 节第 9 条：
 * 正确率×0.6 + 复习完成度×0.2 + 练习量系数×0.2（20 题封顶），取整 0～100。</p>
 */
@Data
public class KnowledgeMastery {

    /** 主键 */
    private Long id;

    /** 学生 user_id */
    private Long userId;

    /** 知识点 knowledge_point.id */
    private Long kpId;

    /** 冗余课程 course.id */
    private Long courseId;

    /** 掌握度综合得分（0～100） */
    private Integer masteryScore;

    /** 练习正确率（百分比，保留 2 位），无已判题时不建行 */
    private BigDecimal accuracyRate;

    /** 平均作答用时（秒） */
    private Integer avgAnswerSeconds;

    /** 复习完成度（0～100） */
    private Integer reviewCompletion;

    /** 累计已判题练习数 */
    private Integer exerciseTotal;

    /** 是否薄弱点：mastery_score < knowledge_point.mastery_threshold */
    private Integer weakFlag;

    /** 最近一次计算时间 */
    private LocalDateTime lastCalcAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}
