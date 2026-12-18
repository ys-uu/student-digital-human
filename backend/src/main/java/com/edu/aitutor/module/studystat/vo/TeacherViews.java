package com.edu.aitutor.module.studystat.vo;

import java.util.List;

/**
 * 教师端学情响应视图（API 文档第 14 章）。
 */
public final class TeacherViews {

    private TeacherViews() {
    }

    /** 班级卡片 */
    public record ClassBrief(
            Long classId,
            String className,
            String college,
            String grade,
            Integer studentCount,
            Long courseCount
    ) {
    }

    /** 预警学生 */
    public record RiskStudent(
            Long userId,
            String userNo,
            String realName,
            String className,
            String signal
    ) {
    }

    /** 薄弱知识点分布 */
    public record WeakKp(
            Long kpId,
            String kpName,
            Long courseId,
            Integer weakStudents
    ) {
    }

    /** 14.1 教师工作台 */
    public record TeacherDashboard(
            Integer classCount,
            Integer studentCount,
            Integer pendingGradeCount,
            List<ClassBrief> classes,
            List<RiskStudent> riskStudents,
            List<WeakKp> weakKps
    ) {
    }

    /** 掌握度分档 */
    public record MasteryBucket(
            String label,
            Integer count
    ) {
    }

    /** 14.2 班级学情 */
    public record ClassAnalysis(
            Long classId,
            String className,
            Integer studentCount,
            Double avgMinutes,
            Double homeworkCompletionRate,
            Double avgMastery,
            List<MasteryBucket> masteryDistribution,
            Integer riskStudentCount
    ) {
    }

    /** 14.3 学生个人学情 */
    public record StudentProfile(
            Long userId,
            String userNo,
            String studentNo,
            String realName,
            String major,
            List<String> className,
            Integer todayMinutes,
            Integer weekMinutes,
            Double weekCorrectRate,
            Double avgMastery,
            Integer weakKpCount,
            Integer strongKpCount,
            Long wrongBookCount,
            Double homeworkCompletionRate,
            List<String> riskSignals
    ) {
    }
}
