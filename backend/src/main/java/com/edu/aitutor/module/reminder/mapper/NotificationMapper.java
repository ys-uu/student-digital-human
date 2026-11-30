package com.edu.aitutor.module.reminder.mapper;

import com.edu.aitutor.module.reminder.entity.Notification;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 通知 Mapper。
 * 插入依赖 notification.uk_biz(biz_type,biz_id) 唯一键实现幂等：
 * on duplicate key update id=id 为 noop，重复插入返回 0 行（不报错、不重复）。
 */
@Mapper
public interface NotificationMapper {

    /**
     * 是否已存在同业务通知（应用层幂等判断，避免依赖 affected rows 语义）。
     */
    @Select("select count(*) from notification where biz_type = #{bizType} and biz_id = #{bizId}")
    int existsByBiz(@Param("bizType") int bizType, @Param("bizId") Long bizId);

    /** 普通插入（调用前应已通过 existsByBiz 判重；uk_biz 唯一键作为并发兜底） */
    @Insert("insert into notification (user_id, biz_type, biz_id, title, content, send_channel) " +
            "values (#{userId}, #{bizType}, #{bizId}, #{title}, #{content}, #{sendChannel})")
    int insert(Notification notification);

    /** 按用户倒序查最近通知 */
    @Select("select * from notification where user_id = #{userId} order by send_at desc limit #{limit}")
    List<Notification> findByUserId(@Param("userId") Long userId, @Param("limit") int limit);

    /** 未读数 */
    @Select("select count(*) from notification where user_id = #{userId} and read_status = 0")
    int countUnread(@Param("userId") Long userId);

    /** 标记已读（仅本人、仅未读），返回受影响行数 */
    @Update("update notification set read_status = 1, read_at = now() " +
            "where id = #{id} and user_id = #{userId} and read_status = 0")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    /** 按主键查通知（删除前校验归属与业务类型） */
    @Select("select * from notification where id = #{id}")
    Notification findById(@Param("id") Long id);

    /** 删除某学生的一条通知，返回受影响行数 */
    @Delete("delete from notification where id = #{id} and user_id = #{userId}")
    int deleteById(@Param("id") Long id, @Param("userId") Long userId);

    /** 清空某学生的全部通知，返回受影响行数 */
    @Delete("delete from notification where user_id = #{userId}")
    int deleteByUser(@Param("userId") Long userId);
}
