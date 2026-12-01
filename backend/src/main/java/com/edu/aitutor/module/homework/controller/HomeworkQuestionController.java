package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Import;
import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.service.HomeworkQuestionService;
import com.edu.aitutor.module.homework.vo.HomeworkViews.BankQuestion;
import com.edu.aitutor.module.homework.vo.HomeworkViews.ImportResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/teacher/questions")
public class HomeworkQuestionController {
    private static final String READ = "@ss.hasRole('teacher') and @ss.hasPerm('question:list')";
    private static final String WRITE = "@ss.hasRole('teacher') and @ss.hasPerm('question:create')";
    private final HomeworkQuestionService service;

    public HomeworkQuestionController(HomeworkQuestionService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(READ)
    public Result<PageResult<BankQuestion>> list(@RequestParam("course_id") @Positive long course,
                                                 @RequestParam(defaultValue = "1") @Min(1) int page,
                                                 @RequestParam(name = "page_size", defaultValue = "20")
                                                 @Min(1) @Max(100) int size) {
        return Result.success(service.list(user(), course, page, size));
    }

    @PostMapping
    @PreAuthorize(WRITE)
    public Result<Void> add(@RequestParam("course_id") @Positive long course, @Valid @RequestBody QuestionForm form) {
        service.add(user(), course, form);
        return Result.success(null);
    }

    @PostMapping("/batch-import")
    @PreAuthorize(WRITE)
    public Result<ImportResult> batch(@Valid @RequestBody Import form) {
        return Result.success(service.batch(user(), form));
    }

    @PutMapping("/{questionId}")
    @PreAuthorize(WRITE)
    public Result<Void> edit(@PathVariable @Positive long questionId, @Valid @RequestBody QuestionForm form) {
        service.edit(user(), questionId, form);
        return Result.success(null);
    }

    @DeleteMapping("/{questionId}")
    @PreAuthorize(WRITE)
    public Result<Void> delete(@PathVariable @Positive long questionId) {
        service.delete(user(), questionId);
        return Result.success(null);
    }

    private long user() {
        return SecurityUtils.currentUserId();
    }
}
