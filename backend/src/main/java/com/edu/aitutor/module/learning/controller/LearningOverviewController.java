package com.edu.aitutor.module.learning.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.learning.dto.LearningData;
import com.edu.aitutor.module.learning.service.LearningOverviewService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 预习与复习（FR-05）页面聚合接口，纯只读。
 */
@Validated
@RestController
@RequestMapping("/api/v1/student/learning")
public class LearningOverviewController {

    @Resource
    private LearningOverviewService learningService;

    /** 顶栏概览：今日学习 / 待完成作业 / 连续打卡 / 掌握度 / 今日预习复习数 */
    @GetMapping("/overview")
    @PreAuthorize("@ss.hasRole('student')")
    public Result<LearningData.Overview> overview() {
        return Result.success(learningService.overview(SecurityUtils.currentUserId()));
    }

    /** 记忆曲线：6 个复习节点完成率 + 保持率 + 最需补强阶段 */
    @GetMapping("/memory-curve")
    @PreAuthorize("@ss.hasRole('student')")
    public Result<LearningData.MemoryCurve> memoryCurve() {
        return Result.success(learningService.memoryCurve(SecurityUtils.currentUserId()));
    }
}
