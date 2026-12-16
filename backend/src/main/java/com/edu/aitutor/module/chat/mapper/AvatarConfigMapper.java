package com.edu.aitutor.module.chat.mapper;

import com.edu.aitutor.module.chat.entity.AvatarConfig;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 数字人配置 Mapper（avatar_config 表）。
 */
@Mapper
public interface AvatarConfigMapper {

    /** 取某个学生的默认配置（is_default=1 优先，其次取最新一条） */
    @Select("select * from avatar_config where user_id = #{userId} and is_deleted = 0 "
            + "order by is_default desc, update_time desc limit 1")
    AvatarConfig findByUserId(@Param("userId") Long userId);

    /** 取系统默认模板（user_id=0） */
    @Select("select * from avatar_config where user_id = 0 and is_deleted = 0 "
            + "order by is_default desc, id asc limit 1")
    AvatarConfig findSystemDefault();

    @Select("select * from avatar_config where id = #{id} and is_deleted = 0")
    AvatarConfig findById(@Param("id") Long id);

    /** 新建学生个性化配置 */
    @Insert("insert into avatar_config (user_id, config_name, avatar_style, avatar_image_url, voice_id, "
            + "tone_style, speech_rate, action_config, subject_style, is_default) "
            + "values (#{userId}, #{configName}, #{avatarStyle}, #{avatarImageUrl}, #{voiceId}, "
            + "#{toneStyle}, #{speechRate}, #{actionConfig}, #{subjectStyle}, #{isDefault})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AvatarConfig config);

    /** 更新配置（只更新非空字段由 Service 组装完整实体后覆盖） */
    @Update("update avatar_config set config_name = #{configName}, avatar_style = #{avatarStyle}, "
            + "avatar_image_url = #{avatarImageUrl}, voice_id = #{voiceId}, tone_style = #{toneStyle}, "
            + "speech_rate = #{speechRate}, action_config = #{actionConfig}, subject_style = #{subjectStyle} "
            + "where id = #{id} and is_deleted = 0")
    int update(AvatarConfig config);

    /** 把该学生其它配置的默认标记清掉，保证同一学生只有一条默认配置 */
    @Update("update avatar_config set is_default = 0 where user_id = #{userId} and id <> #{keepId} and is_deleted = 0")
    int clearOtherDefaults(@Param("userId") Long userId, @Param("keepId") Long keepId);
}