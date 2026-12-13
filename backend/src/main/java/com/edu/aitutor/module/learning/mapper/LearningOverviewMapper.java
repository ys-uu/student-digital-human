package com.edu.aitutor.module.learning.mapper;

import com.edu.aitutor.module.learning.dto.LearningData;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 预习与复习（FR-05）只读聚合查询。
 *
 * <p>全部为纯查询，不写库；数据来自既有的 study_stat_daily / homework / knowledge_mastery /
 * review_reminder / study_plan，不新增表。</p>
 */
@Mapper
public interface LearningOverviewMapper {

    /** 今日有效学习时长（分钟） */
    @Select("select coalesce(sum(effective_minutes),0) from study_stat_daily " +
            "where user_id = #{userId} and stat_date = curdate() and is_deleted = 0")
    int todayMinutes(@Param("userId") long userId);

    /** 有学习记录（≥5 分钟）的日期，用于计算连续打卡 */
    @Select("select stat_date from study_stat_daily " +
            "where user_id = #{userId} and is_deleted = 0 and effective_minutes >= 5 " +
            "order by stat_date desc limit 400")
    List<LocalDate> recentStudyDates(@Param("userId") long userId);

    /** 待完成作业：已发布作业中本人未提交的条数 */
    @Select("""
            select count(*)
            from homework h
            join class_member cm on cm.class_id = h.class_id
                 and cm.user_id = #{userId} and cm.member_type = 1 and cm.is_deleted = 0
            left join homework_submission hs on hs.homework_id = h.id
                 and hs.user_id = #{userId} and hs.is_deleted = 0
            where h.is_deleted = 0 and h.status = 1
              and (hs.id is null or hs.submit_status = 0)
            """)
    int pendingHomework(@Param("userId") long userId);

    /** 知识掌握度（无记录时返回 null，前端显示“暂无”） */
    @Select("select round(avg(mastery_score)) from knowledge_mastery " +
            "where user_id = #{userId} and is_deleted = 0")
    Integer masteryRate(@Param("userId") long userId);

    /** 记忆保持率：知识掌握表里的复习完成度均值 */
    @Select("select round(avg(review_completion)) from knowledge_mastery " +
            "where user_id = #{userId} and is_deleted = 0")
    Integer retention(@Param("userId") long userId);

    /** 预习计划数（plan_type=1） */
    @Select("select count(*) from study_plan where user_id = #{userId} and plan_type = 1 and is_deleted = 0")
    int previewPlanCount(@Param("userId") long userId);

    /** 复习/备考计划数（plan_type in 2,3） */
    @Select("select count(*) from study_plan where user_id = #{userId} and plan_type in (2,3) and is_deleted = 0")
    int reviewPlanCount(@Param("userId") long userId);

    /** 今日到点未完成的任务，按计划类型分组（预习 / 复习），并统计逾期数 */
    @Select("""
            select sp.plan_type as planType,
                   cast(sum(case when rr.status = 0 and rr.remind_at < curdate() + interval 1 day
                                 then 1 else 0 end) as signed) as pendingToday,
                   cast(sum(case when rr.status = 0 and rr.remind_at < curdate()
                                 then 1 else 0 end) as signed) as overdue
            from review_reminder rr
            join study_plan sp on sp.id = rr.plan_id and sp.is_deleted = 0
            where rr.user_id = #{userId} and rr.is_deleted = 0
              and rr.status = 0 and rr.remind_at < curdate() + interval 1 day
            group by sp.plan_type
            """)
    List<LearningData.PlanTypeCount> pendingByPlanType(@Param("userId") long userId);

    /** 记忆曲线：各阶段的任务总数与已完成数 */
    @Select("""
            select stage, count(*) as total, cast(sum(status = 1) as signed) as done
            from review_reminder
            where user_id = #{userId} and is_deleted = 0
            group by stage
            order by stage
            """)
    List<LearningData.StageRow> stageStats(@Param("userId") long userId);
}
