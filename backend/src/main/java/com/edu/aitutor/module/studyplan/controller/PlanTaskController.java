package com.edu.aitutor.module.studyplan.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData.FinishTaskResult;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData.TodayTaskItem;
import com.edu.aitutor.module.studyplan.service.PlanTaskService;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 今日任务与任务完成接口（接口文档 9.4 / 9.5）。
 */
@Validated
@RestController
@RequestMapping("/api/v1/plan-tasks")
public class PlanTaskController {

    @Resource
    private PlanTaskService planTaskService;

    /** 9.4 今日任务：今日/逾期未完成 + 今日已完成 */
    @GetMapping("/today")
    @PreAuthorize("@ss.hasRole('student')")
    public Result<List<TodayTaskItem>> today() {
        return Result.success(planTaskService.today(SecurityUtils.currentUserId()));
    }

    /** 9.5 完成任务（校验本人归属，重复提交保持同一完成状态） */
    @OperationLog(title = "完成学习任务", businessType = BusinessType.UPDATE)
    @PostMapping("/{taskId}/finish")
    @PreAuthorize("@ss.hasRole('student')")
    public Result<FinishTaskResult> finish(@PathVariable @Positive long taskId) {
        return Result.success(planTaskService.finish(taskId, SecurityUtils.currentUserId()));
    }
}
