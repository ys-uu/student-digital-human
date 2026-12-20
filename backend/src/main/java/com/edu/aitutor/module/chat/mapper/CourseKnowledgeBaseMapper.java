package com.edu.aitutor.module.chat.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CourseKnowledgeBaseMapper {
    record CourseOption(String id, String courseName, String teacherName, String className,
                        String kbId, boolean hasChunks) {}

    // 只接受正式开课 ID。与 KnowledgeAccessMapper 一致，按任课教师、班主任或在籍学生授权。
    // 课程名取自 course_catalog（course 表只有 catalog_id，没有 course_name）；
    // 目录缺失（catalog_id 为空或目录已删）时兜底显示「未命名课程」，避免筛选列表出现空标题。
    String COURSES = """
            select cast(c.id as char) as id,
                   coalesce(cc.course_name, concat('未命名课程（', c.id, '）')) as courseName,
                   t.real_name as teacherName, ci.class_name as className, cast(k.id as char) as kbId,
                   exists(select 1 from knowledge_document d join knowledge_chunk ch on ch.document_id = d.id
                          where d.kb_id = k.id and d.is_deleted = 0 and d.ingest_status = 2
                            and ch.is_deleted = 0) as hasChunks
            from course c
            left join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join sys_user t on t.id = c.teacher_id and t.is_deleted = 0
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            left join knowledge_base k on k.id = (
                select min(b.id) from knowledge_base b where b.course_id = c.id
                and b.visibility = 3 and b.status = 1 and b.is_deleted = 0
            )
            where c.is_deleted = 0 and c.status = 1
              and (c.teacher_id = #{userId} or ci.owner_teacher_id = #{userId} or exists(
                  select 1 from class_member cm where cm.class_id = ci.id and cm.user_id = #{userId}
                  and cm.member_type = 1 and cm.is_deleted = 0))
            """;

    @Select(COURSES + " order by courseName, c.id")
    List<CourseOption> listAvailable(@Param("userId") long userId);

    @Select(COURSES + " and c.id = #{courseId}")
    CourseOption findAvailable(@Param("userId") long userId, @Param("courseId") long courseId);
}
