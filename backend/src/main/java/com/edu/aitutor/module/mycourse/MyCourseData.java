package com.edu.aitutor.module.mycourse;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 我的课程视图数据。
 *
 * <p>courseId 统一指向开课记录 course.id；所有指标均为当前登录学生本人的数据，
 * 数据来源为既有表（course / class_member / chapter / knowledge_point / study_plan /
 * review_reminder / homework / homework_submission / study_stat_daily / knowledge_mastery），
 * 不新增表、不写库。</p>
 */
public final class MyCourseData {
    private MyCourseData() {
    }

    /** 我的课程列表项：课程基础信息 + 该学生在课程内的学习数据 */
    public record CourseCard(
            Long courseId,
            String courseName,
            String courseCode,
            String className,
            Long classId,
            String teacherName,
            String academicTerm,
            BigDecimal credit,
            Integer subjectType,
            Long chapterCount,
            Long knowledgePointCount,
            Long studyMinutes,
            Integer masteryRate,
            Long planCount,
            Long planItemCount,
            Long planFinishedCount,
            Long pendingTaskCount,
            Long overdueTaskCount,
            Long homeworkCount,
            Long homeworkDoneCount) {
    }

    /** 章节维度：知识点数与该学生在该章节的掌握度 */
    public record ChapterStat(
            Long chapterId,
            String chapterName,
            Long knowledgePointCount,
            Integer masteryRate) {
    }

    /** 该课程下学生的学情计划 */
    public record PlanBrief(
            Long planId,
            Integer planType,
            String title,
            Integer itemCount,
            Integer finishedCount,
            Integer progress,
            Integer status) {
    }

    /** 该课程下的作业与本人提交状态（submitStatus：0 未提交 / 1 已提交 / 2 已批改） */
    public record HomeworkBrief(
            Long homeworkId,
            String title,
            LocalDateTime deadline,
            Integer submitStatus,
            Integer totalScore) {
    }

    /** 课程学习详情：概览 + 章节掌握度 + 计划 + 作业 */
    public record CourseDetail(
            CourseCard course,
            Integer weekMinutes,
            Integer retention,
            List<ChapterStat> chapters,
            List<PlanBrief> plans,
            List<HomeworkBrief> homework) {
    }
}
