package com.edu.aitutor.module.studystat.vo;

import java.math.BigDecimal;

/**
 * 知识点掌握度响应视图（API 文档 10.4 / 前端雷达图数据源）。
 */
public final class MasteryViews {

    private MasteryViews() {
    }

    public record MasteryItem(
            Long kpId,
            String kpName,
            Long courseId,
            Integer masteryScore,
            BigDecimal accuracyRate,
            Integer avgAnswerSeconds,
            Integer reviewCompletion,
            Integer exerciseTotal,
            Integer weakFlag
    ) {
    }
}
