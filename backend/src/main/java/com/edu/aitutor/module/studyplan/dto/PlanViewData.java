package com.edu.aitutor.module.studyplan.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学习计划视图数据（接口文档 9.1 列表、9.3 详情）。
 */
public final class PlanViewData {
    private PlanViewData() {
    }

    /** 9.1 计划列表项 */
    public record PlanListItem(
            Long planId,
            Long courseId,
            String courseName,
            Integer planType,
            String title,
            Integer sourceType,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            Integer progress,
            Integer itemCount,
            Integer finishedCount,
            LocalDateTime createTime) {
    }

    /** 9.3 计划详情（含任务项） */
    public record PlanDetail(
            Long planId,
            Long courseId,
            String courseName,
            Integer planType,
            String title,
            Integer sourceType,
            LocalDate startDate,
            LocalDate endDate,
            Integer status,
            Integer progress,
            Integer itemCount,
            Integer finishedCount,
            LocalDateTime createTime,
            List<PlanTaskItem> planTasks) {
    }

    /** 计划详情中的任务项（一条 review_reminder + 知识点名） */
    public record PlanTaskItem(
            Long taskId,
            Long kpId,
            String kpName,
            Integer stage,
            String stageLabel,
            LocalDateTime remindAt,
            String remindContent,
            Integer status,
            LocalDateTime finishedAt) {
    }
}
