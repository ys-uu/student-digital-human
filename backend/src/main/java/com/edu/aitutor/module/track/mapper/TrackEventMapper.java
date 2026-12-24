package com.edu.aitutor.module.track.mapper;

import com.edu.aitutor.module.portrait.dto.UserPortraitStatRow;
import com.edu.aitutor.module.track.entity.TrackEvent;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 埋点事件流水 Mapper。
 * 注意：批量插入用一条 SQL，禁止循环单条，避免高并发下连接数爆炸。
 */
@Mapper
public interface TrackEventMapper {

    // ===== 【2.4 写入行为日志｜开始】 ===== 每个事件对应 track_event 表的一行，foreach 将多行拼成一次 INSERT。
    /**
     * 批量插入事件流水。values 最多 500 条，由 Service 层分片控制。
     */
    @Insert("<script>" +
            "insert into track_event (user_id, event_type, target_type, target_id, page_path, stay_ms, client_ts, session_id) values " +
            "<foreach collection='list' item='e' separator=','>" +
            "(#{e.userId}, #{e.eventType}, #{e.targetType}, #{e.targetId}, #{e.pagePath}, #{e.stayMs}, #{e.clientTs}, #{e.sessionId})" +
            "</foreach>" +
            "</script>")
    int insertBatch(@Param("list") List<TrackEvent> list);
    // ===== 【2.4 写入行为日志｜结束】 =====

    @Select("""
            <script>
            select c.id from teacher_custom_course c
            join sys_user teacher on teacher.id = c.teacher_id and teacher.status = 1 and teacher.is_deleted = 0
            where c.published_at is not null and c.id in
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> publishedCustomCourseIds(@Param("ids") List<Long> ids);

    /**
     * 统计指定用户在 [start, end) 区间内的事件数（画像 Job 用，命中 idx_user_time）。
     */
    @org.apache.ibatis.annotations.Select(
            "select event_type, count(*) as cnt, ifnull(sum(stay_ms),0) as stay_sum " +
            "from track_event where user_id = #{userId} and create_time >= #{start} and create_time < #{end} " +
            "group by event_type")
    List<java.util.Map<String, Object>> statByUserAndRange(@Param("userId") Long userId,
                                                           @Param("start") java.time.LocalDateTime start,
                                                           @Param("end") java.time.LocalDateTime end);

    /**
     * 画像聚合：按用户汇总 [start, end) 区间内各事件计数与停留总和，一条 SQL 出全部活跃用户。
     * 命中 idx_user_time / idx_type_time，由 UserPortraitJob 每日调用。
     */
    @Select("select user_id, " +
            "sum(case when event_type='click' then 1 else 0 end) as click_cnt, " +
            "sum(case when event_type='like' then 1 else 0 end) as like_cnt, " +
            "sum(case when event_type='favorite' then 1 else 0 end) as favorite_cnt, " +
            "sum(case when event_type='share' then 1 else 0 end) as share_cnt, " +
            "sum(case when event_type='stay' then 1 else 0 end) as stay_cnt, " +
            "ifnull(sum(stay_ms),0) as stay_sum " +
            "from track_event where create_time >= #{start} and create_time < #{end} " +
            "group by user_id")
    @Results({
            @Result(column = "user_id", property = "userId"),
            @Result(column = "click_cnt", property = "clickCnt"),
            @Result(column = "like_cnt", property = "likeCnt"),
            @Result(column = "favorite_cnt", property = "favoriteCnt"),
            @Result(column = "share_cnt", property = "shareCnt"),
            @Result(column = "stay_cnt", property = "stayCnt"),
            @Result(column = "stay_sum", property = "staySum")
    })
    List<UserPortraitStatRow> statPortraitByRange(@Param("start") java.time.LocalDateTime start,
                                                  @Param("end") java.time.LocalDateTime end);
}
