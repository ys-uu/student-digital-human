package com.edu.aitutor.module.studyplan.dto;

import java.time.LocalDateTime;

/**
 * 学习任务（今日任务 / 完成）视图数据（接口文档 9.4 / 9.5）。
 */
public final class PlanTaskData {
    private PlanTaskData() {
    }

    /** 9.4 Mapper 直出的今日任务行（不含计算字段） */
    public record TodayTaskRow(
            Long taskId,
            Long planId,
            String planTitle,
            Long courseId,
            String courseName,
            Long kpId,
            String kpName,
            Integer stage,
            LocalDateTime remindAt,
            String remindContent,
            Integer status,
            LocalDateTime finishedAt) {
    }

    /** 9.4 今日任务输出（含阶段名与到期状态） */
    public record TodayTaskItem(
            Long taskId,
            Long planId,
            String planTitle,
            Long courseId,
            String courseName,
            Long kpId,
            String kpName,
            Integer stage,
            String stageLabel,
            LocalDateTime remindAt,
            String remindContent,
            Integer status,
            LocalDateTime finishedAt,
            Integer dueStatus) {
    }

    /** 9.5 完成任务结果 */
    public record FinishTaskResult(
            Long taskId,
            Integer status,
            LocalDateTime finishedAt,
            Boolean repeated,
            Long planId,
            Integer planProgress,
            Integer planFinishedCount) {
    }
}
