package com.edu.aitutor.module.studyplan.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import com.edu.aitutor.module.studyplan.dto.KpTaskItem;
import com.edu.aitutor.module.studyplan.dto.StudentOption;
import com.edu.aitutor.module.studyplan.dto.StudyPlanCreateRequest;
import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import com.edu.aitutor.module.studyplan.mapper.StudyPlanMapper;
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

    @Resource
    private StudyPlanMapper studyPlanMapper;
    @Resource
    private ReviewReminderMapper reviewReminderMapper;
    @Resource
    private UserMapper userMapper;

    /**
     * 可接收学习任务的学生列表（发布页下拉）。
     */
    public List<StudentOption> listStudents() {
        return userMapper.selectActiveStudents().stream()
                .map(user -> new StudentOption(user.getId(), user.getUserNo(), user.getRealName()))
                .toList();
    }

    /**
     * 发布学习任务：写计划 + 生成记忆曲线提醒。
     *
     * @param userId 接收任务的学生 user_id
     * @param req    发布参数
     * @return planId / kpCount / reminderCount 等
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> publish(Long userId, StudyPlanCreateRequest req) {
        requireStudent(userId);

        if (req.getEndDate() != null && req.getEndDate().isBefore(req.getStartDate())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "结束日期不能早于开始日期");
        }

        int kpCount = req.getKpTasks().size();
        int reminderCount = kpCount * STAGE_OFFSET_DAYS.length;

        StudyPlan plan = new StudyPlan();
        plan.setUserId(userId);
        plan.setCourseId(req.getCourseId());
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

        log.info("[学习计划] 发布完成 planId={} userId={} 知识点 {} 个，生成提醒 {} 条",
                plan.getId(), userId, kpCount, reminderCount);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("planId", plan.getId());
        data.put("kpCount", kpCount);
        data.put("reminderCount", reminderCount);
        data.put("tip", "已发布计划并为 " + kpCount + " 个知识点生成 " + reminderCount + " 条记忆曲线提醒");
        return data;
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
}
