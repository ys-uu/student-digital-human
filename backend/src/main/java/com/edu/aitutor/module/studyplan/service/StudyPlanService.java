package com.edu.aitutor.module.studyplan.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.framework.security.PermissionService;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.module.studyplan.dto.PlanViewData;
import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import com.edu.aitutor.module.studyplan.dto.KpTaskItem;
import com.edu.aitutor.module.studyplan.dto.StudentOption;
import com.edu.aitutor.module.studyplan.dto.StudyPlanCreateRequest;
import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import com.edu.aitutor.module.studyplan.mapper.StudyPlanMapper;
import com.edu.aitutor.module.enrollment.mapper.EnrollmentMapper;
import com.edu.aitutor.module.course.CourseMapper;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.mapper.UserMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习任务发布服务。
 *
 * <p>发布时一个事务内完成两件事：
 * <ol>
 *   <li>写 study_plan（计划主体）；</li>
 *   <li>按艾宾浩斯记忆曲线为每个知识点生成 6 条 review_reminder（当天 / 第1天 / 第2天 / 第4天 / 第7天 / 第15天）。</li>
 * </ol>
 * 后续由 {@code ReviewReminderJob} 定时扫描到期提醒 → 生成 notification。</p>
 */
@Slf4j
@Service
public class StudyPlanService {

    /** 记忆曲线阶段偏移天数，下标即 stage-1 */
    private static final int[] STAGE_OFFSET_DAYS = {0, 1, 2, 4, 7, 15};

    /** 阶段展示名，与偏移天数一一对应 */
    private static final String[] STAGE_LABELS = {"当天", "第1天", "第2天", "第4天", "第7天", "第15天"};

    /** 未指定提醒时间时，默认当天 20:00 */
    private static final LocalTime DEFAULT_REMIND_TIME = LocalTime.of(20, 0);

    /** 默认提醒内容 */
    private static final String DEFAULT_CONTENT = "考点抽背";

    /** 记忆曲线阶段展示名，供计划详情 / 今日任务共用 */
    public static String stageLabel(int stage) {
        int idx = stage - 1;
        return (idx >= 0 && idx < STAGE_LABELS.length) ? STAGE_LABELS[idx] : ("阶段" + stage);
    }

    @Resource
    private StudyPlanMapper studyPlanMapper;
    @Resource
    private ReviewReminderMapper reviewReminderMapper;
    @Resource
    private UserMapper userMapper;
    @Resource
    private EnrollmentMapper enrollmentMapper;
    @Resource
    private CourseMapper courseMapper;
    @Resource
    private PermissionService permissionService;

    @Transactional
    public void deletePlan(Long planId, Long userId) {
        if (studyPlanMapper.softDeleteOwned(planId, userId) != 1) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "学习计划不存在或无权删除");
        }
        reviewReminderMapper.softDeleteByPlan(planId, userId);
        log.info("学习计划删除成功 planId={} userId={} operator={}", planId, userId, operator());
    }

    /**
     * 可接收学习任务的学生列表（发布页下拉）。
     * 教务可发布给全部在籍学生；教师只能发布给自己负责班级（班主任或任课）的学生。
     */
    public List<StudentOption> listStudents() {
        if (!permissionService.hasRole("admin")) {
            long teacherId = SecurityUtils.currentUserId();
            return enrollmentMapper.teacherStudents(teacherId).stream()
                    .map(account -> new StudentOption(Long.valueOf(account.id()), account.userNo(), account.realName()))
                    .toList();
        }
        return userMapper.selectActiveStudents().stream()
                .map(user -> new StudentOption(user.getId(), user.getUserNo(), user.getRealName()))
                .toList();
    }

    /** 9.1 当前学生的计划列表 */
    @Transactional(readOnly = true)
    public PageResult<PlanViewData.PlanListItem> listMyPlans(Long userId, Long courseId, Integer planType,
                                                             Integer status, int page, int size) {
        long offset = (page - 1L) * size;
        List<PlanViewData.PlanListItem> list = studyPlanMapper.listByUser(userId, courseId, planType, status, offset, size);
        long total = studyPlanMapper.countByUser(userId, courseId, planType, status);
        return new PageResult<>(total, list);
    }

    /** 9.3 计划详情（含任务项），校验归属 */
    @Transactional(readOnly = true)
    public PlanViewData.PlanDetail getPlanDetail(Long planId, Long userId) {
        StudyPlan plan = studyPlanMapper.findByIdAndUser(planId, userId);
        if (plan == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "学习计划不存在或无权查看");
        }
        String courseName;
        if (plan.getCourseId() != null) {
            courseName = studyPlanMapper.selectCourseName(plan.getCourseId());
        } else if (plan.getCustomCourseId() != null) {
            courseName = studyPlanMapper.selectCustomCourseName(plan.getCustomCourseId());
        } else {
            courseName = null;
        }
        List<PlanViewData.PlanTaskItem> tasks = reviewReminderMapper.findByPlanId(planId).stream()
                .map(t -> new PlanViewData.PlanTaskItem(t.taskId(), t.kpId(), t.kpName(), t.stage(),
                        stageLabel(t.stage()), t.remindAt(), t.remindContent(), t.status(), t.finishedAt()))
                .toList();
        return new PlanViewData.PlanDetail(plan.getId(), plan.getCourseId(), courseName, plan.getPlanType(),
                plan.getTitle(), plan.getSourceType(), plan.getStartDate(), plan.getEndDate(), plan.getStatus(),
                plan.getProgress(), plan.getItemCount(), plan.getFinishedCount(), plan.getCreateTime(), tasks);
    }

    /**
     * 发布学习任务：写计划 + 生成记忆曲线提醒（单个学生）。
     *
     * @param userId 接收任务的学生 user_id
     * @param req    发布参数
     * @return planId / kpCount / reminderCount 等
     */
    /**
     * 教师 / 教务给指定学生发布学习任务。
     * 教师只能发布给自己负责班级的学生（与发布页学生下拉口径一致），教务不受限。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> publishToStudent(Long userId, StudyPlanCreateRequest req) {
        requireStudent(userId);
        if (!permissionService.hasRole("admin")) {
            long teacherId = SecurityUtils.currentUserId();
            if (!enrollmentMapper.teacherCoversStudent(teacherId, userId)) {
                throw new BusinessException(ErrorCode.PARAM_ERROR,
                        "只能给自己班级的学生发布学习任务，该学生不在你负责的班级中");
            }
        }
        validateCourseRef(req);
        return publish(userId, req);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> publish(Long userId, StudyPlanCreateRequest req) {
        requireStudent(userId);
        StudyPlan plan = createPlanForStudent(userId, req);
        int kpCount = kpCount(req);
        int reminderCount = kpCount * STAGE_OFFSET_DAYS.length;

        log.info("学习计划发布成功 planId={} userId={} kpCount={} reminderCount={} operator={}",
                plan.getId(), userId, kpCount, reminderCount, operator());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("planId", plan.getId());
        data.put("kpCount", kpCount);
        data.put("reminderCount", reminderCount);
        data.put("tip", kpCount == 0
                ? "已发布计划（未选择知识点，不生成记忆曲线提醒）"
                : "已发布计划并为 " + kpCount + " 个知识点生成 " + reminderCount + " 条记忆曲线提醒");
        return data;
    }

    /**
     * 按班级发布：给选中的班内学生各建一份计划 + 记忆曲线提醒。
     * selectedStudentIds 为空表示全班；显式传空集合视为非法（至少保留一名学生）。
     * 提醒写入各学生的 user_id 下，因此会出现在对应学生的「今日任务」中。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> publishToClass(Long classId, List<Long> selectedStudentIds,
                                              StudyPlanCreateRequest req) {
        Long teacherId = operator();
        if (teacherId == null || !enrollmentMapper.teacherHasClass(teacherId, classId)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "无权给该班级发布任务，请选择自己负责的班级");
        }
        List<Long> classStudentIds = enrollmentMapper.students(classId).stream()
                .map(account -> Long.valueOf(account.id()))
                .toList();
        if (classStudentIds.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "该班级暂无在籍学生，无法发布任务");
        }
        List<Long> studentIds = classStudentIds;
        if (selectedStudentIds != null) {
            if (selectedStudentIds.isEmpty()) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "请至少选择一名学生再发布");
            }
            studentIds = selectedStudentIds.stream().distinct().toList();
            if (!classStudentIds.containsAll(studentIds)) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "所选学生不在该班级中，请刷新名单后重试");
            }
        }
        for (Long studentId : studentIds) {
            requireStudent(studentId);
        }
        validateCourseRef(req);
        int kpCount = kpCount(req);
        int reminderCount = kpCount * STAGE_OFFSET_DAYS.length;
        for (Long studentId : studentIds) {
            createPlanForStudent(studentId, req);
        }
        int total = reminderCount * studentIds.size();
        log.info("班级学习任务发布成功 classId={} studentCount={} kpCount={} reminderTotal={} operator={}",
                classId, studentIds.size(), kpCount, total, teacherId);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("classId", classId);
        data.put("studentCount", studentIds.size());
        data.put("kpCount", kpCount);
        data.put("reminderCountPerStudent", reminderCount);
        data.put("reminderTotal", total);
        data.put("tip", total == 0
                ? "已向班级 " + classId + " 的 " + studentIds.size() + " 名学生各发布 1 份计划（未选择知识点，不生成记忆曲线提醒）"
                : "已向班级 " + classId + " 的 " + studentIds.size()
                    + " 名学生各发布 1 份计划，共生成 " + total + " 条记忆曲线提醒");
        return data;
    }

    /** 写一条 study_plan + 按知识点生成 6 条记忆曲线提醒（不做学生归属校验） */
    private StudyPlan createPlanForStudent(Long userId, StudyPlanCreateRequest req) {
        if (req.getEndDate() != null && req.getEndDate().isBefore(req.getStartDate())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }
        int kpCount = kpCount(req);
        int reminderCount = kpCount * STAGE_OFFSET_DAYS.length;

        StudyPlan plan = new StudyPlan();
        plan.setUserId(userId);
        plan.setCourseId(req.getCourseId());
        plan.setCustomCourseId(req.getCustomCourseId());
        plan.setPlanType(req.getPlanType());
        plan.setTitle(req.getTitle().trim());
        plan.setSourceType(2); // 2 手动创建（教师/学生发布）
        plan.setStartDate(req.getStartDate());
        plan.setEndDate(req.getEndDate());
        // 开始日期不晚于今天即视为进行中，否则未开始
        plan.setStatus(req.getStartDate().isAfter(LocalDate.now()) ? 0 : 1);
        plan.setProgress(0);
        plan.setItemCount(reminderCount);
        plan.setFinishedCount(0);
        studyPlanMapper.insert(plan);

        if (req.getKpTasks() != null) {
            for (KpTaskItem item : req.getKpTasks()) {
                LocalDateTime baseTime = item.getRemindAt() != null
                        ? item.getRemindAt()
                        : req.getStartDate().atTime(DEFAULT_REMIND_TIME);
                String baseContent = item.getRemindContent() == null || item.getRemindContent().isBlank()
                        ? DEFAULT_CONTENT
                        : item.getRemindContent().trim();

                for (int i = 0; i < STAGE_OFFSET_DAYS.length; i++) {
                    ReviewReminder reminder = new ReviewReminder();
                    reminder.setPlanId(plan.getId());
                    reminder.setUserId(userId);
                    reminder.setKpId(item.getKpId());
                    reminder.setStage(i + 1);
                    reminder.setRemindAt(baseTime.plusDays(STAGE_OFFSET_DAYS[i]));
                    reminder.setRemindContent(baseContent + "（" + STAGE_LABELS[i] + "）");
                    reminder.setStatus(0);
                    reviewReminderMapper.insert(reminder);
                }
            }
        }
        return plan;
    }

    /** 知识点清单可空：未选择知识点时返回 0，不生成记忆曲线提醒 */
    private int kpCount(StudyPlanCreateRequest req) {
        return req.getKpTasks() == null ? 0 : req.getKpTasks().size();
    }

    /**
     * 校验学习计划关联的课程：正式开课记录 course.id 与自建课 custom_course_id 二选一，均可空。
     * 教师只能关联自己负责的课程；教务可关联任意存在的课程。
     */
    private void validateCourseRef(StudyPlanCreateRequest req) {
        boolean hasOfficial = req.getCourseId() != null;
        boolean hasCustom = req.getCustomCourseId() != null;
        if (hasOfficial && hasCustom) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "一次只能关联一门课程");
        }
        boolean admin = permissionService.hasRole("admin");
        long teacherId = SecurityUtils.currentUserId();
        if (hasOfficial) {
            if (studyPlanMapper.selectCourseName(req.getCourseId()) == null) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "关联的课程不存在或已删除");
            }
            if (!admin && !enrollmentMapper.teacherHasOfficialCourse(teacherId, req.getCourseId())) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "只能关联自己负责的课程");
            }
        }
        if (hasCustom) {
            if (studyPlanMapper.selectCustomCourseName(req.getCustomCourseId()) == null) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "关联的课程不存在或已删除");
            }
            if (!admin && !courseMapper.ownsCustomCourse(teacherId, req.getCustomCourseId())) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "只能关联自己的自建课程");
            }
        }
    }

    /**
     * 校验接收任务的对象：必须存在、是学生且账号正常。
     * 提前拦截，避免直接落到 study_plan.user_id 外键上抛 500。
     */
    private void requireStudent(Long userId) {
        User user = userId == null ? null : userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    "接收任务的学生不存在（userId=" + userId + "），请重新选择学生");
        }
        if (!Integer.valueOf(1).equals(user.getRole())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    "账号 " + user.getUserNo() + " 不是学生，无法发布学习任务");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    "学生账号 " + user.getUserNo() + " 已被禁用，无法发布学习任务");
        }
    }

    /** 当前请求的操作人；无登录上下文场景返回 null */
    private Long operator() {
        try {
            return SecurityUtils.currentUserId();
        } catch (Exception e) {
            log.warn("获取当前操作人失败，按无登录上下文处理", e);
            return null;
        }
    }
}
