package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.service.HomeworkWrongService;
import com.edu.aitutor.module.homework.vo.HomeworkViews.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class HomeworkWrongController {
    private static final String READ = "@ss.hasRole('student') and @ss.hasPerm('homework:view')";
    private static final String WRITE = "@ss.hasRole('student') and @ss.hasPerm('homework:submit')";
    private final HomeworkWrongService service;

    public HomeworkWrongController(HomeworkWrongService service) {
        this.service = service;
    }

    @GetMapping("/wrong-book")
    @PreAuthorize(READ)
    public Result<PageResult<WrongItem>> list(@RequestParam(name = "course_id", required = false) @Positive Long course,
                                             @RequestParam(name = "kp_id", required = false) @Positive Long kp,
                                             @RequestParam(name = "mastery_status", required = false) @Min(0) @Max(2) Integer mastery,
                                             @RequestParam(defaultValue = "1") @Min(1) int page,
                                             @RequestParam(name = "page_size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.list(user(), course, kp, mastery, page, size));
    }

    @GetMapping("/wrong-book/stats")
    @PreAuthorize(READ)
    public Result<WrongStats> stats(@RequestParam(name = "course_id", required = false) @Positive Long course,
                                    @RequestParam(name = "kp_id", required = false) @Positive Long kp) {
        return Result.success(service.stats(user(), course, kp));
    }

    @OperationLog(title = "标记错题", businessType = BusinessType.UPDATE)
    @PostMapping("/wrong-book/{id}/resolve")
    @PreAuthorize(WRITE)
    public Result<Void> resolve(@PathVariable @Positive long id) {
        service.resolve(user(), id);
        return Result.success(null);
    }

    @OperationLog(title = "更新错题复习状态", businessType = BusinessType.UPDATE)
    @PatchMapping("/wrong-book/{id}/mastery")
    @PreAuthorize(WRITE)
    public Result<Void> mastery(@PathVariable @Positive long id, @Valid @RequestBody Mastery form) {
        service.setMastery(user(), id, form.status());
        return Result.success(null);
    }

    public record Mastery(@NotNull @Min(0) @Max(2) Integer status) {}

    private long user() {
        return SecurityUtils.currentUserId();
    }

    @GetMapping("/wrong-book/topics")
    @PreAuthorize(READ)
    public Result<List<Topic>> topics() {
        return Result.success(service.topics(user()));
    }

    @GetMapping("/questions/{id}/similar")
    @PreAuthorize(READ)
    public Result<Map<String, List<PracticeItem>>> similar(@PathVariable @Positive long id,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) int limit) {
        return Result.success(Map.of("list", service.practice(user(), id, true, limit)));
    }

    @GetMapping("/questions/{id}/retry")
    @PreAuthorize(READ)
    public Result<List<PracticeItem>> retry(@PathVariable @Positive long id) {
        return Result.success(service.practice(user(), id, false, 1));
    }

    public record PracticeForm(@JsonProperty("question_id") @NotNull @Positive Long questionId,
                               @JsonProperty("user_answer") @NotBlank @Size(max = 10000) String userAnswer) {}

    @PostMapping("/questions/{id}/practice")
    @OperationLog(title = "提交错题练习", businessType = BusinessType.INSERT, saveParam = false)
    @PreAuthorize(WRITE)
    public Result<PracticeResult> practice(@PathVariable @Positive long id, @Valid @RequestBody PracticeForm form) {
        return Result.success(service.submitPractice(user(), id, form.questionId(), form.userAnswer()));
    }
}
