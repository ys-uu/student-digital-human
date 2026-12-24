package com.edu.aitutor.module.course;

import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.course.CourseData.CustomCourse;
import com.edu.aitutor.module.course.CourseData.CustomCourseOverview;
import com.edu.aitutor.module.course.CourseData.CourseCursorPage;
import com.edu.aitutor.module.course.CourseData.CourseSearchPage;
import com.edu.aitutor.module.course.CourseData.NewCourse;
import com.edu.aitutor.module.course.CourseData.Publication;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import com.edu.aitutor.module.course.CourseData.Reaction;
import com.edu.aitutor.module.course.CourseData.ReactionType;
import com.edu.aitutor.module.course.CourseData.StudentCustomCourse;
import com.edu.aitutor.module.course.CourseData.UpdateCourse;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.CustomClassView;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.NewCustomClass;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CourseController {
    private static final String TEACHER = "@ss.hasRole('teacher')";
    private static final String STUDENT = "@ss.hasRole('student')";
    private final CourseService courses;

    public CourseController(CourseService courses) {
        this.courses = courses;
    }

    // ===== 【4.1 推荐接口｜开始】 ===== 学生请求推荐时，按登录学生和可选的学科筛选条件获取课程。
    @GetMapping("/student/custom-courses/recommendations")
    @PreAuthorize(STUDENT)
    public Result<List<PublishedCourse>> recommendations(@RequestParam(required = false) @Min(1) @Max(6) Integer subjectType) {
        return Result.success(courses.recommendations(SecurityUtils.currentUserId(), subjectType));
    }
    // ===== 【4.1 推荐接口｜结束】 =====

    @GetMapping("/student/custom-courses/search")
    @PreAuthorize(STUDENT)
    public Result<CourseSearchPage> searchPublishedCourses(@RequestParam @NotBlank @Size(max = 100) String keyword,
                                                           @RequestParam(required = false) @Min(1) @Max(6) Integer subjectType,
                                                           @RequestParam(defaultValue = "0") @Min(0) @Max(100) int page,
                                                           @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return Result.success(courses.searchPublishedCourses(SecurityUtils.currentUserId(), keyword, subjectType, page, size));
    }

    @GetMapping("/student/custom-courses/search/cursor")
    @PreAuthorize(STUDENT)
    public Result<CourseCursorPage> searchPublishedCoursesAfter(
            @RequestParam @NotBlank @Size(max = 100) String keyword,
            @RequestParam(required = false) @Min(1) @Max(6) Integer subjectType,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 8192) String cursor) {
        return Result.success(courses.searchPublishedCoursesAfter(SecurityUtils.currentUserId(), keyword,
                subjectType, size, cursor));
    }

    @OperationLog(title = "关闭课程搜索游标", businessType = BusinessType.DELETE)
    @DeleteMapping("/student/custom-courses/search/cursor")
    @PreAuthorize(STUDENT)
    public Result<Void> closePublishedCourseSearchCursor(@RequestParam @NotBlank @Size(max = 8192) String cursor) {
        courses.closePublishedCourseSearchCursor(SecurityUtils.currentUserId(), cursor);
        return Result.success(null);
    }

    @GetMapping("/student/custom-courses/suggestions")
    @PreAuthorize(STUDENT)
    public Result<List<String>> suggestPublishedCourses(@RequestParam @NotBlank @Size(max = 100) String keyword,
                                                        @RequestParam(required = false) @Min(1) @Max(6) Integer subjectType) {
        return Result.success(courses.suggestPublishedCourses(SecurityUtils.currentUserId(), keyword, subjectType));
    }

    /** 学生按课程名称或课程号查找教师自建课程，并查看可申请加入的班级 */
    @GetMapping("/student/custom-courses/discover")
    @PreAuthorize(STUDENT)
    public Result<List<StudentCustomCourse>> discoverCustomCourses(@RequestParam @NotBlank @Size(max = 100) String keyword) {
        return Result.success(courses.discoverCustomCourses(SecurityUtils.currentUserId(), keyword));
    }

    @GetMapping("/student/custom-courses/{courseId}")
    @PreAuthorize(STUDENT)
    public Result<PublishedCourse> publishedCourse(@PathVariable @Positive long courseId) {
        return Result.success(courses.publishedCourse(SecurityUtils.currentUserId(), courseId));
    }

    @GetMapping("/student/custom-courses/selected")
    @PreAuthorize(STUDENT)
    public Result<List<PublishedCourse>> selectedCourses() {
        return Result.success(courses.selectedCourses(SecurityUtils.currentUserId()));
    }

    @OperationLog(title = "更新课程互动状态", businessType = BusinessType.UPDATE)
    @PutMapping("/student/custom-courses/{courseId}/reactions/{type}")
    @PreAuthorize(STUDENT)
    public Result<PublishedCourse> react(@PathVariable @Positive long courseId, @PathVariable ReactionType type,
                                         @Valid @RequestBody Reaction reaction) {
        return Result.success(courses.react(SecurityUtils.currentUserId(), courseId, type, reaction));
    }

    @OperationLog(title = "创建自建课程", businessType = BusinessType.INSERT)
    @PostMapping("/courses")
    @PreAuthorize(TEACHER)
    public Result<CustomCourse> create(@Valid @RequestBody NewCourse form) {
        return Result.success(courses.create(SecurityUtils.currentUserId(), form));
    }

    @GetMapping("/teacher/custom-courses")
    @PreAuthorize(TEACHER)
    public Result<List<CustomCourseOverview>> customCourses(@RequestParam(defaultValue = "false") boolean all) {
        return Result.success(courses.customCourses(SecurityUtils.currentUserId(), all));
    }

    /** 自建课的教学班列表：教师通过班级组织学生、查看班级号与学生数 */
    @GetMapping("/teacher/custom-courses/{courseId}/classes")
    @PreAuthorize(TEACHER)
    public Result<List<CustomClassView>> customCourseClasses(@PathVariable @Positive long courseId) {
        return Result.success(courses.customCourseClasses(SecurityUtils.currentUserId(), courseId));
    }

    /** 为自建课创建教学班，自动生成班级号供学生凭号加入 */
    @OperationLog(title = "创建教学班", businessType = BusinessType.INSERT)
    @PostMapping("/teacher/custom-courses/{courseId}/classes")
    @PreAuthorize(TEACHER)
    public Result<CustomClassView> createCustomClass(@PathVariable @Positive long courseId,
                                                     @Valid @RequestBody NewCustomClass form) {
        return Result.success(courses.createCustomClass(SecurityUtils.currentUserId(), courseId, form));
    }

    @OperationLog(title = "编辑自建课程", businessType = BusinessType.UPDATE)
    @PutMapping("/teacher/custom-courses/{courseId}")
    @PreAuthorize(TEACHER)
    public Result<CustomCourse> updateCustomCourse(@PathVariable @Positive long courseId,
                                                    @Valid @RequestBody UpdateCourse form) {
        return Result.success(courses.updateCustomCourse(SecurityUtils.currentUserId(), courseId, form));
    }

    @OperationLog(title = "更新课程发布状态", businessType = BusinessType.UPDATE)
    @PutMapping("/teacher/custom-courses/{courseId}/publication")
    @PreAuthorize(TEACHER)
    public Result<CustomCourse> setPublication(@PathVariable @Positive long courseId,
                                               @Valid @RequestBody Publication publication) {
        return Result.success(courses.setPublication(SecurityUtils.currentUserId(), courseId, publication.published()));
    }

    @ExceptionHandler({HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public Result<Void> invalidInput() {
        return Result.error(ErrorCode.PARAM_ERROR, "请检查课程请求的参数格式和取值");
    }
}
