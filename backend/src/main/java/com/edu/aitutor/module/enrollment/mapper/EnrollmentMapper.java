package com.edu.aitutor.module.enrollment.mapper;

import com.edu.aitutor.module.enrollment.model.EnrollmentData.*;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface EnrollmentMapper {
    @Select("""
            select ci.id, ci.class_code, ci.class_name, ci.status, u.real_name as owner_teacher_name, ci.college
            from class_info ci left join sys_user u on u.id = ci.owner_teacher_id and u.is_deleted = 0
            where ci.is_deleted = 0 order by ci.class_name, ci.id
            """)
    List<ClassInfo> classes();

    @Select("""
            select c.id, c.catalog_id, cc.course_code, cc.course_name, c.academic_term, c.class_id, ci.class_name,
                   c.teacher_id, u.real_name as teacher_name, c.status, cc.college
            from course c
            join course_catalog cc on cc.id = c.catalog_id
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            left join sys_user u on u.id = c.teacher_id and u.is_deleted = 0
            where c.is_deleted = 0 order by cc.course_name, c.id
            """)
    List<CourseView> courses();

    @Select("""
            select id, course_code, course_name, college, credit, course_category, subject_type, cover_url, intro, status
            from course_catalog where is_deleted = 0 order by course_name, id
            """)
    List<CourseCatalogView> courseCatalog();

    @Select("""
            select id, user_no, real_name from sys_user
            where role = #{role} and status = 1 and is_deleted = 0
              and (locate(#{keyword}, user_no) > 0 or locate(#{keyword}, real_name) > 0 or #{keyword} = '')
            order by user_no limit 30
            """)
    List<Account> accounts(@Param("role") int role, @Param("keyword") String keyword);

    @Select("""
            select u.id, u.user_no, u.real_name from class_member cm
            join class_info ci on ci.id = cm.class_id and ci.is_deleted = 0
            join sys_user u on u.id = cm.user_id and u.role = 1 and u.is_deleted = 0
            where cm.class_id = #{classId} and cm.member_type = 1 and cm.is_deleted = 0
            order by u.user_no
            """)
    List<Account> students(long classId);

    @Select("""
            select ci.id, ci.class_code, ci.class_name,
                   (select count(*) from class_member cm
                     where cm.class_id = ci.id and cm.member_type = 1 and cm.is_deleted = 0) as student_count
            from class_info ci
            where ci.is_deleted = 0
              and (ci.owner_teacher_id = #{teacherId}
                   or exists (select 1 from course c
                              where c.class_id = ci.id and c.teacher_id = #{teacherId} and c.is_deleted = 0))
            order by ci.class_name, ci.id
            """)
    List<TeacherClassView> teacherClasses(long teacherId);

    @Select("""
            select exists(
              select 1 from class_info ci
              where ci.id = #{classId} and ci.is_deleted = 0
                and (ci.owner_teacher_id = #{teacherId}
                     or exists (select 1 from course c
                                where c.class_id = ci.id and c.teacher_id = #{teacherId} and c.is_deleted = 0))
            )
            """)
    boolean teacherHasClass(@Param("teacherId") long teacherId, @Param("classId") long classId);

    /** 教师负责班级（班主任或任课）内的在籍学生，去重，供发布学习任务下拉使用 */
    @Select("""
            select distinct u.id, u.user_no, u.real_name from class_member cm
            join class_info ci on ci.id = cm.class_id and ci.is_deleted = 0
            join sys_user u on u.id = cm.user_id and u.role = 1 and u.status = 1 and u.is_deleted = 0
            where cm.member_type = 1 and cm.is_deleted = 0
              and (ci.owner_teacher_id = #{teacherId}
                   or exists (select 1 from course c
                              where c.class_id = ci.id and c.teacher_id = #{teacherId} and c.is_deleted = 0))
            order by u.user_no, u.id
            """)
    List<Account> teacherStudents(@Param("teacherId") long teacherId);

    /** 学生是否在教师负责的任一班级中 */
    @Select("""
            select exists(
              select 1 from class_member cm
              join class_info ci on ci.id = cm.class_id and ci.is_deleted = 0
              where cm.user_id = #{studentId} and cm.member_type = 1 and cm.is_deleted = 0
                and (ci.owner_teacher_id = #{teacherId}
                     or exists (select 1 from course c
                                where c.class_id = ci.id and c.teacher_id = #{teacherId} and c.is_deleted = 0))
            )
            """)
    boolean teacherCoversStudent(@Param("teacherId") long teacherId, @Param("studentId") long studentId);

    @Select("select exists(select 1 from sys_user where id = #{id} and role = #{role} and status = 1 and is_deleted = 0)")
    boolean activeAccount(@Param("id") long id, @Param("role") int role);

    @Insert("""
            insert into class_info (class_code, class_name, owner_teacher_id, college)
            values (#{code}, #{name}, #{ownerId}, #{college})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insertClass(@Param("key") GeneratedId key, @Param("code") String code,
                    @Param("name") String name, @Param("ownerId") Long ownerId, @Param("college") String college);

    @Insert("""
            insert into course_catalog (course_code, course_name, college, credit, course_category, subject_type, cover_url, intro)
            values (#{code}, #{name}, #{form.college}, #{form.credit}, coalesce(#{form.courseCategory}, 1),
                    coalesce(#{form.subjectType}, 6), #{form.coverUrl}, #{form.intro})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insertCourseCatalog(@Param("key") GeneratedId key, @Param("code") String code, @Param("name") String name,
                            @Param("form") NewCourseCatalog form);

    @Select("select id from course_catalog where id = #{id} and status = 1 and is_deleted = 0 for share")
    Long lockActiveCatalog(long id);

    @Insert("""
            insert into course (catalog_id, academic_term, class_id, teacher_id)
            values (#{form.catalogId}, #{term}, #{form.classId}, #{form.teacherId})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insertCourseOffering(@Param("key") GeneratedId key, @Param("form") NewCourseOffering form,
                             @Param("term") String term);

    @Select("select catalog_id, class_id, teacher_id, status from course where id = #{id} and is_deleted = 0 for update")
    Course lockCourse(long id);

    @Select("""
            select distinct trim(college) as name from (
                select college from student_profile where is_deleted = 0
                union all select college from teacher_profile where is_deleted = 0
                union all select college from course_catalog where is_deleted = 0
                union all select college from class_info where is_deleted = 0
                union all select college from teacher_custom_course
            ) colleges where trim(college) <> '' order by name
            """)
    List<String> colleges();

    @Select("""
            select ct.catalog_id, u.id, u.user_no, u.real_name from course_catalog_teacher ct
            join sys_user u on ct.teacher_id = u.id and u.role = 2 and u.status = 1 and u.is_deleted = 0
            order by u.user_no
            """)
    List<CatalogTeacher> catalogTeachers();

    @Select("select id from course_catalog where id = #{id} and is_deleted = 0 for update")
    Long lockCatalog(long id);

    @Select("select distinct teacher_id from course where catalog_id = #{id} and is_deleted = 0 and teacher_id is not null")
    List<Long> assignedTeachers(long id);

    @Delete("delete from course_catalog_teacher where catalog_id = #{id}")
    void clearTeachers(long id);

    @Insert("insert into course_catalog_teacher (catalog_id, teacher_id) values (#{catalogId}, #{teacherId})")
    void addTeacher(@Param("catalogId") long catalogId, @Param("teacherId") long teacherId);

    @Select("select teacher_id from course_catalog_teacher where catalog_id = #{catalogId} and teacher_id = #{teacherId} for share")
    Long lockTeacherBinding(@Param("catalogId") long catalogId, @Param("teacherId") long teacherId);

    @Select("""
            select cc.id, cc.course_code, cc.course_name, cc.college, cc.credit, cc.course_category,
                   cc.subject_type, cc.cover_url, cc.intro, cc.status
            from course_catalog cc join course_catalog_teacher ct on ct.catalog_id = cc.id
            where ct.teacher_id = #{teacherId} and cc.status = 1 and cc.is_deleted = 0 order by cc.course_name
            """)
    List<CourseCatalogView> templates(long teacherId);

    @Select("""
            select c.id, cc.course_code, cc.course_name, cc.college, cc.credit, c.academic_term, ci.class_name,
                   (select count(*) from class_member cm join sys_user u on u.id = cm.user_id
                    where cm.class_id = ci.id and cm.member_type = 1 and cm.is_deleted = 0
                      and u.role = 1 and u.is_deleted = 0) as student_count
            from course c join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            join class_info ci on ci.id = c.class_id and ci.is_deleted = 0 and ci.status = 1
            where c.teacher_id = #{teacherId} and c.status = 1 and c.is_deleted = 0
            order by cc.college, cc.course_name, c.id desc
            """)
    List<TeachingCourse> teachingCourses(long teacherId);

    @Select("""
            select exists(select 1 from course
                          where id = #{courseId} and teacher_id = #{teacherId} and status = 1 and is_deleted = 0)
            """)
    boolean teacherHasOfficialCourse(@Param("teacherId") long teacherId, @Param("courseId") long courseId);

    @Select("select exists(select 1 from homework where course_id = #{id})")
    boolean hasHomework(long id);

    @Update("update course set class_id = #{classId}, teacher_id = #{teacherId} where id = #{id}")
    int updateCourseAssignment(@Param("id") long id, @Param("classId") long classId, @Param("teacherId") long teacherId);

    @Select("select id from class_info where id = #{classId} and status = 1 and is_deleted = 0 for update")
    Long lockClass(long classId);

    /** 学生凭班级号入班：按班级编码定位启用中的班级 */
    @Select("select id from class_info where class_code = #{classCode} and status = 1 and is_deleted = 0")
    Long classIdByCode(@Param("classCode") String classCode);

    @Select("select exists(select 1 from class_info where class_code = #{classCode})")
    boolean classCodeExists(@Param("classCode") String classCode);

    /**
     * 教师为自建课创建教学班：归属教师为班主任，custom_course_id 指向 teacher_custom_course.id。
     * 班级号 class_code 全局唯一，由业务层生成后传入。
     */
    @Insert("""
            insert into class_info (class_code, class_name, owner_teacher_id, college, custom_course_id)
            values (#{classCode}, #{className}, #{ownerTeacherId}, #{college}, #{customCourseId})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insertCustomClass(@Param("key") GeneratedId key,
                          @Param("customCourseId") long customCourseId,
                          @Param("classCode") String classCode,
                          @Param("className") String className,
                          @Param("ownerTeacherId") long ownerTeacherId,
                          @Param("college") String college);

    /** 自建课下的教学班列表：带学生数与待审批入班申请数 */
    @Select("""
            select ci.id, ci.class_code, ci.class_name,
                   (select count(*) from class_member cm join sys_user u on u.id = cm.user_id
                    where cm.class_id = ci.id and cm.member_type = 1 and cm.is_deleted = 0
                      and u.role = 1 and u.is_deleted = 0) as student_count,
                   (select count(*) from class_join_request r
                    where r.class_id = ci.id and r.status = 'PENDING') as pending_count
            from class_info ci
            where ci.custom_course_id = #{courseId} and ci.is_deleted = 0
            order by ci.id desc
            """)
    List<CustomClassView> customCourseClasses(@Param("courseId") long courseId);

    @Select("""
            select exists(select 1 from class_member where class_id = #{classId} and user_id = #{studentId}
                          and member_type = 1 and is_deleted = 0)
            """)
    boolean joined(@Param("classId") long classId, @Param("studentId") long studentId);

    @Insert("""
            insert into class_member (class_id, user_id, member_type) values (#{classId}, #{studentId}, 1)
            on duplicate key update joined_at = if(is_deleted = 1, current_timestamp, joined_at), is_deleted = 0
            """)
    int addStudent(@Param("classId") long classId, @Param("studentId") long studentId);

    @Select("select id from class_info where id = #{classId} and is_deleted = 0 for update")
    Long lockExistingClass(long classId);

    @Select("select exists(select 1 from course where class_id = #{classId} and is_deleted = 0)")
    boolean hasCourses(long classId);

    @Select("select exists(select 1 from homework where class_id = #{classId} and is_deleted = 0)")
    boolean hasClassHomework(long classId);

    @Update("update class_info set is_deleted = 1 where id = #{classId} and is_deleted = 0")
    int deleteClass(long classId);

    @Update("update course set is_deleted = 1 where id = #{courseId} and is_deleted = 0")
    int deleteCourse(long courseId);
}
