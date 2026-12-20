package com.edu.aitutor.module.reminder.mapper;

import com.edu.aitutor.module.reminder.entity.ReviewReminder;
import com.edu.aitutor.module.studyplan.dto.PlanTaskData;
import com.edu.aitutor.module.studyplan.dto.PlanViewData;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 复习提醒 Mapper：查到期待提醒 + 造演示数据 + 激活当天计划。
 */
@Mapper
public interface ReviewReminderMapper {

    @Update("update review_reminder set is_deleted = 1 " +
            "where plan_id = #{planId} and user_id = #{userId} and is_deleted = 0")
    int softDeleteByPlan(@Param("planId") Long planId, @Param("userId") Long userId);

    /** 查所有到期且未处理的提醒（status=0 待提醒，remind_at <= now） */
    @Select("select * from review_reminder " +
            "where status = 0 and is_deleted = 0 and remind_at <= now() " +
            "order by remind_at asc")
    List<ReviewReminder> findDue();

    /** 插入一条提醒（演示造数用） */
    @Insert("insert into review_reminder (plan_id, user_id, kp_id, stage, remind_at, remind_content, status) " +
            "values (#{planId}, #{userId}, #{kpId}, #{stage}, #{remindAt}, #{remindContent}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ReviewReminder reminder);

    /**
     * 每天 00:05 激活当天开始的学习计划：
     * 把 start_date = 今天 且 status=0（未开始）的计划置为 1（进行中）。
     * 备注：后续可扩展为按记忆曲线生成当天的 review_reminder。
     */
    @Update("update study_plan set status = 1, update_time = now() " +
            "where start_date = curdate() and status = 0 and is_deleted = 0")
    int activateTodayPlans();

    /**
     * 跳过提醒：删除通知时同步置为「已跳过」，
     * 避免底层 remind_at 仍到期、下一轮扫描又生成同一条通知。
     */
    @Update("update review_reminder set status = 2 where id = #{id} and status = 0")
    int skip(@Param("id") Long id);

    /** 9.3 计划详情的任务项列表（含知识点名，stageLabel 由 Service 填充） */
    @Select("""
            select rr.id as taskId, rr.kp_id as kpId, kp.kp_name as kpName, rr.stage,
                   null as stageLabel,
                   rr.remind_at as remindAt, rr.remind_content as remindContent,
                   rr.status, rr.finished_at as finishedAt
            from review_reminder rr
            left join knowledge_point kp on kp.id = rr.kp_id and kp.is_deleted = 0
            where rr.plan_id = #{planId} and rr.is_deleted = 0
            order by rr.remind_at asc, rr.id asc
            """)
    List<PlanViewData.PlanTaskItem> findByPlanId(@Param("planId") Long planId);

    /** 9.4 今日任务：今日/逾期未完成 + 今日已完成（用于刷新确认完成状态） */
    @Select("""
            select rr.id as taskId, rr.plan_id as planId, sp.title as planTitle,
                   sp.course_id as courseId,
                   coalesce(cc.course_name, tcc.course_name) as courseName,
                   rr.kp_id as kpId, kp.kp_name as kpName, rr.stage,
                   rr.remind_at as remindAt, rr.remind_content as remindContent,
                   rr.status, rr.finished_at as finishedAt
            from review_reminder rr
            left join study_plan sp on sp.id = rr.plan_id and sp.is_deleted = 0
            left join course c on c.id = sp.course_id and c.is_deleted = 0
            left join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join teacher_custom_course tcc on tcc.id = sp.custom_course_id
            left join knowledge_point kp on kp.id = rr.kp_id and kp.is_deleted = 0
            where rr.user_id = #{userId} and rr.is_deleted = 0
              and (
                (rr.status = 0 and rr.remind_at < curdate() + interval 1 day)
                or (rr.status = 1 and rr.finished_at >= curdate())
              )
            order by rr.status asc, rr.remind_at asc
            """)
    List<PlanTaskData.TodayTaskRow> findTodayByUser(@Param("userId") Long userId);

    /** 按主键 + 归属查提醒（完成前校验本人任务） */
    @Select("select * from review_reminder where id = #{id} and user_id = #{userId} and is_deleted = 0")
    ReviewReminder findByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    /** 9.5 完成任务：条件更新，仅 status=0 时生效，天然幂等 */
    @Update("update review_reminder set status = 1, finished_at = now() " +
            "where id = #{id} and user_id = #{userId} and status = 0 and is_deleted = 0")
    int finish(@Param("id") Long id, @Param("userId") Long userId);

    /** 某计划已完成任务数（status=1），用于回写计划进度 */
    @Select("select count(*) from review_reminder where plan_id = #{planId} and status = 1 and is_deleted = 0")
    int countFinishedByPlan(@Param("planId") Long planId);
}
