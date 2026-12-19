package com.edu.aitutor.module.mycourse;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.mycourse.MyCourseData.CourseCard;
import com.edu.aitutor.module.mycourse.MyCourseData.CourseDetail;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 我的课程：学生已加入班级的开课课程，以及该学生在课程内的学习数据。
 *
 * <p>只读服务：不写库、不产生操作日志；仅保留 debug 级检索线索。</p>
 */
@Slf4j
@Service
public class MyCourseService {

    @Resource
    private MyCourseMapper myCourseMapper;

    /** 我的课程列表 */
    @Transactional(readOnly = true)
    public List<CourseCard> myCourses(long userId) {
        List<CourseCard> courses = myCourseMapper.myCourses(userId, null);
        log.debug("我的课程查询 userId={} count={}", userId, courses.size());
        return courses;
    }

    /** 单门课程的学习数据；未加入该课的开班班级时拒绝访问 */
    @Transactional(readOnly = true)
    public CourseDetail detail(long courseId, long userId) {
        if (myCourseMapper.enrolled(userId, courseId) == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或你尚未加入该课程的班级");
        }
        List<CourseCard> matched = myCourseMapper.myCourses(userId, courseId);
        if (matched.isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        CourseDetail detail = new CourseDetail(matched.get(0),
                myCourseMapper.weekMinutes(userId, courseId),
                myCourseMapper.retention(userId, courseId),
                myCourseMapper.chapterStats(userId, courseId),
                myCourseMapper.plans(userId, courseId),
                myCourseMapper.homework(userId, courseId));
        log.debug("课程学习数据查询 courseId={} userId={} chapters={} plans={} homework={}",
                courseId, userId, detail.chapters().size(), detail.plans().size(), detail.homework().size());
        return detail;
    }
}
