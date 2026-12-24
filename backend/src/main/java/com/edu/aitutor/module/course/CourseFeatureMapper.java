package com.edu.aitutor.module.course;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CourseFeatureMapper {
    record WindowSignal(String courseId, long studentId, int subjectType, double heat, double interest,
                        long impressions5m, long clicks5m) {}

    @Select("""
            select coalesce(max(id), 0) from track_event
            where target_type = 'custom_course' and create_time >= current_timestamp - interval 25 hour
            """)
    long latestEventId();
    // ===== 【3.1 时间窗口与行为权重｜开始】 ===== 按学生和课程统计近 24 小时热度、近 1 小时兴趣和近 5 分钟曝光及点击次数。
    //统计窗口与行为权重
    @Select("""
            with events as (
                select distinct user_id, target_id, event_type, stay_ms, client_ts, session_id
                from track_event
                where target_type = 'custom_course'
                  and create_time >= current_timestamp - interval 25 hour
                  and client_ts between #{dayAgo} and #{asOf}
                  and event_type in ('click', 'share', 'stay', 'course_rec_view')
            )
            select c.id as course_id, e.user_id as student_id, c.subject_type,
                   max(e.event_type = 'click') + 4 * max(e.event_type = 'share')
                   + least(sum(case when e.event_type = 'stay' then coalesce(e.stay_ms, 0) else 0 end), 60000) / 30000.0 as heat,
                   max(e.event_type = 'click' and e.client_ts >= #{hourAgo})
                   + 4 * max(e.event_type = 'share' and e.client_ts >= #{hourAgo})
                   + least(sum(case when e.event_type = 'stay' and e.client_ts >= #{hourAgo}
                       then coalesce(e.stay_ms, 0) else 0 end), 60000) / 30000.0 as interest,
                   sum(e.event_type = 'course_rec_view' and e.client_ts >= #{fiveMinutesAgo}) as impressions5m,
                   sum(e.event_type = 'click' and e.client_ts >= #{fiveMinutesAgo}) as clicks5m
            from events e
            join teacher_custom_course c on c.id = e.target_id and c.published_at is not null
            join sys_user u on u.id = e.user_id and u.status = 1 and u.is_deleted = 0 and u.role = 1
            group by e.user_id, c.id, c.subject_type
            union all
            select c.id, r.student_id, c.subject_type,
                   case r.reaction_type when 'LIKE' then 3 when 'FAVORITE' then 5 else 6 end,
                   case when r.update_time >= current_timestamp - interval 1 hour
                        then case r.reaction_type when 'LIKE' then 3 when 'FAVORITE' then 5 else 6 end
                        else 0 end,
                   0, 0
            from student_custom_course_action r
            join teacher_custom_course c on c.id = r.course_id and c.published_at is not null
            join sys_user u on u.id = r.student_id and u.status = 1 and u.is_deleted = 0 and u.role = 1
            where r.reaction_type in ('LIKE', 'FAVORITE', 'SELECT') and r.active = 1
              and r.update_time >= current_timestamp - interval 24 hour
            """)
    List<WindowSignal> currentWindow(@Param("asOf") long asOf, @Param("dayAgo") long dayAgo,
                                     @Param("hourAgo") long hourAgo, @Param("fiveMinutesAgo") long fiveMinutesAgo);
    // ===== 【3.1 时间窗口与行为权重｜结束】 =====
}
