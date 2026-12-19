package com.edu.aitutor.module.studyplan.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学习计划（study_plan 表）。
 *
 * <p>发布学习任务时写入本表，具体知识点任务项以 review_reminder 记录承载（一个知识点生成 6 个记忆曲线阶段）。</p>
 */
@Data
public class StudyPlan {

    /** 主键 */
    private Long id;

    /** 学生 user_id */
    private Long userId;

    /** 关联 course.id，可空 */
    private Long courseId;

    /** 关联教师自建课 teacher_custom_course.id，可空；与 courseId 二选一 */
    private Long customCourseId;

    /** 类型：1 预习，2 复习，3 备考 */
    private Integer planType;

    /** 计划标题 */
    private String title;

    /** 来源：1 系统生成，2 手动创建 */
    private Integer sourceType;

    /** 开始日期 */
    private LocalDate startDate;

    /** 结束日期，可空 */
    private LocalDate endDate;

    /** 状态：0 未开始，1 进行中，2 已完成，3 已过期 */
    private Integer status;

    /** 完成进度（0～100） */
    private Integer progress;

    /** 任务项总数（= 生成的 review_reminder 条数） */
    private Integer itemCount;

    /** 已完成任务项数 */
    private Integer finishedCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}
