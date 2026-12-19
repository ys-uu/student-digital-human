package com.edu.aitutor.module.homework.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Answer;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Submit;
import com.edu.aitutor.module.homework.dto.HomeworkListQuery;
import com.edu.aitutor.module.homework.service.StudentHomeworkService;
import com.edu.aitutor.module.homework.service.StudentHomeworkWorkService;
import com.edu.aitutor.module.homework.vo.HomeworkListItemVO;
import com.edu.aitutor.module.homework.vo.HomeworkViews.AnswerResult;
import com.edu.aitutor.module.homework.vo.HomeworkViews.Detail;
import com.edu.aitutor.module.homework.vo.HomeworkViews.Submission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/homeworks")
public class StudentHomeworkController {

    private static final String VIEW = "@ss.hasRole('student') and @ss.hasPerm('homework:view')";
    private static final String SUBMIT = "@ss.hasRole('student') and @ss.hasPerm('homework:submit')";
    private final StudentHomeworkService homeworkService;
    private final StudentHomeworkWorkService work;

    public StudentHomeworkController(StudentHomeworkService homeworkService, StudentHomeworkWorkService work) {
        this.homeworkService = homeworkService;
        this.work = work;
    }

    @PreAuthorize("@ss.hasRole('student') and @ss.hasPerm('homework:list')")
    @GetMapping
    public Result<PageResult<HomeworkListItemVO>> list(@Valid @ModelAttribute HomeworkListQuery query) {
        return Result.success(homeworkService.list(SecurityUtils.currentUserId(), query));
    }

    @GetMapping("/{homeworkId}")
    @PreAuthorize(VIEW)
    public Result<Detail> detail(@PathVariable @Positive long homeworkId) {
        return Result.success(work.detail(SecurityUtils.currentUserId(), homeworkId));
    }

    @OperationLog(title = "开始作答", businessType = BusinessType.INSERT)
    @PostMapping("/{homeworkId}/start")
    @PreAuthorize(SUBMIT)
    public Result<Submission> start(@PathVariable @Positive long homeworkId) {
        return Result.success(work.start(SecurityUtils.currentUserId(), homeworkId));
    }

    @GetMapping("/{homeworkId}/submission")
    @PreAuthorize(VIEW)
    public Result<Submission> submission(@PathVariable @Positive long homeworkId) {
        return Result.success(work.submission(SecurityUtils.currentUserId(), homeworkId));
    }

    @OperationLog(title = "记录作答", businessType = BusinessType.UPDATE, saveParam = false)
    @PostMapping("/submissions/{submissionId}/answers")
    @PreAuthorize(SUBMIT)
    public Result<AnswerResult> answer(@PathVariable @Positive long submissionId, @Valid @RequestBody Answer form) {
        return Result.success(work.answer(SecurityUtils.currentUserId(), submissionId, form));
    }

    @OperationLog(title = "提交作业", businessType = BusinessType.INSERT, saveParam = false)
    @PostMapping("/submissions/{submissionId}/submit")
    @PreAuthorize(SUBMIT)
    public Result<Submission> submit(@PathVariable @Positive long submissionId, @Valid @RequestBody(required = false) Submit form) {
        return Result.success(work.submit(SecurityUtils.currentUserId(), submissionId, form == null ? null : form.answers()));
    }
}
