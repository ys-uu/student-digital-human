package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.dto.ExamPaperQuery;
import com.edu.aitutor.module.homework.service.ExamPaperService;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Course;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Detail;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Summary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/exam-papers")
public class ExamPaperController {
    private static final String LIST = "@ss.hasRole('student') and @ss.hasPerm('exam:list')";
    private final ExamPaperService service;

    public ExamPaperController(ExamPaperService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(LIST)
    public Result<PageResult<Summary>> list(@Valid @ModelAttribute ExamPaperQuery query) {
        return Result.success(service.list(SecurityUtils.currentUserId(), query));
    }

    @GetMapping("/courses")
    @PreAuthorize(LIST)
    public Result<List<Course>> courses() {
        return Result.success(service.courses(SecurityUtils.currentUserId()));
    }

    @GetMapping("/{paperId}")
    @PreAuthorize("@ss.hasRole('student') and @ss.hasPerm('exam:view')")
    public Result<Detail> detail(@PathVariable @Positive long paperId) {
        return Result.success(service.detail(SecurityUtils.currentUserId(), paperId));
    }
}
