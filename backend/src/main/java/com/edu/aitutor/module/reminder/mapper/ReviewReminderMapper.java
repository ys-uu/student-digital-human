package com.edu.aitutor.module.reminder.mapper;

import com.edu.aitutor.module.reminder.entity.ReviewReminder;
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
}
