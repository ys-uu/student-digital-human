package com.edu.aitutor.module.studystat.mapper;

import com.edu.aitutor.module.studystat.mapper.model.ClassRow;
import com.edu.aitutor.module.studystat.mapper.model.RosterRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentClassRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentCourseRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 教师端学情的关系只读查询：教师-班级归属、班级花名册、学生信息。
 * 教师可见范围（《学情统计口径基线(成员D)》第 3 节第 15 条）：
 * 任课教师（course.teacher_id = 我）∪ 班主任（class_info.owner_teacher_id = 我）。
 */
@Mapper
public interface TeacherRelationMapper {

    /** 教师任课的班级（课程维度，一门课挂一个班，按班去重） */
    @Select("""
            select ci.id as class_id, ci.class_name, ci.class_code, ci.college, ci.grade,
                   count(distinct c.id) as course_count
            from course c
            join class_info ci on ci.id = c.class_id and ci.is_deleted = 0 and ci.status = 1
            where c.is_deleted = 0 and c.status = 1 and c.teacher_id = #{teacherId} and c.class_id is not null
            group by ci.id, ci.class_name, ci.class_code, ci.college, ci.grade
            """)
    List<ClassRow> selectTeachingClasses(@Param("teacherId") Long teacherId);

    /** 教师担任班主任的班级 */
    @Select("""
            select id as class_id, class_name, class_code, college, grade, 0 as course_count
            from class_info
            where owner_teacher_id = #{teacherId} and is_deleted = 0 and status = 1
            """)
    List<ClassRow> selectOwnedClasses(@Param("teacherId") Long teacherId);

    /** 班级花名册（学生，member_type=1） */
    @Select("""
            select u.id as user_id, u.user_no, u.real_name, sp.student_no, sp.major
            from class_member cm
            join sys_user u on u.id = cm.user_id and u.is_deleted = 0 and u.role = 1
            left join student_profile sp on sp.user_id = cm.user_id and sp.is_deleted = 0
            where cm.class_id = #{classId} and cm.member_type = 1 and cm.is_deleted = 0
            order by u.user_no
            """)
    List<RosterRow> selectRoster(@Param("classId") Long classId);

    /** 教师是否任课该班级（course.teacher_id = 我 且 course.class_id = classId） */
    @Select("""
            select count(*) > 0
            from course
            where class_id = #{classId} and teacher_id = #{teacherId} and is_deleted = 0
            """)
    boolean teachesClass(@Param("teacherId") Long teacherId, @Param("classId") Long classId);

    /** 教师是否该班班主任 */
    @Select("""
            select count(*) > 0
            from class_info
            where id = #{classId} and owner_teacher_id = #{teacherId} and is_deleted = 0
            """)
    boolean ownsClass(@Param("teacherId") Long teacherId, @Param("classId") Long classId);

    /** 学生所在班级（学生画像与跨班归属展示） */
    @Select("""
            select ci.id as class_id, ci.class_name
            from class_member cm
            join class_info ci on ci.id = cm.class_id and ci.is_deleted = 0
            where cm.user_id = #{userId} and cm.member_type = 1 and cm.is_deleted = 0
            order by ci.class_name
            """)
    List<StudentClassRow> selectStudentClasses(@Param("userId") Long userId);

    /** 学生所属课程（开课记录维度），学情页「按课程切换」下拉数据源，只读 */
    @Select("""
            select c.id as course_id, cc.course_name, ci.class_name, c.academic_term
            from class_member cm
            join course c on c.class_id = cm.class_id and c.is_deleted = 0 and c.status = 1
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            where cm.user_id = #{userId} and cm.member_type = 1 and cm.is_deleted = 0
            order by cc.course_name, ci.class_name, c.academic_term
            """)
    List<StudentCourseRow> selectStudentCourses(@Param("userId") Long userId);

    /** 学生个人基本信息（教师端学生画像头部） */
    @Select("""
            select u.id as user_id, u.user_no, u.real_name, sp.student_no, sp.major
            from sys_user u
            left join student_profile sp on sp.user_id = u.id and sp.is_deleted = 0
            where u.id = #{userId} and u.is_deleted = 0 and u.role = 1
            """)
    RosterRow selectStudentInfo(@Param("userId") Long userId);

    /** 学生是否在该班级（教师可见性校验：教师与学生有共同班级） */
    @Select("""
            select count(*) > 0
            from class_member cm
            where cm.user_id = #{userId} and cm.member_type = 1 and cm.is_deleted = 0
              and cm.class_id = #{classId}
            """)
    boolean studentInClass(@Param("userId") Long userId, @Param("classId") Long classId);

    /** 班级基本信息（班级学情头部展示） */
    @Select("""
            select id as class_id, class_name, class_code, college, grade, 0 as course_count
            from class_info
            where id = #{classId} and is_deleted = 0
            """)
    ClassRow selectClassInfo(@Param("classId") Long classId);
}
