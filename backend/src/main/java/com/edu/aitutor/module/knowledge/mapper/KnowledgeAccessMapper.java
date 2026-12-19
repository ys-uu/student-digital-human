package com.edu.aitutor.module.knowledge.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 知识库访问判定所需的只读查询：用户角色、课程存在性与课程/班级归属。
 * 复用既有 course / class_info / class_member 表，不新增表、不修改他人代码。
 */
@Mapper
public interface KnowledgeAccessMapper {

    /** 用户角色：1 学生，2 教师，3 教务/管理员 */
    @Select("select role from sys_user where id = #{userId} and is_deleted = 0")
    Integer selectRole(@Param("userId") Long userId);

    @Select("select exists(select 1 from course where id = #{courseId} and is_deleted = 0)")
    boolean courseExists(@Param("courseId") Long courseId);

    /**
     * 课程库归属判定，与入班/开课口径一致：
     * 任课教师（course.teacher_id）或班主任（class_info.owner_teacher_id）或在籍学生（class_member.member_type=1）。
     */
    @Select("""
            select exists(
              select 1 from course c
              left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
              left join class_member cm on cm.class_id = c.class_id and cm.user_id = #{userId}
                  and cm.member_type = 1 and cm.is_deleted = 0
              where c.id = #{courseId} and c.is_deleted = 0
                and (c.teacher_id = #{userId} or ci.owner_teacher_id = #{userId} or cm.id is not null)
            )
            """)
    boolean isCourseMember(@Param("courseId") Long courseId, @Param("userId") Long userId);
}
