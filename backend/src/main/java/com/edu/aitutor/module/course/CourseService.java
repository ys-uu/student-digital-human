package com.edu.aitutor.module.course;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.course.CourseData.CustomCourse;
import com.edu.aitutor.module.course.CourseData.CustomCourseOverview;
import com.edu.aitutor.module.course.CourseData.CourseCursorPage;
import com.edu.aitutor.module.course.CourseData.NewCourse;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import com.edu.aitutor.module.course.CourseData.Reaction;
import com.edu.aitutor.module.course.CourseData.ReactionType;
import com.edu.aitutor.module.course.CourseData.UpdateCourse;
import com.edu.aitutor.module.enrollment.mapper.EnrollmentMapper;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.CustomClassView;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.GeneratedId;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.NewCustomClass;
import com.edu.aitutor.module.track.dto.TrackEventItem;
import com.edu.aitutor.module.track.service.TrackService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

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
        log.info("关闭课程搜索游标成功 studentId={}", studentId);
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

    public List<CustomCourseOverview> customCourses(long teacherId, boolean all) {
        return courses.customCourseOverviews(teacherId, all);
    }

    /** 自建课下的教学班列表（仅课程所属教师可查看） */
    public List<CustomClassView> customCourseClasses(long teacherId, long courseId) {
        requireOwnedCourse(teacherId, courseId);
        return enrollment.customCourseClasses(courseId);
    }

    /** 教师为自建课创建教学班：生成唯一班级号（6位数字），学生凭此班级号申请加入 */
    @Transactional
    public CustomClassView createCustomClass(long teacherId, long courseId, NewCustomClass form) {
        CustomCourse course = requireOwnedCourse(teacherId, courseId);
        String className = form.className() == null ? "" : form.className().strip();
        if (className.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请填写班级名称");
        }
        String college = form.college() == null || form.college().isBlank()
                ? course.college() : form.college().strip();
        if (college != null && !college.isBlank() && !enrollment.colleges().contains(college)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择已有学院");
        }
        String classCode = generateUniqueClassCode();
        GeneratedId key = new GeneratedId();
        enrollment.insertCustomClass(key, courseId, classCode, className, teacherId, college);
        log.info("自建课创建教学班成功 courseId={} classId={} classCode={} className={} teacherId={}",
                courseId, key.getId(), classCode, className, teacherId);
        return new CustomClassView(String.valueOf(key.getId()), classCode, className, 0L, 0L);
    }

    private CustomCourse requireOwnedCourse(long teacherId, long courseId) {
        CustomCourse course = courses.findOwnedCourse(teacherId, courseId);
        if (course == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "未找到你的自建课程");
        }
        return course;
    }

    private String generateUniqueClassCode() {
        for (int i = 0; i < 10; i++) {
            String code = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
            if (!enrollment.classCodeExists(code)) {
                return code;
            }
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "班级号生成失败，请稍后重试");
    }

    @Transactional
    public CustomCourse create(long teacherId, NewCourse form) {
        CustomCourse previous = courses.customCourse(teacherId, form.requestId());
        if (previous != null) {
            log.info("创建自建课程幂等命中 courseId={} courseCode={} teacherId={}",
                    previous.id(), previous.courseCode(), teacherId);
            return previous;
        }
        if (form.college() != null && !form.college().isBlank() && !enrollment.colleges().contains(form.college())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择已有学院");
        }
        if (form.sourceCatalogId() != null) requireActiveTemplate(form.sourceCatalogId(), teacherId);
        String courseCode = generateUniqueCourseCode();
        courses.insertCustomCourse(teacherId, courseCode, form);
        CustomCourse created = courses.lockCustomCourse(teacherId, form.requestId());
        log.info("创建自建课成功 courseId={} courseCode={} teacherId={}", created.id(), created.courseCode(), teacherId);
        return created;
    }

    /** 生成唯一课程号（6位数字），学生可凭课程号或课程名称查找课程并申请加入班级 */
    private String generateUniqueCourseCode() {
        for (int i = 0; i < 10; i++) {
            String code = String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
            if (!courses.customCourseCodeExists(code)) {
                return code;
            }
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "课程号生成失败，请稍后重试");
    }

    /** 学生查找教师自建课程（按课程名称或课程号），并附带各班级的加入状态 */
    @Transactional(readOnly = true)
    public List<CourseData.StudentCustomCourse> discoverCustomCourses(long studentId, String keyword) {
        String kw = keyword == null ? "" : keyword.strip();
        if (kw.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请输入课程名称或课程号");
        }
        List<CourseData.StudentCustomCourseRow> rows = courses.discoverCustomCourses(kw, 20);
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> courseIds = rows.stream().map(row -> Long.valueOf(row.courseId())).toList();
        Map<String, List<CourseData.StudentCustomClass>> classMap = new LinkedHashMap<>();
        for (CourseData.StudentCustomClassRow cls : courses.customCourseClassesForStudent(courseIds, studentId)) {
            classMap.computeIfAbsent(cls.courseId(), key -> new ArrayList<>())
                    .add(new CourseData.StudentCustomClass(cls.id(), cls.classCode(), cls.className(), cls.college(),
                            cls.joined(), cls.requestStatus(), cls.openForApplications()));
        }
        return rows.stream().map(row -> new CourseData.StudentCustomCourse(row.courseId(), row.courseCode(),
                row.courseName(), row.teacherName(), row.college(), row.credit(), row.intro(),
                classMap.getOrDefault(row.courseId(), List.of()))).toList();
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
        log.info("更新自建课程发布状态成功 courseId={} published={} teacherId={}", courseId, published, teacherId);
        return course;
    }

    // ===== 【1.6 后端互动｜开始】 ===== 点赞、收藏、选课及取消操作先更新状态，只有状态改变才记一条行为。
    @Transactional
    public PublishedCourse react(long studentId, long courseId, ReactionType type, Reaction reaction) {
        if (courses.lockPublishedCourse(courseId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程不存在或尚未发布");
        }
        boolean active = reaction.active();
        if (active) courses.ensureReaction(studentId, courseId, type);
        // 互动状态真正变化才写埋点，显式取消分别记录 unlike、unfavorite 和 unselect。
        int changed = courses.setReaction(studentId, courseId, type, active);
        if (changed > 0) {
            TrackEventItem event = new TrackEventItem();
            event.setEventType((active ? "" : "un") + type.name().toLowerCase(Locale.ROOT));
            event.setTargetType(TrackService.CUSTOM_COURSE);
            event.setTargetId(courseId);
            event.setPagePath(TrackService.CUSTOM_COURSE_PAGE);
            event.setSessionId(reaction.sessionId());
            tracking.recordBatch(studentId, List.of(event));
        }
        log.info("课程互动更新成功 courseId={} studentId={} type={} active={} changed={}",
                courseId, studentId, type, active, changed > 0);
        return publishedCourse(studentId, courseId);
    }
    // ===== 【1.6 后端互动｜结束】 =====

    private void requireActiveTemplate(long catalogId, long teacherId) {
        if (enrollment.lockActiveCatalog(catalogId) == null || enrollment.lockTeacherBinding(catalogId, teacherId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "课程模板不可用或未授权");
        }
    }
}
