package com.edu.aitutor.module.mycourse;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.mycourse.MyCourseData.CourseCard;
import com.edu.aitutor.module.mycourse.MyCourseData.CourseDetail;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 我的课程接口：学生已选课程列表与课程内学习数据。
 */
@Validated
@RestController
@RequestMapping("/api/v1/student/my-courses")
public class MyCourseController {

    private static final String STUDENT = "@ss.hasRole('student')";

    @Resource
    private MyCourseService myCourseService;

    /** 我的课程列表 */
    @GetMapping
    @PreAuthorize(STUDENT)
    public Result<List<CourseCard>> myCourses() {
        return Result.success(myCourseService.myCourses(SecurityUtils.currentUserId()));
    }

    /** 单门课程的学习数据 */
    @GetMapping("/{courseId}")
    @PreAuthorize(STUDENT)
    public Result<CourseDetail> detail(@PathVariable @Positive long courseId) {
        return Result.success(myCourseService.detail(courseId, SecurityUtils.currentUserId()));
    }
}
