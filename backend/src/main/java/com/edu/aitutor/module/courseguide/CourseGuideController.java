package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.courseguide.CourseGuideData.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 课程导学接口（接口文档 4.1 / 4.2 / 4.4 / 4.5 / 4.6）。
 * 仅学生可访问，courseId 指向开课记录 course.id。
 */
@Validated
@RestController
@RequestMapping("/api/v1")
public class CourseGuideController {

    private static final String STUDENT = "@ss.hasRole('student')";

    private final CourseGuideService service;

    public CourseGuideController(CourseGuideService service) {
        this.service = service;
    }

    /** 4.1 学生可浏览的开课记录列表 */
    @GetMapping("/student/courses")
    @PreAuthorize(STUDENT)
    public Result<PageResult<CourseListItem>> courses(
            @RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(required = false) @Min(1) @Max(6) Integer subjectType,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.listCourses(keyword, subjectType, page, size));
    }

    /** 4.2 课程详情 + 导学总览 */
    @GetMapping("/student/courses/{courseId}")
    @PreAuthorize(STUDENT)
    public Result<CourseDetail> detail(@PathVariable @Positive long courseId) {
        return Result.success(service.detail(courseId));
    }

    /** 4.4 章节树 */
    @GetMapping("/student/courses/{courseId}/chapters")
    @PreAuthorize(STUDENT)
    public Result<List<ChapterNode>> chapters(@PathVariable @Positive long courseId) {
        return Result.success(service.chapters(courseId));
    }

    /** 4.5 知识点列表（可按章节过滤） */
    @GetMapping("/student/courses/{courseId}/knowledge-points")
    @PreAuthorize(STUDENT)
    public Result<List<KnowledgePointItem>> knowledgePoints(
            @PathVariable @Positive long courseId,
            @RequestParam(required = false) @Positive Long chapterId) {
        return Result.success(service.knowledgePoints(courseId, chapterId));
    }

    /** 4.6 班级归属：当前学生是否在该课的开课班级 */
    @GetMapping("/student/courses/{courseId}/membership")
    @PreAuthorize(STUDENT)
    public Result<CourseMembership> membership(@PathVariable @Positive long courseId) {
        return Result.success(service.membership(courseId, SecurityUtils.currentUserId()));
    }
}
