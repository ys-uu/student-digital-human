package com.edu.aitutor.module.chat.mapper;

import com.edu.aitutor.module.chat.entity.ChatSession;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 对话会话 Mapper（chat_session 表）。
 */
@Mapper
public interface ChatSessionMapper {

    @Insert("insert into chat_session (session_no, user_id, course_id, kp_id, kb_id, scene_type, title, "
            + "status, message_count) values (#{sessionNo}, #{userId}, #{courseId}, #{kpId}, #{kbId}, "
            + "#{sceneType}, #{title}, #{status}, #{messageCount})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ChatSession session);

    /** 按主键查会话（未删除）。调用方必须再用 userId 校验归属。 */
    @Select("select * from chat_session where id = #{id} and is_deleted = 0")
    ChatSession findById(@Param("id") Long id);

    /** 分页查询某学生的会话列表，可按课程 / 场景 / 状态过滤 */
    @Select("<script>"
            + "select * from chat_session where user_id = #{userId} and is_deleted = 0"
            + "<if test='courseId != null'> and course_id = #{courseId}</if>"
            + "<if test='sceneType != null'> and scene_type = #{sceneType}</if>"
            + "<if test='status != null'> and status = #{status}</if>"
            + " order by coalesce(last_message_at, create_time) desc, id desc"
            + " limit #{offset}, #{pageSize}"
            + "</script>")
    List<ChatSession> pageByUser(@Param("userId") Long userId,
                                 @Param("courseId") Long courseId,
                                 @Param("sceneType") Integer sceneType,
                                 @Param("status") Integer status,
                                 @Param("offset") int offset,
                                 @Param("pageSize") int pageSize);

    /** 会话总数，与 pageByUser 条件一致 */
    @Select("<script>"
            + "select count(1) from chat_session where user_id = #{userId} and is_deleted = 0"
            + "<if test='courseId != null'> and course_id = #{courseId}</if>"
            + "<if test='sceneType != null'> and scene_type = #{sceneType}</if>"
            + "<if test='status != null'> and status = #{status}</if>"
            + "</script>")
    long countByUser(@Param("userId") Long userId,
                     @Param("courseId") Long courseId,
                     @Param("sceneType") Integer sceneType,
                     @Param("status") Integer status);

    /** 新消息到达：消息数 +2（学生提问 + 数字人回答），并刷新最近消息时间 */
    @Update("update chat_session set message_count = message_count + #{delta}, "
            + "last_message_at = now() where id = #{id} and is_deleted = 0")
    int increaseMessageCount(@Param("id") Long id, @Param("delta") int delta);

    /** 结束会话 */
    @Update("update chat_session set status = 0 where id = #{id} and is_deleted = 0")
    int close(@Param("id") Long id);

    /**
     * 切换会话挂载的课程与知识库（对话中切换课程用）。
     * <p>
     * kbId 允许为 null：课程没有建知识库时清空挂载，AI 退化为通用回答。
     * 只改这两列，不动消息历史与标题，切换前的问答仍然可查。
     */
    @Update("update chat_session set course_id = #{courseId}, kb_id = #{kbId} "
            + "where id = #{id} and is_deleted = 0")
    int updateCourseAndKb(@Param("id") Long id,
                          @Param("courseId") Long courseId,
                          @Param("kbId") Long kbId);

    /**
     * 逻辑删除会话（学生删除自己的历史对话）。
     * <p>
     * 只置 is_deleted = 1：会话与消息记录保留，便于审计与误删排查；
     * 列表/详情查询本来就带 {@code is_deleted = 0}，删除后即从界面上消失。
     */
    @Update("update chat_session set is_deleted = 1, update_time = current_timestamp "
            + "where id = #{id} and user_id = #{userId} and is_deleted = 0")
    int softDelete(@Param("id") Long id, @Param("userId") Long userId);
}