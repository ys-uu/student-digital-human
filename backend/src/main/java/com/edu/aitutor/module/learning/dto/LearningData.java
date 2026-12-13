package com.edu.aitutor.module.learning.dto;

import java.util.List;

/**
 * 预习与复习（FR-05）页面视图数据。
 */
public final class LearningData {
    private LearningData() {
    }

    /** 顶栏概览：今日学习 / 待完成作业 / 连续打卡 / 掌握度 + 今日预习复习数 */
    public record Overview(
            Integer todayMinutes,
            Integer pendingHomework,
            Integer streakDays,
            Integer masteryRate,
            Integer previewPlanCount,
            Integer reviewPlanCount,
            Integer todayPreviewCount,
            Integer todayReviewCount,
            Integer overdueCount) {
    }

    /** 按计划类型聚合的今日待办行（mapper 出参，字段顺序须与 SQL 列顺序一致） */
    public record PlanTypeCount(Integer planType, Integer pendingToday, Integer overdue) {
    }

    /** 单阶段原始统计行（mapper 出参，字段顺序须与 SQL 列顺序一致） */
    public record StageRow(Integer stage, Integer total, Integer done) {
    }

    /** 记忆曲线单节点 */
    public record StageStat(Integer stage, String label, Integer total, Integer done, Integer rate) {
    }

    /** 记忆曲线：6 个节点 + 保持率 + 最需补强的阶段 */
    public record MemoryCurve(
            List<StageStat> stages,
            Integer retention,
            Integer weakestStage,
            String weakestLabel) {
    }
}
