package com.edu.aitutor.module.studyplan.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.reminder.mapper.ReviewReminderMapper;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData;
import com.edu.aitutor.module.studyplan.entity.StudyPlan;
import com.edu.aitutor.module.studyplan.mapper.StudyPlanMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 今日任务到期状态、完成任务幂等与进度回写。
 */
@ExtendWith(MockitoExtension.class)
class PlanTaskServiceTest {

    private static final long STUDENT_ID = 6L;
    private static final long PLAN_ID = 10L;
    private static final long TASK_ID = 50L;

    @Mock
    private ReviewReminderMapper reviewReminderMapper;
    @Mock
    private StudyPlanMapper studyPlanMapper;

    @InjectMocks
    private PlanTaskService service;

    @Test
    @DisplayName("今日任务按已完成/逾期/待办标记 dueStatus 3/2/1")
    void today_marks_due_status() {
        LocalDate today = LocalDate.now();
        when(reviewReminderMapper.findTodayByUser(STUDENT_ID)).thenReturn(List.of(
                row(1L, 1, today.minusDays(3).atTime(20, 0)),
                row(2L, 0, today.minusDays(1).atTime(20, 0)),
                row(3L, 0, today.atTime(20, 0))));

        List<PlanTaskData.TodayTaskItem> items = service.today(STUDENT_ID);

        assertThat(items).hasSize(3);
        assertThat(items).extracting(PlanTaskData.TodayTaskItem::dueStatus).containsExactly(3, 2, 1);
        assertThat(items).extracting(PlanTaskData.TodayTaskItem::stageLabel).containsExactly("当天", "当天", "当天");
    }

    @Test
    @DisplayName("首次完成任务：repeated=false，回写进度 100%、计划状态 2")
    void finish_first_time_writes_progress() {
        when(reviewReminderMapper.findByIdAndUser(TASK_ID, STUDENT_ID))
                .thenReturn(reminder(0), reminder(1));
        when(reviewReminderMapper.finish(TASK_ID, STUDENT_ID)).thenReturn(1);
        when(reviewReminderMapper.countFinishedByPlan(PLAN_ID)).thenReturn(6);
        when(studyPlanMapper.findById(PLAN_ID)).thenReturn(plan(6, 1));

        PlanTaskData.FinishTaskResult result = service.finish(TASK_ID, STUDENT_ID);

        assertThat(result.repeated()).isFalse();
        assertThat(result.status()).isEqualTo(1);
        assertThat(result.planFinishedCount()).isEqualTo(6);
        assertThat(result.planProgress()).isEqualTo(100);
        verify(studyPlanMapper).updateProgress(PLAN_ID, 6, 100, 2);
    }

    @Test
    @DisplayName("重复完成任务：repeated=true，不重复写库、不重复回写进度")
    void finish_repeated_does_not_write_again() {
        when(reviewReminderMapper.findByIdAndUser(TASK_ID, STUDENT_ID))
                .thenReturn(reminder(1), reminder(1));
        when(reviewReminderMapper.countFinishedByPlan(PLAN_ID)).thenReturn(1);
        when(studyPlanMapper.findById(PLAN_ID)).thenReturn(plan(6, 1));

        PlanTaskData.FinishTaskResult result = service.finish(TASK_ID, STUDENT_ID);

        assertThat(result.repeated()).isTrue();
        assertThat(result.planProgress()).isEqualTo(17);
        verify(reviewReminderMapper, never()).finish(anyLong(), anyLong());
        verify(studyPlanMapper, never()).updateProgress(anyLong(), anyInt(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("任务不存在或不属于该学生时抛出业务异常")
    void finish_missing_task_throws() {
        when(reviewReminderMapper.findByIdAndUser(TASK_ID, STUDENT_ID)).thenReturn(null);

        assertThatThrownBy(() -> service.finish(TASK_ID, STUDENT_ID))
                .isInstanceOf(BusinessException.class);

        verify(reviewReminderMapper, never()).finish(anyLong(), anyLong());
    }

    private PlanTaskData.TodayTaskRow row(long taskId, int status, LocalDateTime remindAt) {
        return new PlanTaskData.TodayTaskRow(taskId, PLAN_ID, "测试计划", 2L, "高等数学",
                9L, "极限", 1, remindAt, "抽背", status, null);
    }

    private ReviewReminder reminder(int status) {
        ReviewReminder reminder = new ReviewReminder();
        reminder.setId(TASK_ID);
        reminder.setPlanId(PLAN_ID);
        reminder.setUserId(STUDENT_ID);
        reminder.setStage(1);
        reminder.setStatus(status);
        return reminder;
    }

    private StudyPlan plan(int itemCount, int status) {
        StudyPlan plan = new StudyPlan();
        plan.setId(PLAN_ID);
        plan.setUserId(STUDENT_ID);
        plan.setItemCount(itemCount);
        plan.setFinishedCount(0);
        plan.setProgress(0);
        plan.setStatus(status);
        return plan;
    }
}
