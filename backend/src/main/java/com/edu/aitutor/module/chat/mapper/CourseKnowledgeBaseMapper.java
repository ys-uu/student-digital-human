package com.edu.aitutor.module.chat.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 课程知识库映射（只读）。
 *
 * <p>一期约定：每个课程对应一个 visibility=3 的课程知识库。
 * B 组只读取，不做增删改——知识库的维护属于组员 E 的职责范围。</p>
 */
@Mapper
public interface CourseKnowledgeBaseMapper {

    /**
     * 按课程查课程知识库 ID。
     *
     * @return 知识库 ID；该课程尚未建库时返回 null
     */
    @Select("""
            select id from knowledge_base
            where course_id = #{courseId}
              and visibility = 3
              and status = 1
              and is_deleted = 0
            order by id asc
            limit 1
            """)
    Long findKbIdByCourse(@Param("courseId") long courseId);
}