package com.edu.aitutor.module.course;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.course.CourseData.CustomCourse;
import com.edu.aitutor.module.course.CourseData.CourseCursorPage;
import com.edu.aitutor.module.course.CourseData.NewCourse;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import com.edu.aitutor.module.course.CourseData.Reaction;
import com.edu.aitutor.module.course.CourseData.ReactionType;
import com.edu.aitutor.module.course.CourseData.UpdateCourse;
import com.edu.aitutor.module.enrollment.mapper.EnrollmentMapper;
import com.edu.aitutor.module.track.dto.TrackEventItem;
import com.edu.aitutor.module.track.service.TrackService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Slf4j
@Service
public class CourseService {
    private final CourseMapper courses;
    private final EnrollmentMapper enrollment;
    private final TrackService tracking;
    private final CourseRecommendationService recommendations;
    private final CourseSearchService search;
    private final ApplicationEventPublisher events;

    public CourseService(CourseMapper courses, EnrollmentMapper enrollment, TrackService tracking,
                         CourseRecommendationService recommendations, CourseSearchService search,
                         ApplicationEventPublisher events) {
        this.courses = courses;
        this.enrollment = enrollment;
        this.tracking = tracking;
        this.recommendations = recommendations;
        this.search = search;
        this.events = events;
    }

    public List<PublishedCourse> recommendations(long studentId, Integer subjectType) {
        return recommendations.recommend(studentId, subjectType);
    }

    public CourseData.CourseSearchPage searchPublishedCourses(long studentId, String keyword, Integer subjectType,
                                                               int page, int size) {
        return search.search(studentId, keyword, subjectType, page, size);
    }

    public CourseCursorPage searchPublishedCoursesAfter(long studentId, String keyword, Integer subjectType,
                                                        int size, String cursor) {
        return search.searchAfter(studentId, keyword, subjectType, size, cursor);
    }

    public void closePublishedCourseSearchCursor(long studentId, String cursor) {
        search.closeCursor(studentId, cursor);
    }

    public List<String> suggestPublishedCourses(long studentId, String keyword, Integer subjectType) {
        return search.suggest(studentId, keyword, subjectType);
    }

    public PublishedCourse publishedCourse(long studentId, long courseId) {
        PublishedCourse course = courses.publishedCourse(studentId, courseId);
        if (course == null) throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或尚未发布");
        return course;
    }

    public List<PublishedCourse> selectedCourses(long studentId) {
        return courses.selectedCourses(studentId);
    }

    public List<CustomCourse> recentCustomCourses(long teacherId) {
        return courses.recentCustomCourses(teacherId);
    }

    @Transactional
    public CustomCourse create(long teacherId, NewCourse form) {
        CustomCourse previous = courses.customCourse(teacherId, form.requestId());
        if (previous != null) return previous;
        if (form.college() != null && !form.college().isBlank() && !enrollment.colleges().contains(form.college())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择已有学院");
        }
        if (form.sourceCatalogId() != null) requireActiveTemplate(form.sourceCatalogId(), teacherId);
        courses.insertCustomCourse(teacherId, form);
        return courses.lockCustomCourse(teacherId, form.requestId());
    }

    @Transactional
    public CustomCourse updateCustomCourse(long teacherId, long courseId, UpdateCourse form) {
        courses.updateCustomCourse(teacherId, courseId, form);
        CustomCourse course = courses.ownedCourse(teacherId, courseId);
        if (course == null) throw new BusinessException(ErrorCode.NOT_FOUND, "未找到你的自建课程");
        // 已发布课程修改后同步搜索索引；未发布课程由同步逻辑删除不存在文档
        events.publishEvent(new CoursePublicationChanged(courseId));
        log.info("编辑自建课程 courseId={} teacherId={} courseName={}", courseId, teacherId, course.courseName());
        return course;
    }

    @Transactional
    public CustomCourse setPublication(long teacherId, long courseId, boolean published) {
        courses.setPublication(teacherId, courseId, published);
        CustomCourse course = courses.ownedCourse(teacherId, courseId);
        if (course == null) throw new BusinessException(ErrorCode.NOT_FOUND, "未找到你的自建课程");
        events.publishEvent(new CoursePublicationChanged(courseId));
        return course;
    }

    @Transactional
    public PublishedCourse react(long studentId, long courseId, ReactionType type, Reaction reaction) {
        if (courses.lockPublishedCourse(courseId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或尚未发布");
        }
        boolean active = reaction.active();
        if (active) courses.ensureReaction(studentId, courseId, type);
        // 互动状态真正变化才写埋点，显式取消分别记录 unlike、unfavorite 和 unselect。
        if (courses.setReaction(studentId, courseId, type, active) > 0) {
            TrackEventItem event = new TrackEventItem();
            event.setEventType((active ? "" : "un") + type.name().toLowerCase(Locale.ROOT));
            event.setTargetType(TrackService.CUSTOM_COURSE);
            event.setTargetId(courseId);
            event.setPagePath(TrackService.CUSTOM_COURSE_PAGE);
            event.setSessionId(reaction.sessionId());
            tracking.recordBatch(studentId, List.of(event));
        }
        return publishedCourse(studentId, courseId);
    }

    private void requireActiveTemplate(long catalogId, long teacherId) {
        if (enrollment.lockActiveCatalog(catalogId) == null || enrollment.lockTeacherBinding(catalogId, teacherId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程模板不可用或未授权");
        }
    }
}
