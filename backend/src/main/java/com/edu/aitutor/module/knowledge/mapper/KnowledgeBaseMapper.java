package com.edu.aitutor.module.knowledge.mapper;

import com.edu.aitutor.module.knowledge.entity.KnowledgeBase;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 知识库 Mapper（注解风格，与既有模块一致）。
 * 可见范围过滤口径：管理员可见全部；普通用户可见自己创建的、公共库、以及所属课程/班级的课程库。
 */
@Mapper
public interface KnowledgeBaseMapper {

    String COLUMNS = "id, kb_name, description, owner_id, visibility, course_id, doc_count, status, " +
            "create_time, update_time, is_deleted";

    /** 可访问条件片段（#{admin} 为 1 表示教务/管理员） */
    String ACCESS_CONDITION = """
            ( #{admin} = 1
              or kb.owner_id = #{userId}
              or kb.visibility = 2
              or (kb.visibility = 3 and exists (
                    select 1 from course c
                    left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
                    left join class_member cm on cm.class_id = c.class_id and cm.user_id = #{userId}
                        and cm.member_type = 1 and cm.is_deleted = 0
                    where c.id = kb.course_id and c.is_deleted = 0
                      and (c.teacher_id = #{userId} or ci.owner_teacher_id = #{userId} or cm.id is not null)
              ))
            )
            """;

    @Insert("insert into knowledge_base (kb_name, description, owner_id, visibility, course_id, doc_count, status) " +
            "values (#{kbName}, #{description}, #{ownerId}, #{visibility}, #{courseId}, #{docCount}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(KnowledgeBase kb);

    @Select("select " + COLUMNS + " from knowledge_base where id = #{id} and is_deleted = 0")
    KnowledgeBase findById(@Param("id") Long id);

    @Select("<script>" +
            "select " + COLUMNS + " from knowledge_base kb " +
            "where kb.is_deleted = 0 and " + ACCESS_CONDITION +
            "<if test='visibility != null'> and kb.visibility = #{visibility} </if>" +
            "<if test='keyword != null and keyword != \"\"'>" +
            " and kb.kb_name like concat('%', #{keyword}, '%') </if>" +
            " order by kb.create_time desc, kb.id desc limit #{offset}, #{size}" +
            "</script>")
    List<KnowledgeBase> selectAccessible(@Param("userId") Long userId,
                                         @Param("admin") int admin,
                                         @Param("visibility") Integer visibility,
                                         @Param("keyword") String keyword,
                                         @Param("offset") int offset,
                                         @Param("size") int size);

    @Select("<script>" +
            "select count(*) from knowledge_base kb " +
            "where kb.is_deleted = 0 and " + ACCESS_CONDITION +
            "<if test='visibility != null'> and kb.visibility = #{visibility} </if>" +
            "<if test='keyword != null and keyword != \"\"'>" +
            " and kb.kb_name like concat('%', #{keyword}, '%') </if>" +
            "</script>")
    long countAccessible(@Param("userId") Long userId,
                         @Param("admin") int admin,
                         @Param("visibility") Integer visibility,
                         @Param("keyword") String keyword);

    /** 更新名称/描述/状态（为 null 的字段保持不变） */
    @Update("<script>" +
            "update knowledge_base set update_time = now()" +
            "<if test='kbName != null'>, kb_name = #{kbName} </if>" +
            "<if test='description != null'>, description = #{description} </if>" +
            "<if test='status != null'>, status = #{status} </if>" +
            " where id = #{id} and is_deleted = 0" +
            "</script>")
    int update(KnowledgeBase kb);

    @Update("update knowledge_base set is_deleted = 1, update_time = now() where id = #{id} and is_deleted = 0")
    int logicalDelete(@Param("id") Long id);

    /** 按 knowledge_document 实际未删除文档数刷新冗余计数，保证 docCount 与文档状态一致 */
    @Update("update knowledge_base kb set doc_count = (" +
            "select count(*) from knowledge_document d where d.kb_id = kb.id and d.is_deleted = 0" +
            ") where kb.id = #{kbId} and kb.is_deleted = 0")
    int refreshDocCount(@Param("kbId") Long kbId);
}
