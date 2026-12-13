package com.edu.aitutor.module.studystat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studystat.service.TeacherAnalyticsService;
import com.edu.aitutor.module.studystat.vo.TeacherViews.ClassAnalysis;
import com.edu.aitutor.module.studystat.vo.TeacherViews.StudentProfile;
import com.edu.aitutor.module.studystat.vo.TeacherViews.TeacherDashboard;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 教师端学情（API 文档 14.1 工作台 / 14.2 班级学情 / 14.3 学生个人学情）。
 *
 * <p>类放在 module/studystat（《基线》第 4 节隔离约束）：URL 虽在 /api/v1/teacher/*，
 * 但不进 module/teacher 包，避免与 TeacherWorkbenchService 的大屏 Kafka 逻辑耦合。</p>
 */
@RestController
@RequestMapping("/api/v1")
public class TeacherAnalyticsController {

    private static final String TEACHER = "@ss.hasRole('teacher')";

    private final TeacherAnalyticsService service;

    public TeacherAnalyticsController(TeacherAnalyticsService service) {
        this.service = service;
    }

    /** 14.1 教师工作台：任课班级概览、待批改、预警学生、薄弱知识点 */
    @GetMapping("/teacher/dashboard")
    @PreAuthorize(TEACHER)
    public Result<TeacherDashboard> dashboard() {
        return Result.success(service.dashboard(SecurityUtils.currentUserId()));
    }

    /** 14.2 班级学情：非任课教师 / 非班主任服务端拒绝 */
    @GetMapping("/teacher/classes/{classId}/analysis")
    @PreAuthorize(TEACHER)
    public Result<ClassAnalysis> classAnalysis(@PathVariable @Positive Long classId) {
        return Result.success(service.classAnalysis(SecurityUtils.currentUserId(), classId));
    }

    /** 14.3 学生个人学情：仅该学生的任课教师 / 班主任可看 */
    @GetMapping("/teacher/students/{userId}/profile")
    @PreAuthorize(TEACHER)
    public Result<StudentProfile> studentProfile(@PathVariable @Positive Long userId) {
        return Result.success(service.studentProfile(SecurityUtils.currentUserId(), userId));
    }
}
