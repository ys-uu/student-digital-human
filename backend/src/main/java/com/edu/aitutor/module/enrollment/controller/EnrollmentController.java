package com.edu.aitutor.module.enrollment.controller;

import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.*;
import com.edu.aitutor.module.enrollment.service.EnrollmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class EnrollmentController {
    private static final String ADMIN = "@ss.hasRole('admin')";
    private static final String STUDENT = "@ss.hasRole('student')";
    private static final String TEACHER = "@ss.hasRole('teacher')";
    private final EnrollmentService service;

    public EnrollmentController(EnrollmentService service) {
        this.service = service;
    }

    @GetMapping("/enrollment/colleges")
    @PreAuthorize(ADMIN + " or " + TEACHER + " or " + STUDENT)
    public Result<List<String>> colleges() {
        return Result.success(service.colleges());
    }

    @GetMapping("/admin/catalog-teachers")
    @PreAuthorize(ADMIN)
    public Result<List<CatalogTeacher>> catalogTeachers() {
        return Result.success(service.catalogTeachers());
    }

    @OperationLog(title = "设置课程老师", businessType = BusinessType.UPDATE)
    @PutMapping("/admin/course-catalog/{catalogId}/teachers")
    @PreAuthorize(ADMIN)
    public Result<Void> setTeachers(@PathVariable @Positive long catalogId, @Valid @RequestBody TeachingStaff staff) {
        service.setTeachers(catalogId, staff, SecurityUtils.currentUserId());
        return Result.success(null);
    }

    @GetMapping("/teacher/course-templates")
    @PreAuthorize(TEACHER)
    public Result<List<CourseCatalogView>> templates() {
        return Result.success(service.templates(SecurityUtils.currentUserId()));
    }

    @GetMapping("/teacher/teaching-courses")
    @PreAuthorize(TEACHER)
    public Result<List<TeachingCourse>> teachingCourses() {
        return Result.success(service.teachingCourses(SecurityUtils.currentUserId()));
    }

    @GetMapping("/admin/classes")
    @PreAuthorize(ADMIN)
    public Result<List<ClassInfo>> classes() {
        return Result.success(service.classes());
    }

    @OperationLog(title = "创建班级", businessType = BusinessType.INSERT)
    @PostMapping("/admin/classes")
    @PreAuthorize(ADMIN)
    public Result<String> createClass(@Valid @RequestBody NewClass form) {
        return Result.success(service.createClass(form, SecurityUtils.currentUserId()));
    }

    @OperationLog(title = "删除班级", businessType = BusinessType.DELETE)
    @DeleteMapping("/admin/classes/{classId}")
    @PreAuthorize(ADMIN)
    public Result<Void> deleteClass(@PathVariable @Positive long classId) {
        service.deleteClass(classId, SecurityUtils.currentUserId());
        return Result.success(null);
    }

    @GetMapping("/admin/course-catalog")
    @PreAuthorize(ADMIN)
    public Result<List<CourseCatalogView>> courseCatalog() {
        return Result.success(service.courseCatalog());
    }

    @OperationLog(title = "创建课程主档", businessType = BusinessType.INSERT)
    @PostMapping("/admin/course-catalog")
    @PreAuthorize(ADMIN)
    public Result<String> createCourseCatalog(@Valid @RequestBody NewCourseCatalog form) {
        return Result.success(service.createCourseCatalog(form, SecurityUtils.currentUserId()));
    }

    @GetMapping("/admin/courses")
    @PreAuthorize(ADMIN)
    public Result<List<CourseView>> courses() {
        return Result.success(service.courses());
    }

    @OperationLog(title = "创建开课", businessType = BusinessType.INSERT)
    @PostMapping("/admin/courses")
    @PreAuthorize(ADMIN)
    public Result<String> createCourseOffering(@Valid @RequestBody NewCourseOffering form) {
        return Result.success(service.createCourseOffering(form, SecurityUtils.currentUserId()));
    }

    @OperationLog(title = "删除课程", businessType = BusinessType.DELETE)
    @DeleteMapping("/admin/courses/{courseId}")
    @PreAuthorize(ADMIN)
    public Result<Void> deleteCourse(@PathVariable @Positive long courseId) {
        service.deleteCourse(courseId, SecurityUtils.currentUserId());
        return Result.success(null);
    }

    @OperationLog(title = "调整课程分配", businessType = BusinessType.UPDATE)
    @PutMapping("/admin/courses/{courseId}/assignment")
    @PreAuthorize(ADMIN)
    public Result<Void> assignCourse(@PathVariable @Positive long courseId, @Valid @RequestBody CourseAssignment form) {
        service.assignCourse(courseId, form, SecurityUtils.currentUserId());
        return Result.success(null);
    }

    @GetMapping("/admin/enrollment/accounts")
    @PreAuthorize(ADMIN)
    public Result<List<Account>> accounts(@RequestParam boolean teachers,
                                           @RequestParam(defaultValue = "") @Size(max = 100) String keyword) {
        return Result.success(service.accounts(teachers, keyword));
    }

    @GetMapping("/admin/classes/{classId}/students")
    @PreAuthorize(ADMIN)
    public Result<List<Account>> students(@PathVariable @Positive long classId) {
        return Result.success(service.students(classId));
    }

    @OperationLog(title = "班级分配学生", businessType = BusinessType.INSERT)
    @PostMapping("/admin/classes/{classId}/students")
    @PreAuthorize(ADMIN)
    public Result<Void> assignStudents(@PathVariable @Positive long classId, @Valid @RequestBody AssignStudents form) {
        service.assignStudents(classId, SecurityUtils.currentUserId(), form.studentIds());
        return Result.success(null);
    }

    @GetMapping("/student/classes")
    @PreAuthorize(STUDENT)
    public Result<PageResult<StudentClass>> studentClasses(
            @RequestParam(defaultValue = "") @Size(max = 100) String college,
            @RequestParam(defaultValue = "ALL") @jakarta.validation.constraints.Pattern(regexp = "ALL|JOINED|PENDING|AVAILABLE") String scope,
            @RequestParam(defaultValue = "") @Size(max = 100) String keyword,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.studentClasses(SecurityUtils.currentUserId(), keyword.strip(), college.strip(), scope, page, size));
    }

    @OperationLog(title = "申请入班", businessType = BusinessType.INSERT)
    @PostMapping("/student/classes/{classId}/join-requests")
    @PreAuthorize(STUDENT)
    public Result<RequestStatus> requestJoin(@PathVariable @Positive long classId) {
        return Result.success(service.requestJoin(classId, SecurityUtils.currentUserId()));
    }

    /** 学生凭班级号申请加入教师班级（自建课或开课班级） */
    @OperationLog(title = "凭班级号入班", businessType = BusinessType.INSERT)
    @PostMapping("/student/classes/join-by-code")
    @PreAuthorize(STUDENT)
    public Result<RequestStatus> requestJoinByCode(@Valid @RequestBody JoinByCode form) {
        return Result.success(service.requestJoinByCode(form.classCode(), SecurityUtils.currentUserId()));
    }

    @GetMapping("/teacher/class-join-requests/summary")
    @PreAuthorize(TEACHER)
    public Result<PendingSummary> pendingSummary() {
        return Result.success(service.pendingSummary(SecurityUtils.currentUserId()));
    }

    @GetMapping("/teacher/class-join-requests")
    @PreAuthorize(TEACHER)
    public Result<PageResult<PendingApplication>> pending(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "page_size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return Result.success(service.pending(SecurityUtils.currentUserId(), page, size));
    }

    @OperationLog(title = "审批入班申请", businessType = BusinessType.UPDATE)
    @PutMapping("/teacher/class-join-requests/{requestId}")
    @PreAuthorize(TEACHER)
    public Result<Void> review(@PathVariable @Positive long requestId, @Valid @RequestBody Review form) {
        service.review(requestId, SecurityUtils.currentUserId(), form.decision());
        return Result.success(null);
    }

    /** 当前教师负责的班级列表（按班级发布学习任务时选择） */
    @GetMapping("/teacher/classes")
    @PreAuthorize(TEACHER)
    public Result<List<TeacherClassView>> teacherClasses() {
        return Result.success(service.teacherClasses(SecurityUtils.currentUserId()));
    }

    /** 当前教师查看自己负责班级的学生列表 */
    @GetMapping("/teacher/classes/{classId}/students")
    @PreAuthorize(TEACHER)
    public Result<List<Account>> teacherClassStudents(@PathVariable @Positive long classId) {
        return Result.success(service.teacherClassStudents(SecurityUtils.currentUserId(), classId));
    }

    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public Result<Void> invalidInput() {
        return Result.error(ErrorCode.PARAM_ERROR, "请检查课程班级请求的参数格式和取值");
    }
}
