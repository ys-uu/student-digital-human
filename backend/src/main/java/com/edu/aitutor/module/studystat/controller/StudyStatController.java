package com.edu.aitutor.module.studystat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studystat.service.DailyStatService;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.CourseOption;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.DailyStat;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.TodayStat;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.TotalStat;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 学生学情统计（API 文档 10.1 今日 / 10.2 每日趋势 / 10.3 累计）。
 *
 * <p>鉴权（《学情统计口径基线(成员D)》5.1）：只校验学生角色，
 * 用户 ID 一律取自 JWT，不接收前端传 userId，杜绝越权看别人数据。</p>
 */
@RestController
@RequestMapping("/api/v1")
public class StudyStatController {

    private static final String STUDENT = "@ss.hasRole('student')";

    private final DailyStatService service;

    public StudyStatController(DailyStatService service) {
        this.service = service;
    }

    /** 10.1 今日学习指标（缺省跨课程，可按课程过滤） */
    @GetMapping("/study-stats/today")
    @PreAuthorize(STUDENT)
    public Result<TodayStat> today(
            @RequestParam(name = "course_id", required = false) @Positive Long courseId) {
        return Result.success(service.today(SecurityUtils.currentUserId(), courseId));
    }

    /** 学生所属课程列表（学情页课程切换下拉） */
    @GetMapping("/study-stats/courses")
    @PreAuthorize(STUDENT)
    public Result<List<CourseOption>> courses() {
        return Result.success(service.studentCourses(SecurityUtils.currentUserId()));
    }

    /** 10.2 每日学习趋势：start/end 缺省近 7 天 */
    @GetMapping("/study-stats/daily")
    @PreAuthorize(STUDENT)
    public Result<List<DailyStat>> daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(name = "course_id", required = false) @Positive Long courseId) {
        return Result.success(service.daily(SecurityUtils.currentUserId(), start, end, courseId));
    }

    /** 10.3 累计学习指标 */
    @GetMapping("/study-stats/total")
    @PreAuthorize(STUDENT)
    public Result<TotalStat> total(
            @RequestParam(name = "course_id", required = false) @Positive Long courseId) {
        return Result.success(service.total(SecurityUtils.currentUserId(), courseId));
    }
}
