package com.edu.aitutor.module.studystat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studystat.service.MasteryService;
import com.edu.aitutor.module.studystat.vo.MasteryViews.MasteryItem;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 知识点掌握度（API 文档 10.4，前端雷达图数据源）。
 */
@RestController
@RequestMapping("/api/v1")
public class MasteryController {

    private static final String STUDENT = "@ss.hasRole('student')";

    private final MasteryService service;

    public MasteryController(MasteryService service) {
        this.service = service;
    }

    /** 掌握度列表：course_id / weak_only 可选过滤，用户 ID 取自 JWT */
    @GetMapping("/mastery")
    @PreAuthorize(STUDENT)
    public Result<List<MasteryItem>> list(
            @RequestParam(name = "course_id", required = false) @Positive Long courseId,
            @RequestParam(name = "weak_only", required = false) Boolean weakOnly) {
        return Result.success(service.list(SecurityUtils.currentUserId(), courseId, weakOnly));
    }
}
