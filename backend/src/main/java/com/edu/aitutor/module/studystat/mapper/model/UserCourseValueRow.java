package com.edu.aitutor.module.studystat.mapper.model;

import lombok.Data;

/**
 * 「用户 × 课程」维度的数值聚合行（时长 / 提交数 / 复习完成数 / 答疑数共用）。
 */
@Data
public class UserCourseValueRow {

    /** 学生 user_id */
    private Long userId;

    /** 课程 course.id */
    private Long courseId;

    /** 聚合值 */
    private Long value;
}
