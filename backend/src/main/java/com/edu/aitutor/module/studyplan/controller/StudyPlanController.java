package com.edu.aitutor.module.studyplan.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studyplan.dto.StudentOption;
import com.edu.aitutor.module.studyplan.dto.StudyPlanCreateRequest;
import com.edu.aitutor.module.studyplan.service.StudyPlanService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 学习计划 / 学习任务发布接口（接口文档 9.2，发布后自动生成记忆曲线提醒）。
 */
@Validated
@RestController
@RequestMapping("/api/v1/study-plans")
public class StudyPlanController {

    @Resource
    private StudyPlanService studyPlanService;

    /** 学生给自己创建学习计划 */
    @PostMapping
    public Result<Map<String, Object>> create(@Valid @RequestBody StudyPlanCreateRequest request) {
        return Result.success(studyPlanService.publish(SecurityUtils.currentUserId(), request));
    }

    /** 教师 / 教务发布页的学生下拉选项 */
    @GetMapping("/students")
    @PreAuthorize("@ss.hasRole('admin') or @ss.hasRole('teacher')")
    public Result<List<StudentOption>> students() {
        return Result.success(studyPlanService.listStudents());
    }

    /** 教师 / 教务给指定学生发布学习任务 */
    @PostMapping("/admin/publish")
    @PreAuthorize("@ss.hasRole('admin') or @ss.hasRole('teacher')")
    public Result<Map<String, Object>> publish(@RequestParam @Positive(message = "userId 必须为正整数") Long userId,
                                               @Valid @RequestBody StudyPlanCreateRequest request) {
        return Result.success(studyPlanService.publish(userId, request));
    }
}
