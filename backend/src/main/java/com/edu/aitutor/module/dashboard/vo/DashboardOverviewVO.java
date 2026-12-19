package com.edu.aitutor.module.dashboard.vo;

import lombok.Data;

import java.util.List;

/**
 * 教务数据大屏聚合返回体，按展示区块分组，前端可局部刷新。
 */
@Data
public class DashboardOverviewVO {

    /** 核心指标 */
    private Summary summary;
    /** 学生活跃趋势 */
    private List<TrendPoint> activeTrend;
    /** 知识掌握分布 */
    private List<NameValue> masteryDistribution;
    /** 课程学习排行 */
    private List<NameValue> courseRanking;
    /** 薄弱知识点排行 */
    private List<NameValue> weakPoints;
    /** 班级对比 */
    private List<ClassCompare> classCompare;
    /** 学情预警 */
    private List<WarningItem> warnings;
    /** AI 使用情况 */
    private AiUsage aiUsage;
    /** 实时动态 */
    private List<LiveEvent> liveEvents;
    /** 数据生成时间 */
    private String generatedAt;

    @Data
    public static class Summary {
        private long activeStudents;
        private long studyMinutes;
        private long qaCount;
        private double correctRate;
        private double averageMastery;
        private long aiCallCount;
        private long pendingHomework;
        /** 今日教师新布置的作业数 */
        private long todayHomework;
        /** 注册学生数 */
        private long registeredStudents;
        /** 本月新增学生数 */
        private long studentNewThisMonth;
        /** 注册教师数 */
        private long registeredTeachers;
        /** 本月新增教师数 */
        private long teacherNewThisMonth;
        /** 课程数 */
        private long courseCount;
        /** 班级数 */
        private long classCount;
        /** 今日作业应提交份数 */
        private long homeworkExpectedToday;
        /** 今日已提交份数 */
        private long homeworkSubmittedToday;
        /** 今日作业提交率（%） */
        private double homeworkSubmitRate;
        /** 待处理学情预警人数 */
        private long pendingWarnings;
    }

    @Data
    public static class TrendPoint {
        private String date;
        /** 当日活跃学生数（按学习行为去重） */
        private long activeStudents;
        /** 当日新增注册学生数 */
        private long newStudents;
    }

    @Data
    public static class NameValue {
        private String name;
        private double value;
    }

    @Data
    public static class ClassCompare {
        private String name;
        private long students;
        private long avgMinutes;
        private double avgMastery;
    }

    @Data
    public static class WarningItem {
        private String studentName;
        private String className;
        private String reason;
    }

    @Data
    public static class AiUsage {
        private long totalTokens;
        private long avgDurationMs;
        private double successRate;
        private List<NameValue> sceneDistribution;
    }

    @Data
    public static class LiveEvent {
        private String type;
        private String userName;
        private String content;
        private String time;
    }
}
