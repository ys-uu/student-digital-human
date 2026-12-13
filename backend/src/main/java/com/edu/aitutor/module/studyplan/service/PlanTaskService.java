package com.edu.aitutor.module.studyplan.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData.FinishTaskResult;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData.TodayTaskItem;
import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import com.edu.aitutor.module.studyplan.mapper.StudyPlanMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 今日任务与任务完成服务（接口文档 9.4 / 9.5）。
 *
 * <p>完成操作的口径（与 D 约定）：
 * <ul>
 *   <li>仅允许完成本人任务（user_id 归属校验）；</li>
 *   <li>重复完成保持同一完成状态，不重复计数（条件 update + count 回写）；</li>
 *   <li>通知已读与任务完成是两个独立状态，本服务不触碰 notification。</li>
 * </ul>
 */
@Slf4j
@Service
public class PlanTaskService {

    @Resource
    private ReviewReminderMapper reviewReminderMapper;
    @Resource
    private StudyPlanMapper studyPlanMapper;

    /** 9.4 今日任务：今日/逾期未完成 + 今日已完成 */
    @Transactional(readOnly = true)
    public List<TodayTaskItem> today(long userId) {
        LocalDate today = LocalDate.now();
        return reviewReminderMapper.findTodayByUser(userId).stream()
                .map(row -> {
                    int dueStatus;
                    if (row.status() != null && row.status() == 1) {
                        dueStatus = 3; // 今日已完成
                    } else if (row.remindAt() != null && row.remindAt().toLocalDate().isBefore(today)) {
                        dueStatus = 2; // 已逾期
                    } else {
                        dueStatus = 1; // 今日待办
                    }
                    return new TodayTaskItem(row.taskId(), row.planId(), row.planTitle(), row.courseId(),
                            row.courseName(), row.kpId(), row.kpName(), row.stage(),
                            StudyPlanService.stageLabel(row.stage()), row.remindAt(), row.remindContent(),
                            row.status(), row.finishedAt(), dueStatus);
                })
                .toList();
    }

    /** 9.5 完成任务：校验归属 + 幂等 + 回写计划进度 */
    @Transactional(rollbackFor = Exception.class)
    public FinishTaskResult finish(long taskId, long userId) {
        ReviewReminder reminder = reviewReminderMapper.findByIdAndUser(taskId, userId);
        if (reminder == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "任务不存在或无权操作");
        }

        boolean repeated = reminder.getStatus() != null && reminder.getStatus() == 1;
        if (!repeated) {
            int affected = reviewReminderMapper.finish(taskId, userId);
            if (affected == 0) {
                // 并发下已被完成，保持同一状态，不重复计数
                repeated = true;
            }
        }

        ReviewReminder latest = reviewReminderMapper.findByIdAndUser(taskId, userId);

        Integer finishedCount = null;
        Integer progress = null;
        if (latest.getPlanId() != null) {
            StudyPlan plan = studyPlanMapper.findById(latest.getPlanId());
            if (plan != null) {
                finishedCount = reviewReminderMapper.countFinishedByPlan(plan.getId());
                int itemCount = plan.getItemCount() == null ? 0 : plan.getItemCount();
                progress = itemCount > 0 ? (int) Math.round(finishedCount * 100.0 / itemCount) : 0;
                int status = (itemCount > 0 && finishedCount >= itemCount)
                        ? 2
                        : (plan.getStatus() == null || plan.getStatus() < 1 ? 1 : plan.getStatus());
                if (!repeated) {
                    studyPlanMapper.updateProgress(plan.getId(), finishedCount, progress, status);
                }
            }
        }

        log.info("任务完成 taskId={} userId={} repeated={} planFinishedCount={}", taskId, userId, repeated, finishedCount);
        return new FinishTaskResult(taskId, latest.getStatus(), latest.getFinishedAt(), repeated,
                latest.getPlanId(), progress, finishedCount);
    }
}
