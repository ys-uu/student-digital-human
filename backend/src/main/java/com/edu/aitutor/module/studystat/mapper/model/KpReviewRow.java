package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 「用户 × 知识点」维度的复习任务聚合行（复习完成度）。
 */
@Data
public class KpReviewRow {

    /** 学生 user_id */
    private Long userId;

    /** 知识点 id */
    private Long kpId;

    /** 该知识点复习任务总数 */
    private Long total;

    /** 已完成数（status=1） */
    private Long finished;
}
