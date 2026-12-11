package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Import;
import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.dto.HomeworkForms.SharedCopy;
import com.edu.aitutor.module.homework.model.QuestionBankScope;
import com.edu.aitutor.module.homework.service.HomeworkQuestionService;
import com.edu.aitutor.module.homework.vo.HomeworkViews.BankQuestion;
import com.edu.aitutor.module.homework.vo.HomeworkViews.ImportResult;
import com.edu.aitutor.module.homework.vo.SharedQuestionViews;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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
                                                 @RequestParam(name = "custom_course", defaultValue = "false") boolean custom,
                                                 @RequestParam(defaultValue = "1") @Min(1) int page,
                                                 @RequestParam(name = "page_size", defaultValue = "20")
                                                 @Min(1) @Max(100) int size) {
        return Result.success(service.list(user(), QuestionBankScope.of(course, custom), page, size));
    }

    @GetMapping("/courses")
    @PreAuthorize(READ)
    public Result<List<SharedQuestionViews.BankCourse>> courses() {
        return Result.success(service.banks(user()));
    }

    @GetMapping("/shared/categories")
    @PreAuthorize(READ)
    public Result<List<SharedQuestionViews.Category>> sharedCategories() {
        return Result.success(service.sharedCategories());
    }

    @GetMapping("/shared")
    @PreAuthorize(READ)
    public Result<PageResult<SharedQuestionViews.Item>> shared(
            @RequestParam("course_id") @Positive long course,
            @RequestParam(name = "custom_course", defaultValue = "false") boolean custom,
            @RequestParam(required = false) @Pattern(regexp = "(course|teacher|custom):[0-9]{1,20}") String category,
            @RequestParam(name = "question_type", required = false) @Min(1) @Max(8) Integer type,
            @RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.sharedQuestions(user(), QuestionBankScope.of(course, custom), category, type, keyword, page, size));
    }

    @OperationLog(title = "从全科题库选题", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping("/shared/copy")
    @PreAuthorize(WRITE)
    public Result<SharedQuestionViews.CopyResult> copy(@Valid @RequestBody SharedCopy form) {
        return Result.success(service.copyShared(user(), form));
    }

    @OperationLog(title = "新增题目", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping
    @PreAuthorize(WRITE)
    public Result<Void> add(@RequestParam("course_id") @Positive long course,
                            @RequestParam(name = "custom_course", defaultValue = "false") boolean custom,
                            @Valid @RequestBody QuestionForm form) {
        service.add(user(), QuestionBankScope.of(course, custom), form);
        return Result.success(null);
    }

    @OperationLog(title = "批量导入题目", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping("/batch-import")
    @PreAuthorize(WRITE)
    public Result<ImportResult> batch(@Valid @RequestBody Import form) {
        return Result.success(service.batch(user(), form));
    }

    @OperationLog(title = "编辑题目", businessType = BusinessType.UPDATE, saveParam = false)
    @PutMapping("/{questionId}")
    @PreAuthorize(WRITE)
    public Result<Void> edit(@PathVariable @Positive long questionId, @Valid @RequestBody QuestionForm form) {
        service.edit(user(), questionId, form);
        return Result.success(null);
    }

    @OperationLog(title = "删除题目", businessType = BusinessType.DELETE)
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
