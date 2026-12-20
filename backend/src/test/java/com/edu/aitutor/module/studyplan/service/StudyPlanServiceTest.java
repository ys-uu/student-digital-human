package com.edu.aitutor.module.studyplan.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.framework.security.LoginUser;
import com.edu.aitutor.framework.security.PermissionService;
import com.edu.aitutor.module.course.CourseMapper;
import com.edu.aitutor.module.enrollment.mapper.EnrollmentMapper;
import com.edu.aitutor.module.enrollment.model.EnrollmentData.Account;
import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import com.edu.aitutor.module.studyplan.dto.KpTaskItem;
import com.edu.aitutor.module.studyplan.dto.StudentOption;
import com.edu.aitutor.module.studyplan.dto.StudyPlanCreateRequest;
import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import com.edu.aitutor.module.studyplan.mapper.StudyPlanMapper;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 学习计划发布：记忆曲线生成、阶段名映射、发布前校验、教师班级范围约束。
 */
@ExtendWith(MockitoExtension.class)
class StudyPlanServiceTest {

    private static final long STUDENT_ID = 6L;
    private static final long TEACHER_ID = 2L;
    private static final long PLAN_ID = 100L;
    private static final long KP_ID = 9L;

    @Mock
    private StudyPlanMapper studyPlanMapper;
    @Mock
    private ReviewReminderMapper reviewReminderMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private EnrollmentMapper enrollmentMapper;
    @Mock
    private CourseMapper courseMapper;
    @Mock
    private PermissionService permissionService;

    @InjectMocks
    private StudyPlanService service;

    @Test
    void deletesOwnedPlanAndItsReminders() {
        when(studyPlanMapper.softDeleteOwned(5L, 7L)).thenReturn(1);
        service.deletePlan(5L, 7L);
        verify(reviewReminderMapper).softDeleteByPlan(5L, 7L);
    }

    @Test
    void missingOrUnownedPlanLeavesRemindersAlone() {
        assertThatThrownBy(() -> service.deletePlan(5L, 7L))
                .isInstanceOf(BusinessException.class);
        verify(reviewReminderMapper, never()).softDeleteByPlan(5L, 7L);
    }

    @BeforeEach
    void setUpSecurityContext() {
        LoginUser principal = new LoginUser(TEACHER_ID, "T20001", null, 1, List.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("无登录上下文时操作人兜底不静默吞异常，记录 WARN 且带堆栈")
    void operator_fallback_logs_warn_with_stack_when_no_security_context() {
        SecurityContextHolder.clearContext();
        Logger logger = (Logger) LoggerFactory.getLogger(StudyPlanService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertThatThrownBy(() -> service.publishToClass(1L, null, null))
                    .isInstanceOf(BusinessException.class);
        } finally {
            logger.detachAppender(appender);
        }
        assertThat(appender.list)
                .anyMatch(event -> event.getLevel().toString().equals("WARN")
                        && event.getFormattedMessage().contains("获取当前操作人失败")
                        && event.getThrowableProxy() != null);
    }

    @Test
    @DisplayName("阶段名与艾宾浩斯 6 个时间点一一对应")
    void stage_label_maps_six_ebbinghaus_points() {
        assertThat(StudyPlanService.stageLabel(1)).isEqualTo("当天");
        assertThat(StudyPlanService.stageLabel(2)).isEqualTo("第1天");
        assertThat(StudyPlanService.stageLabel(3)).isEqualTo("第2天");
        assertThat(StudyPlanService.stageLabel(4)).isEqualTo("第4天");
        assertThat(StudyPlanService.stageLabel(5)).isEqualTo("第7天");
        assertThat(StudyPlanService.stageLabel(6)).isEqualTo("第15天");
        // 越界阶段回退为「阶段N」，不抛异常
        assertThat(StudyPlanService.stageLabel(0)).isEqualTo("阶段0");
        assertThat(StudyPlanService.stageLabel(9)).isEqualTo("阶段9");
    }

    @Test
    @DisplayName("发布计划为每个知识点生成 6 条提醒，偏移 0/1/2/4/7/15 天")
    void publish_generates_six_reminders_with_curve_offsets() {
        when(userMapper.selectById(STUDENT_ID)).thenReturn(activeStudent());
        when(studyPlanMapper.insert(any(StudyPlan.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, StudyPlan.class).setId(PLAN_ID);
            return 1;
        });

        LocalDate start = LocalDate.of(2026, 12, 13);
        Map<String, Object> data = service.publish(STUDENT_ID, request(start, "  单元测试计划  "));

        ArgumentCaptor<ReviewReminder> captor = ArgumentCaptor.forClass(ReviewReminder.class);
        verify(reviewReminderMapper, times(6)).insert(captor.capture());
        List<ReviewReminder> reminders = captor.getAllValues();

        assertThat(reminders).extracting(ReviewReminder::getStage).containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(reminders).extracting(r -> r.getRemindAt().toLocalDate())
                .containsExactly(start, start.plusDays(1), start.plusDays(2),
                        start.plusDays(4), start.plusDays(7), start.plusDays(15));
        assertThat(reminders).allSatisfy(r -> {
            assertThat(r.getPlanId()).isEqualTo(PLAN_ID);
            assertThat(r.getUserId()).isEqualTo(STUDENT_ID);
            assertThat(r.getKpId()).isEqualTo(KP_ID);
            assertThat(r.getStatus()).isZero();
            assertThat(r.getRemindContent())
                    .isEqualTo("抽背（" + StudyPlanService.stageLabel(r.getStage()) + "）");
        });
        assertThat(data).containsEntry("planId", PLAN_ID)
                .containsEntry("kpCount", 1)
                .containsEntry("reminderCount", 6);

        ArgumentCaptor<StudyPlan> planCaptor = ArgumentCaptor.forClass(StudyPlan.class);
        verify(studyPlanMapper).insert(planCaptor.capture());
        StudyPlan saved = planCaptor.getValue();
        assertThat(saved.getTitle()).isEqualTo("单元测试计划");
        assertThat(saved.getItemCount()).isEqualTo(6);
        assertThat(saved.getFinishedCount()).isZero();
        assertThat(saved.getProgress()).isZero();
        assertThat(saved.getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("结束日期早于开始日期时拒绝发布，且不写库")
    void publish_rejects_end_date_before_start() {
        when(userMapper.selectById(STUDENT_ID)).thenReturn(activeStudent());
        StudyPlanCreateRequest req = request(LocalDate.of(2026, 12, 13), "日期倒挂");
        req.setEndDate(LocalDate.of(2026, 12, 1));

        assertThatThrownBy(() -> service.publish(STUDENT_ID, req))
                .isInstanceOf(BusinessException.class);

        verify(studyPlanMapper, never()).insert(any(StudyPlan.class));
        verify(reviewReminderMapper, never()).insert(any(ReviewReminder.class));
    }

    @Test
    @DisplayName("接收人不是学生时拒绝发布")
    void publish_rejects_receiver_that_is_not_student() {
        User teacher = activeStudent();
        teacher.setRole(2);
        when(userMapper.selectById(STUDENT_ID)).thenReturn(teacher);

        assertThatThrownBy(() -> service.publish(STUDENT_ID, request(LocalDate.now(), "越权发布")))
                .isInstanceOf(BusinessException.class);

        verify(studyPlanMapper, never()).insert(any(StudyPlan.class));
    }

    @Test
    @DisplayName("接收人不存在时拒绝发布")
    void publish_rejects_missing_receiver() {
        when(userMapper.selectById(STUDENT_ID)).thenReturn(null);

        assertThatThrownBy(() -> service.publish(STUDENT_ID, request(LocalDate.now(), "缺失学生")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("教师发布页学生下拉只返回自己负责班级的学生")
    void listStudents_teacher_only_returns_own_class_students() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(enrollmentMapper.teacherStudents(TEACHER_ID)).thenReturn(List.of(
                new Account("1", "2024100236", "罗鸢"),
                new Account("6", "S2024001", "陈子昂")));

        List<StudentOption> result = service.listStudents();

        assertThat(result).extracting(StudentOption::id).containsExactly(1L, 6L);
        assertThat(result.get(0).realName()).isEqualTo("罗鸢");
        verify(userMapper, never()).selectActiveStudents();
    }

    @Test
    @DisplayName("教务发布页学生下拉返回全部在籍学生")
    void listStudents_admin_returns_all_active_students() {
        when(permissionService.hasRole("admin")).thenReturn(true);
        when(userMapper.selectActiveStudents()).thenReturn(List.of(activeStudent()));

        List<StudentOption> result = service.listStudents();

        assertThat(result).extracting(StudentOption::id).containsExactly(STUDENT_ID);
        verify(enrollmentMapper, never()).teacherStudents(anyLong());
    }

    @Test
    @DisplayName("教师给不在自己班级的学生发布任务时拒绝且不写库")
    void publishToStudent_rejects_student_outside_teacher_classes() {
        long otherStudentId = 19L;
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(userMapper.selectById(otherStudentId)).thenReturn(activeStudent(otherStudentId));
        when(enrollmentMapper.teacherCoversStudent(TEACHER_ID, otherStudentId)).thenReturn(false);

        assertThatThrownBy(() -> service.publishToStudent(otherStudentId, request(LocalDate.now(), "越权发布")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只能给自己班级的学生发布学习任务");
        verify(studyPlanMapper, never()).insert(any(StudyPlan.class));
    }

    @Test
    @DisplayName("教师可给自己班级的学生发布任务")
    void publishToStudent_allows_student_in_teacher_classes() {
        when(permissionService.hasRole("admin")).thenReturn(false);
        when(userMapper.selectById(STUDENT_ID)).thenReturn(activeStudent());
        when(enrollmentMapper.teacherCoversStudent(TEACHER_ID, STUDENT_ID)).thenReturn(true);
        when(studyPlanMapper.selectCourseName(2L)).thenReturn("数据结构");
        when(enrollmentMapper.teacherHasOfficialCourse(TEACHER_ID, 2L)).thenReturn(true);
        when(studyPlanMapper.insert(any(StudyPlan.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, StudyPlan.class).setId(PLAN_ID);
            return 1;
        });

        Map<String, Object> data = service.publishToStudent(STUDENT_ID, request(LocalDate.now(), "班级学生发布"));

        assertThat(data).containsEntry("planId", PLAN_ID);
        verify(studyPlanMapper).insert(any(StudyPlan.class));
    }

    @Test
    @DisplayName("教务可给任意在籍学生发布，不走班级归属校验")
    void publishToStudent_admin_can_publish_any_student() {
        long otherStudentId = 19L;
        when(permissionService.hasRole("admin")).thenReturn(true);
        when(userMapper.selectById(otherStudentId)).thenReturn(activeStudent(otherStudentId));
        when(studyPlanMapper.selectCourseName(2L)).thenReturn("数据结构");
        when(studyPlanMapper.insert(any(StudyPlan.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, StudyPlan.class).setId(PLAN_ID);
            return 1;
        });

        Map<String, Object> data = service.publishToStudent(otherStudentId, request(LocalDate.now(), "教务发布"));

        assertThat(data).containsEntry("planId", PLAN_ID);
        verify(enrollmentMapper, never()).teacherCoversStudent(anyLong(), anyLong());
    }

    @Test
    @DisplayName("按班级发布时只给选中的学生建计划，取消勾选的学生不生成提醒")
    void publishToClass_publishes_only_selected_students() {
        long classId = 4L;
        when(enrollmentMapper.teacherHasClass(TEACHER_ID, classId)).thenReturn(true);
        when(enrollmentMapper.students(classId)).thenReturn(List.of(
                new Account("7", "S2024002", "林清越"),
                new Account("8", "S2024003", "周雨桐")));
        when(userMapper.selectById(8L)).thenReturn(activeStudent(8L));
        when(studyPlanMapper.selectCourseName(2L)).thenReturn("数据结构");
        when(enrollmentMapper.teacherHasOfficialCourse(TEACHER_ID, 2L)).thenReturn(true);
        when(studyPlanMapper.insert(any(StudyPlan.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, StudyPlan.class).setId(PLAN_ID);
            return 1;
        });

        Map<String, Object> data = service.publishToClass(classId, List.of(8L),
                request(LocalDate.now(), "班级子集发布"));

        assertThat(data).containsEntry("studentCount", 1);
        ArgumentCaptor<StudyPlan> captor = ArgumentCaptor.forClass(StudyPlan.class);
        verify(studyPlanMapper, times(1)).insert(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(8L);
        verify(reviewReminderMapper, times(6)).insert(any(ReviewReminder.class));
    }

    @Test
    @DisplayName("按班级发布时名单为空则拒绝，且不写库")
    void publishToClass_rejects_empty_selection() {
        long classId = 4L;
        when(enrollmentMapper.teacherHasClass(TEACHER_ID, classId)).thenReturn(true);
        when(enrollmentMapper.students(classId)).thenReturn(List.of(new Account("7", "S2024002", "林清越")));

        assertThatThrownBy(() -> service.publishToClass(classId, List.of(),
                request(LocalDate.now(), "空名单")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("请至少选择一名学生");
        verify(studyPlanMapper, never()).insert(any(StudyPlan.class));
    }

    @Test
    @DisplayName("按班级发布时选中了非本班学生则拒绝")
    void publishToClass_rejects_student_outside_class() {
        long classId = 4L;
        when(enrollmentMapper.teacherHasClass(TEACHER_ID, classId)).thenReturn(true);
        when(enrollmentMapper.students(classId)).thenReturn(List.of(new Account("7", "S2024002", "林清越")));

        assertThatThrownBy(() -> service.publishToClass(classId, List.of(19L),
                request(LocalDate.now(), "越权名单")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不在该班级中");
        verify(studyPlanMapper, never()).insert(any(StudyPlan.class));
    }

    private User activeStudent() {
        return activeStudent(STUDENT_ID);
    }

    private User activeStudent(long id) {
        User user = new User();
        user.setId(id);
        user.setUserNo("S2024001");
        user.setRealName("陈子昂");
        user.setRole(1);
        user.setStatus(1);
        return user;
    }

    private StudyPlanCreateRequest request(LocalDate start, String title) {
        KpTaskItem item = new KpTaskItem();
        item.setKpId(KP_ID);
        item.setRemindContent("抽背");

        StudyPlanCreateRequest req = new StudyPlanCreateRequest();
        req.setCourseId(2L);
        req.setPlanType(2);
        req.setTitle(title);
        req.setStartDate(start);
        req.setKpTasks(List.of(item));
        return req;
    }
}
