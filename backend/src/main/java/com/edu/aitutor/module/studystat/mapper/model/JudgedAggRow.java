package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 「用户 × 课程」维度的已判题聚合行（日结的正确数 / 题数 / 平均用时）。
 */
@Data
public class JudgedAggRow {

    /** 学生 user_id */
    private Long userId;

    /** 课程 course.id */
    private Long courseId;

    /** 已判题条数（is_correct 0/1/2，同提交同题去重后） */
    private Long judged;

    /** 答对条数（is_correct=1） */
    private Long correct;

    /** 已判题作答的总用时（秒），用于合并两部分后算平均 */
    private Long totalSeconds;
}
