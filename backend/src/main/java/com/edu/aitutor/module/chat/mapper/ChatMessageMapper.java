package com.edu.aitutor.module.chat.mapper;

import com.edu.aitutor.module.chat.entity.ChatMessage;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 对话消息 Mapper（chat_message 表）。
 *
 * <p>消息仅追加，业务上不提供物理删除，因此只有 insert 与状态更新。</p>
 */
@Mapper
public interface ChatMessageMapper {

    @Insert("insert into chat_message (session_id, sender_role, msg_type, content, media_url, "
            + "voice_duration, cited_sources, guide_stage, feedback, reply_duration_ms) "
            + "values (#{sessionId}, #{senderRole}, #{msgType}, #{content}, #{mediaUrl}, "
            + "#{voiceDuration}, #{citedSources}, #{guideStage}, #{feedback}, #{replyDurationMs})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ChatMessage message);

    /** 会话内的消息时间线（按 id 升序，天然是插入顺序） */
    @Select("select * from chat_message where session_id = #{sessionId} order by id asc")
    List<ChatMessage> listBySession(@Param("sessionId") Long sessionId);

    /** 取会话最近 N 条消息（倒序取再正序返回），供 Python 拉上下文时控制 token 预算 */
    @Select("select * from (select * from chat_message where session_id = #{sessionId} "
            + "order by id desc limit #{limit}) t order by t.id asc")
    List<ChatMessage> listRecent(@Param("sessionId") Long sessionId, @Param("limit") int limit);

    @Select("select * from chat_message where id = #{id}")
    ChatMessage findById(@Param("id") Long id);

    /** 学生反馈：0 未评价，1 有用，2 看不懂 */
    @Update("update chat_message set feedback = #{feedback} where id = #{id}")
    int updateFeedback(@Param("id") Long id, @Param("feedback") Integer feedback);
}