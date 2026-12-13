package com.edu.aitutor.module.studystat.vo;

import java.time.LocalDate;

/**
 * 学生学情统计接口的响应视图（API 文档第 10 章）。
 */
public final class StudyStatViews {

    private StudyStatViews() {
    }

    /** 10.1 今日学习指标（跨课程合并） */
    public record TodayStat(
            LocalDate statDate,
            Integer effectiveMinutes,
            Integer qaCount,
            Integer homeworkCount,
            Integer exerciseCount,
            Integer correctCount,
            Double correctRate,
            Integer focusScore,
            Integer reviewFinished,
            Integer avgAnswerSeconds
    ) {
    }

    /** 10.2 每日学习趋势单行（含正确率） */
    public record DailyStat(
            LocalDate statDate,
            Integer effectiveMinutes,
            Integer qaCount,
            Integer homeworkCount,
            Integer exerciseCount,
            Integer correctCount,
            Double correctRate,
            Integer reviewFinished,
            Integer avgAnswerSeconds
    ) {
    }

    /** 10.3 累计学习指标 */
    public record TotalStat(
            Long totalMinutes,
            Long totalQa,
            Long totalHomework,
            Long totalExercise,
            Long totalCorrect,
            Double correctRate,
            Integer currentStreakDays
    ) {
    }

    /** 学生所属课程选项（学情页「按课程切换」下拉） */
    public record CourseOption(
            Long courseId,
            String courseName,
            String className,
            String academicTerm
    ) {
    }
}
