package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.service.HomeworkWrongService;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/wrong-book")
public class HomeworkWrongController {
    private static final String READ = "@ss.hasRole('student') and @ss.hasPerm('homework:view')";
    private static final String WRITE = "@ss.hasRole('student') and @ss.hasPerm('homework:submit')";
    private final HomeworkWrongService service;

    public HomeworkWrongController(HomeworkWrongService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(READ)
    public Result<PageResult<WrongItem>> list(@RequestParam(name = "course_id", required = false) @Positive Long course,
                                             @RequestParam(name = "mastery_status", required = false) @Min(0) @Max(2) Integer mastery,
                                             @RequestParam(defaultValue = "1") @Min(1) int page,
                                             @RequestParam(name = "page_size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.list(user(), course, mastery, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize(READ)
    public Result<WrongStats> stats(@RequestParam(name = "course_id", required = false) @Positive Long course) {
        return Result.success(service.stats(user(), course));
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize(WRITE)
    public Result<Void> resolve(@PathVariable @Positive long id) {
        service.resolve(user(), id);
        return Result.success(null);
    }

    @GetMapping("/{id}/similar")
    @PreAuthorize(READ)
    public Result<List<BankQuestion>> similar(@PathVariable @Positive long id) {
        return Result.success(service.similar(user(), id));
    }

    @PostMapping("/{id}/practice/{questionId}")
    @PreAuthorize(WRITE)
    public Result<AnswerResult> practice(@PathVariable @Positive long id, @PathVariable @Positive long questionId,
                                         @Valid @RequestBody Practice form) {
        return Result.success(service.practice(user(), id, questionId, form.answer()));
    }

    public record Practice(@NotBlank @Size(max = 10000) String answer) {}

    private long user() {
        return SecurityUtils.currentUserId();
    }
}
