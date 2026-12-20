package com.edu.aitutor.module.studyplan.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studyplan.dto.PlanViewData;
import com.edu.aitutor.module.studyplan.dto.StudentOption;
import com.edu.aitutor.module.studyplan.dto.StudyPlanCreateRequest;
import com.edu.aitutor.module.studyplan.service.StudyPlanService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 学习计划 / 学习任务发布接口（接口文档 9.1 / 9.2 / 9.3，发布后自动生成记忆曲线提醒）。
 */
@Validated
@RestController
@RequestMapping("/api/v1/study-plans")
public class StudyPlanController {

    @Resource
    private StudyPlanService studyPlanService;

    @OperationLog(title = "删除学习计划", businessType = BusinessType.DELETE)
    @DeleteMapping("/{planId}")
    @PreAuthorize("@ss.hasRole('student')")
    public Result<Void> deletePlan(@PathVariable @Positive long planId) {
        studyPlanService.deletePlan(planId, SecurityUtils.currentUserId());
        return Result.success(null);
    }

    /** 9.1 我的学习计划列表 */
    @GetMapping
    @PreAuthorize("@ss.hasRole('student')")
    public Result<PageResult<PlanViewData.PlanListItem>> myPlans(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) @Min(1) @Max(3) Integer planType,
            @RequestParam(required = false) @Min(0) @Max(3) Integer status,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(studyPlanService.listMyPlans(
                SecurityUtils.currentUserId(), courseId, planType, status, page, size));
    }

    /** 学生给自己创建学习计划（9.2，既有，保持不变） */
    @OperationLog(title = "创建学习计划", businessType = BusinessType.INSERT)
    @PostMapping
    public Result<Map<String, Object>> create(@Valid @RequestBody StudyPlanCreateRequest request) {
        return Result.success(studyPlanService.publish(SecurityUtils.currentUserId(), request));
    }

    /** 9.3 学习计划详情（含任务项，校验归属） */
    @GetMapping("/{planId}")
    @PreAuthorize("@ss.hasRole('student')")
    public Result<PlanViewData.PlanDetail> planDetail(@PathVariable @Positive long planId) {
        return Result.success(studyPlanService.getPlanDetail(planId, SecurityUtils.currentUserId()));
    }

    /** 教师 / 教务发布页的学生下拉选项 */
    @GetMapping("/students")
    @PreAuthorize("@ss.hasRole('admin') or @ss.hasRole('teacher')")
    public Result<List<StudentOption>> students() {
        return Result.success(studyPlanService.listStudents());
    }

    /** 教师 / 教务给指定学生发布学习任务（教师仅限自己班级的学生） */
    @OperationLog(title = "发布学习计划", businessType = BusinessType.INSERT)
    @PostMapping("/admin/publish")
    @PreAuthorize("@ss.hasRole('admin') or @ss.hasRole('teacher')")
    public Result<Map<String, Object>> publish(@RequestParam @Positive(message = "userId 必须为正整数") Long userId,
                                               @Valid @RequestBody StudyPlanCreateRequest request) {
        return Result.success(studyPlanService.publishToStudent(userId, request));
    }

    /** 教师按班级发布学习任务：可指定班内学生子集（不传则全班），每人各建一份计划 + 记忆曲线提醒 */
    @OperationLog(title = "按班级发布学习任务", businessType = BusinessType.INSERT)
    @PostMapping("/admin/publish-to-class")
    @PreAuthorize("@ss.hasRole('teacher')")
    public Result<Map<String, Object>> publishToClass(
            @RequestParam @Positive(message = "classId 必须为正整数") Long classId,
            @RequestParam(required = false) List<@Positive Long> studentIds,
            @Valid @RequestBody StudyPlanCreateRequest request) {
        return Result.success(studyPlanService.publishToClass(classId, studentIds, request));
    }
}
