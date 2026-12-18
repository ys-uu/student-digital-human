package com.edu.aitutor.module.studystat.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 每日学习统计（study_stat_daily 表）。
 *
 * <p>唯一键 uk_user_course_date(user_id, course_id, stat_date)：
 * 一人一课程一天一行。D 侧不写 course_id=0 的汇总行，
 * 跨课程口径由查询时 SUM 课程行得到（见《学情统计口径基线(成员D)》第 3 节第 3 条）。</p>
 */
@Data
public class StudyStatDaily {

    /** 主键 */
    private Long id;

    /** 学生 user_id */
    private Long userId;

    /** 课程 course.id（只写真实课程，不写 0 汇总行） */
    private Long courseId;

    /** 统计日期（Asia/Shanghai 自然日） */
    private LocalDate statDate;

    /** 有效学习时长（分钟）= answer_record.used_seconds 之和四舍五入 */
    private Integer effectiveMinutes;

    /** 当日答疑次数 = chat_message 学生消息数 */
    private Integer qaCount;

    /** 当日提交作业数（submit_status 2/3） */
    private Integer homeworkCount;

    /** 当日已判题作答条数（is_correct 0/1/2，同提交同题取最新） */
    private Integer exerciseCount;

    /** 其中答对条数（is_correct=1） */
    private Integer correctCount;

    /** 专注度：一期不计算，恒为 null，前端显示“—” */
    private Integer focusScore;

    /** 当日完成复习任务数（review_reminder.finished_at 落在当日） */
    private Integer reviewFinished;

    /** 已判题作答的平均用时（秒），无已判题时为 null */
    private Integer avgAnswerSeconds;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}
