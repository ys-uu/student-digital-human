package com.edu.aitutor.module.enrollment.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.enrollment.mapper.ClassJoinMapper;
import com.edu.aitutor.module.enrollment.mapper.EnrollmentMapper;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.*;
import com.edu.aitutor.module.privatechat.service.PrivatePushService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EnrollmentService {
    private static final Logger log = LoggerFactory.getLogger(EnrollmentService.class);
    private static final int STUDENT = 1;
    private static final int TEACHER = 2;
    private final EnrollmentMapper enrollment;
    private final ClassJoinMapper joins;
    private final ApplicationEventPublisher events;
    private final PrivatePushService push;

    public EnrollmentService(EnrollmentMapper enrollment, ClassJoinMapper joins,
                             ApplicationEventPublisher events, PrivatePushService push) {
        this.enrollment = enrollment;
        this.joins = joins;
        this.events = events;
        this.push = push;
    }

    public List<ClassInfo> classes() {
        return enrollment.classes();
    }

    public List<CourseView> courses() {
        return enrollment.courses();
    }

    public List<CourseCatalogView> courseCatalog() {
        return enrollment.courseCatalog();
    }

    public List<Account> accounts(boolean teachers, String keyword) {
        return enrollment.accounts(teachers ? TEACHER : STUDENT, keyword.strip());
    }

    public List<Account> students(long classId) {
        return enrollment.students(classId);
    }

    /** 当前教师负责（班主任或任课）的班级列表，含班内学生数 */
    public List<TeacherClassView> teacherClasses(long teacherId) {
        return enrollment.teacherClasses(teacherId);
    }

    /** 教师查看自己负责班级的学生列表（越权访问抛 403） */
    @Transactional(readOnly = true)
    public List<Account> teacherClassStudents(long teacherId, long classId) {
        if (!enrollment.teacherHasClass(teacherId, classId)) {
            throw new AccessDeniedException("无权查看该班级的学生");
        }
        return enrollment.students(classId);
    }

    public String createClass(NewClass form, long adminId) {
        requireCollege(form.college());
        if (form.ownerTeacherId() != null) {
            requireAccount(form.ownerTeacherId(), TEACHER);
        }
        GeneratedId key = new GeneratedId();
        try {
            enrollment.insertClass(key, form.classCode().strip(), form.className().strip(), form.ownerTeacherId(), form.college());
        } catch (DuplicateKeyException e) {
            throw invalid("班级编号已存在");
        }
        log.info("创建班级成功 classId={} classCode={} className={} ownerTeacherId={} operator={}",
                key.getId(), form.classCode().strip(), form.className().strip(), form.ownerTeacherId(), adminId);
        return key.getId().toString();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteClass(long classId, long adminId) {
        if (enrollment.lockExistingClass(classId) == null) {
            throw missing("班级不存在或已删除");
        }
        if (enrollment.hasCourses(classId)) {
            throw invalid("班级仍有关联课程，请先删除课程或调整其开课班级");
        }
        if (enrollment.hasClassHomework(classId)) {
            throw invalid("班级仍有关联作业，无法删除");
        }
        joins.closePendingForDeletedClass(classId, adminId);
        enrollment.deleteClass(classId);
        log.info("删除班级成功 classId={} operator={}", classId, adminId);
    }

    public List<String> colleges() {
        return enrollment.colleges();
    }

    private void requireCollege(String college) {
        if (!colleges().contains(college)) throw invalid("请选择已有学院");
    }

    public List<CatalogTeacher> catalogTeachers() {
        return enrollment.catalogTeachers();
    }

    public List<CourseCatalogView> templates(long teacherId) {
        return enrollment.templates(teacherId);
    }

    public List<TeachingCourse> teachingCourses(long teacherId) {
        return enrollment.teachingCourses(teacherId);
    }

    @Transactional
    public String createCourseCatalog(NewCourseCatalog form, long adminId) {
        requireCollege(form.college());
        GeneratedId key = new GeneratedId();
        String code = "KC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        enrollment.insertCourseCatalog(key, code, form.courseName().strip(), form);
        addTeachers(key.getId(), form.teacherIds());
        log.info("创建课程主档成功 catalogId={} courseName={} teacherCount={} operator={}",
                key.getId(), form.courseName().strip(), new TreeSet<>(form.teacherIds()).size(), adminId);
        return key.getId().toString();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void setTeachers(long catalogId, TeachingStaff staff, long adminId) {
        if (enrollment.lockCatalog(catalogId) == null) throw missing("课程不存在");
        if (!staff.teacherIds().containsAll(enrollment.assignedTeachers(catalogId))) {
            throw invalid("请先调整已有开课的任课老师，再移除授课资格");
        }
        enrollment.clearTeachers(catalogId);
        addTeachers(catalogId, staff.teacherIds());
        log.info("设置课程授课老师成功 catalogId={} teacherCount={} operator={}",
                catalogId, new TreeSet<>(staff.teacherIds()).size(), adminId);
    }

    private void addTeachers(long catalogId, List<Long> teacherIds) {
        for (long id : new TreeSet<>(teacherIds)) {
            requireAccount(id, TEACHER);
            enrollment.addTeacher(catalogId, id);
        }
    }

    private void requireTeacher(long catalogId, long teacherId) {
        if (enrollment.lockActiveCatalog(catalogId) == null) throw missing("课程主档不存在或已停用");
        requireAccount(teacherId, TEACHER);
        if (enrollment.lockTeacherBinding(catalogId, teacherId) == null) {
            throw invalid("该教师未获此课程的授课资格");
        }
    }

    @Transactional
    public String createCourseOffering(NewCourseOffering form, long adminId) {
        requireTeacher(form.catalogId(), form.teacherId());
        lockActiveClass(form.classId());
        String term = form.academicTerm();
        GeneratedId key = new GeneratedId();
        enrollment.insertCourseOffering(key, form, term == null || term.isBlank() ? null : term.strip());
        log.info("创建开课成功 courseId={} catalogId={} classId={} teacherId={} operator={}",
                key.getId(), form.catalogId(), form.classId(), form.teacherId(), adminId);
        return key.getId().toString();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteCourse(long courseId, long adminId) {
        Course course = enrollment.lockCourse(courseId);
        if (course == null) {
            throw missing("课程不存在或已删除");
        }
        if (enrollment.hasHomework(courseId)) {
            throw invalid("课程已有作业记录，无法删除");
        }
        Long classId = course.classId();
        if (classId != null && enrollment.lockExistingClass(classId) != null
                && course.status() == 1 && joins.hasPending(classId)
                && joins.reviewers(classId, courseId).isEmpty()) {
            throw invalid("删除后该班级将没有老师审批入班申请，请先处理待审批申请");
        }
        enrollment.deleteCourse(courseId);
        log.info("删除课程成功 courseId={} classId={} operator={}", courseId, classId, adminId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void assignCourse(long courseId, CourseAssignment form, long adminId) {
        Course course = enrollment.lockCourse(courseId);
        if (course == null) {
            throw missing("课程不存在");
        }
        boolean moving = !Objects.equals(course.classId(), form.classId());
        if (!moving && Objects.equals(course.teacherId(), form.teacherId())) {
            log.info("调整课程分配：目标与当前一致，未变更 courseId={} classId={} teacherId={} operator={}",
                    courseId, form.classId(), form.teacherId(), adminId);
            return;
        }
        if (enrollment.hasHomework(courseId)) {
            throw invalid("课程已有作业记录，无法更改开课班级或任课老师");
        }
        // 按班级 ID 升序串行化跨班变更和入班操作。
        Long previousClass = course.classId();
        if (moving && previousClass != null && previousClass < form.classId()) {
            enrollment.lockClass(previousClass);
        }
        lockActiveClass(form.classId());
        if (moving && previousClass != null) {
            if (previousClass > form.classId()) {
                enrollment.lockClass(previousClass);
            }
            if (joins.hasPending(previousClass) && joins.reviewers(previousClass, courseId).isEmpty()) {
                throw invalid("原班级还有待审批申请，请先安排审批老师");
            }
        }
        requireTeacher(course.catalogId(), form.teacherId());
        enrollment.updateCourseAssignment(courseId, form.classId(), form.teacherId());
        log.info("调整课程分配成功 courseId={} classId={} teacherId={} operator={}",
                courseId, form.classId(), form.teacherId(), adminId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void assignStudents(long classId, long adminId, List<Long> studentIds) {
        lockActiveClass(classId);
        for (long studentId : new TreeSet<>(studentIds)) {
            requireAccount(studentId, STUDENT);
            enrollment.addStudent(classId, studentId);
            Application application = joins.latest(classId, studentId);
            if (application != null && application.status() == RequestStatus.PENDING) {
                joins.review(application.id(), adminId, RequestStatus.APPROVED);
            }
        }
        log.info("班级分配学生成功 classId={} studentCount={} operator={}",
                classId, new TreeSet<>(studentIds).size(), adminId);
    }

    @Transactional(readOnly = true)
    public PageResult<StudentClass> studentClasses(long studentId, String keyword, String college, String scope, int page, int size) {
        List<ClassState> rows = joins.studentClasses(studentId, keyword, college, scope, (page - 1L) * size, size);
        Map<String, List<ClassCourse>> courses = rows.isEmpty() ? Map.of() : joins.classCourses(
                rows.stream().map(row -> Long.valueOf(row.id())).toList()
        ).stream().collect(Collectors.groupingBy(ClassCourse::classId));
        List<StudentClass> result = rows.stream()
                .map(row -> new StudentClass(row.id(), row.classCode(), row.className(), row.joined(),
                        row.requestStatus(), row.openForApplications(), row.college(), courses.getOrDefault(row.id(), List.of())))
                .toList();
        return new PageResult<>(joins.countStudentClasses(studentId, keyword, college, scope), result);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RequestStatus requestJoin(long classId, long studentId) {
        lockActiveClass(classId);
        requireAccount(studentId, STUDENT);
        if (enrollment.joined(classId, studentId)) {
            log.info("申请入班：已是班级成员，直接返回已加入 classId={} studentId={}", classId, studentId);
            return RequestStatus.APPROVED;
        }
        Application latest = joins.latest(classId, studentId);
        if (latest != null && latest.status() == RequestStatus.PENDING) {
            log.info("申请入班：已有待审批申请，不重复提交 requestId={} classId={} studentId={}",
                    latest.id(), classId, studentId);
            return RequestStatus.PENDING;
        }
        List<Long> reviewers = joins.reviewers(classId, null);
        if (reviewers.isEmpty() || !joins.hasActiveCourse(classId)) {
            throw invalid("该班级暂不开放申请");
        }
        GeneratedId key = new GeneratedId();
        joins.insertApplication(key, classId, studentId);
        events.publishEvent(new JoinRequested(key.getId(), reviewers));
        log.info("提交入班申请成功 requestId={} classId={} studentId={}", key.getId(), classId, studentId);
        return RequestStatus.PENDING;
    }

    /** 学生凭教师提供的班级号申请加入班级（班级归属自建课或开课记录均可） */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RequestStatus requestJoinByCode(String classCode, long studentId) {
        String code = classCode == null ? "" : classCode.strip();
        if (code.isEmpty()) {
            throw invalid("请输入班级号");
        }
        Long classId = enrollment.classIdByCode(code);
        if (classId == null) {
            throw missing("班级号不存在或班级已停用");
        }
        return requestJoin(classId, studentId);
    }

    @TransactionalEventListener
    public void notifyTeachers(JoinRequested event) {
        Map<String, Object> payload = Map.of(
                "kind", "class_join_requested", "requestId", String.valueOf(event.requestId()));
        for (long teacherId : event.reviewers()) {
            try {
                push.pushNotification(teacherId, payload);
            } catch (RuntimeException e) {
                log.warn("发送入班申请通知失败，教师 ID={}", teacherId, e);
            }
        }
    }

    public PendingSummary pendingSummary(long teacherId) {
        return joins.pendingSummary(teacherId);
    }

    @Transactional(readOnly = true)
    public PageResult<PendingApplication> pending(long teacherId, int page, int size) {
        return new PageResult<>(joins.pendingSummary(teacherId).count(), joins.pending(teacherId, (page - 1L) * size, size));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void review(long requestId, long teacherId, Decision decision) {
        Application request = joins.application(requestId);
        if (request == null) {
            throw missing("入班申请不存在");
        }
        lockActiveClass(request.classId());
        if (!joins.reviewers(request.classId(), null).contains(teacherId)) {
            throw new AccessDeniedException("无权审批该班级的申请");
        }
        request = joins.application(requestId);
        RequestStatus status = RequestStatus.valueOf(decision.name());
        if (request.status() == status) {
            log.info("审批入班申请：决策与当前状态一致，跳过 requestId={} decision={} operator={}",
                    requestId, status, teacherId);
            return;
        }
        if (request.status() != RequestStatus.PENDING) {
            throw invalid("该申请已处理，请刷新列表");
        }
        if (decision == Decision.APPROVED) {
            requireAccount(request.studentId(), STUDENT);
            enrollment.addStudent(request.classId(), request.studentId());
        }
        joins.review(requestId, teacherId, status);
        log.info("审批入班申请成功 requestId={} classId={} studentId={} decision={} operator={}",
                requestId, request.classId(), request.studentId(), status, teacherId);
    }

    private void lockActiveClass(long classId) {
        if (enrollment.lockClass(classId) == null) {
            throw missing("班级不存在或已停用");
        }
    }

    private void requireAccount(long id, int role) {
        if (!enrollment.activeAccount(id, role)) {
            throw invalid(role == TEACHER ? "老师账号不存在或未启用" : "学生账号不存在或未启用");
        }
    }

    private BusinessException missing(String message) {
        return new BusinessException(ErrorCode.NOT_FOUND, message);
    }

    private BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.PARAM_ERROR, message);
    }
}
