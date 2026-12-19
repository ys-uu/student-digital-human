package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 学生累计汇总行（study_stat_daily 跨课程 SUM 结果）。
 */
@Data
public class DailySumRow {

    /** 学生 user_id */
    private Long userId;

    /** 累计学习时长（分钟） */
    private Long totalMinutes;

    /** 累计答疑次数 */
    private Long totalQa;

    /** 累计提交作业数 */
    private Long totalHomework;

    /** 累计已判题数 */
    private Long totalExercise;

    /** 累计答对数 */
    private Long totalCorrect;
}
