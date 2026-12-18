package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 「用户 × 知识点」维度的已判题聚合行（掌握度重算）。
 */
@Data
public class KpJudgedRow {

    /** 学生 user_id */
    private Long userId;

    /** 知识点 id */
    private Long kpId;

    /** 已判题条数 */
    private Long judged;

    /** 答对条数 */
    private Long correct;

    /** 已判题作答的总用时（秒） */
    private Long totalSeconds;
}
