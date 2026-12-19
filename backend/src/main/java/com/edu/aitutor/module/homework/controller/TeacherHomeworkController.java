package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Form;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Grade;
import com.edu.aitutor.module.homework.service.TeacherHomeworkService;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class TeacherHomeworkController {
    private static final String TEACHER = "@ss.hasRole('teacher') and @ss.hasPerm(";
    private final TeacherHomeworkService service;

    public TeacherHomeworkController(TeacherHomeworkService service) {
        this.service = service;
    }

    @GetMapping("/teacher/homeworks/courses")
    @PreAuthorize(TEACHER + "'homework:list')")
    public Result<List<Course>> courses() {
        return Result.success(service.courses(user()));
    }

    @GetMapping("/teacher/homeworks")
    @PreAuthorize(TEACHER + "'homework:list')")
    public Result<PageResult<Summary>> list(
            @RequestParam(name = "course_id", required = false) @Positive Long courseId,
            @RequestParam(required = false) Boolean completed,
            @RequestParam(defaultValue = "1") @Min(1) int page,
                                            @RequestParam(name = "page_size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.list(user(), page, size, courseId, completed));
    }

    @GetMapping("/teacher/homeworks/{homeworkId}")
    @PreAuthorize(TEACHER + "'homework:view')")
    public Result<Detail> detail(@PathVariable @Positive long homeworkId) {
        return Result.success(service.detail(user(), homeworkId));
    }

    @OperationLog(title = "发布作业", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping("/homeworks")
    @PreAuthorize(TEACHER + "'homework:create')")
    public Result<Detail> publish(@Valid @RequestBody Form form) {
        return Result.success(service.publish(user(), form));
    }

    @OperationLog(title = "编辑作业", businessType = BusinessType.UPDATE, saveParam = false)
    @PutMapping("/teacher/homeworks/{homeworkId}")
    @PreAuthorize(TEACHER + "'homework:update')")
    public Result<Detail> edit(@PathVariable @Positive long homeworkId, @Valid @RequestBody Form form) {
        return Result.success(service.edit(user(), homeworkId, form));
    }

    @OperationLog(title = "删除作业", businessType = BusinessType.DELETE)
    @DeleteMapping("/teacher/homeworks/{homeworkId}")
    @PreAuthorize(TEACHER + "'homework:delete')")
    public Result<Void> archive(@PathVariable @Positive long homeworkId) {
        service.archive(user(), homeworkId);
        return Result.success(null);
    }

    @GetMapping("/teacher/homeworks/{homeworkId}/submissions")
    @PreAuthorize(TEACHER + "'homework:grade')")
    public Result<PageResult<Submission>> submissions(@PathVariable @Positive long homeworkId,
                                                       @RequestParam(defaultValue = "true") boolean completed,
                                                       @RequestParam(defaultValue = "1") @Min(1) int page,
                                                       @RequestParam(name = "page_size", defaultValue = "20")
                                                       @Min(1) @Max(100) int size) {
        return Result.success(service.submissions(user(), homeworkId, page, size, completed));
    }

    @GetMapping("/teacher/homeworks/submissions/{submissionId}")
    @PreAuthorize(TEACHER + "'homework:grade')")
    public Result<Review> review(@PathVariable @Positive long submissionId) {
        return Result.success(service.review(user(), submissionId));
    }

    @OperationLog(title = "批改作业", businessType = BusinessType.UPDATE, saveParam = false)
    @PatchMapping("/homeworks/submissions/{submissionId}/grade")
    @PreAuthorize(TEACHER + "'homework:grade')")
    public Result<Review> grade(@PathVariable @Positive long submissionId, @Valid @RequestBody Grade form) {
        return Result.success(service.grade(user(), submissionId, form));
    }

    @GetMapping("/teacher/homeworks/{homeworkId}/stats")
    @PreAuthorize(TEACHER + "'homework:view')")
    public Result<Statistics> stats(@PathVariable @Positive long homeworkId) {
        return Result.success(service.stats(user(), homeworkId));
    }

    private long user() {
        return SecurityUtils.currentUserId();
    }
}
