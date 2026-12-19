package com.edu.aitutor.module.portrait.mapper;

import com.edu.aitutor.module.portrait.entity.UserPortraitTag;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

/**
 * 用户画像标签 Mapper：upsert（user_id 唯一键冲突即更新）+ 按用户查。
 */
@Mapper
public interface UserPortraitTagMapper {

    /**
     * 写入或更新某用户画像。依赖 user_portrait_tag.uk_user_id 唯一键实现 upsert。
     */
    @Insert("insert into user_portrait_tag " +
            "(user_id, active_level, pref_type, avg_stay_ms, total_events, " +
            " click_count, like_count, favorite_count, share_count, stat_date, window_days) " +
            "values (#{userId}, #{activeLevel}, #{prefType}, #{avgStayMs}, #{totalEvents}, " +
            " #{clickCount}, #{likeCount}, #{favoriteCount}, #{shareCount}, #{statDate}, #{windowDays}) " +
            "on duplicate key update " +
            "active_level=values(active_level), pref_type=values(pref_type), avg_stay_ms=values(avg_stay_ms), " +
            "total_events=values(total_events), click_count=values(click_count), like_count=values(like_count), " +
            "favorite_count=values(favorite_count), share_count=values(share_count), " +
            "stat_date=values(stat_date), window_days=values(window_days), update_time=now()")
    int upsert(UserPortraitTag tag);

    @Select("select * from user_portrait_tag where user_id = #{userId}")
    @Results({
            @Result(column = "id", property = "id"),
            @Result(column = "user_id", property = "userId"),
            @Result(column = "active_level", property = "activeLevel"),
            @Result(column = "pref_type", property = "prefType"),
            @Result(column = "avg_stay_ms", property = "avgStayMs"),
            @Result(column = "total_events", property = "totalEvents"),
            @Result(column = "click_count", property = "clickCount"),
            @Result(column = "like_count", property = "likeCount"),
            @Result(column = "favorite_count", property = "favoriteCount"),
            @Result(column = "share_count", property = "shareCount"),
            @Result(column = "stat_date", property = "statDate"),
            @Result(column = "window_days", property = "windowDays"),
            @Result(column = "update_time", property = "updateTime")
    })
    UserPortraitTag findByUserId(@Param("userId") Long userId);
}
