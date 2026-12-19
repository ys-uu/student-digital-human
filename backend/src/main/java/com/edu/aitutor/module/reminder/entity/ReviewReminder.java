package com.edu.aitutor.module.reminder.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 复习提醒（review_reminder 表，记忆曲线）。
 * 定时任务扫描 remind_at 到期的记录，生成 notification 推送给学生。
 */
@Data
public class ReviewReminder {

    /** 主键 */
    private Long id;

    /** 关联 study_plan.id，可空 */
    private Long planId;

    /** 学生 user_id */
    private Long userId;

    /** 待复习知识点 knowledge_point.id */
    private Long kpId;

    /** 记忆曲线阶段：1 当天，2 第1天，3 第2天，4 第4天，5 第7天，6 第15天 */
    private Integer stage;

    /** 计划提醒时间 */
    private LocalDateTime remindAt;

    /** 提醒形式：考点抽背 / 概念默写 / 公式速记 */
    private String remindContent;

    /** 状态：0 待提醒，1 已完成，2 已跳过 */
    private Integer status;

    /** 实际完成时间 */
    private LocalDateTime finishedAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}
