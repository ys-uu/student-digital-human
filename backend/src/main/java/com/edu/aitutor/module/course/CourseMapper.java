package com.edu.aitutor.module.course;

import com.edu.aitutor.module.course.CourseData.CustomCourse;
import com.edu.aitutor.module.course.CourseData.CourseIndexDocument;
import com.edu.aitutor.module.course.CourseData.NewCourse;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import com.edu.aitutor.module.course.CourseData.ReactionType;
import com.edu.aitutor.module.course.CourseData.UpdateCourse;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface CourseMapper {
    String CUSTOM_COLUMNS = "id, course_code, course_name, subject_type, college, credit, intro, source_catalog_id, create_time, published_at";
    String PUBLIC_COLUMNS = "c.id, c.course_code, c.course_name, c.subject_type, c.college, c.credit, c.intro, teacher.real_name as teacher_name";
    String PUBLIC_FROM = """
            from teacher_custom_course c
            join sys_user teacher on teacher.id = c.teacher_id and teacher.status = 1 and teacher.is_deleted = 0
            """;
    String STUDENT_STATES = """
            , exists (select 1 from student_custom_course_action r
                where r.student_id = #{studentId} and r.course_id = c.id and r.reaction_type = 'LIKE' and r.active = 1) as liked
            , exists (select 1 from student_custom_course_action r
                where r.student_id = #{studentId} and r.course_id = c.id and r.reaction_type = 'FAVORITE' and r.active = 1) as favorite
            , exists (select 1 from student_custom_course_action r
                where r.student_id = #{studentId} and r.course_id = c.id and r.reaction_type = 'SELECT' and r.active = 1) as selected
            """;
    String SELECTED_COUNT = """
            (select count(*) from student_custom_course_action r
             join sys_user u on u.id = r.student_id and u.status = 1 and u.is_deleted = 0 and u.role = 1
             where r.course_id = c.id and r.reaction_type = 'SELECT' and r.active = 1) as selected_count
            """;

    @Select("""
            <script>
            select
            """ + PUBLIC_COLUMNS + ", 0 as heat, " + SELECTED_COUNT + STUDENT_STATES + PUBLIC_FROM + """
            where c.published_at is not null
              and (#{subjectType} is null or c.subject_type = #{subjectType})
            <if test="courseIds != null">
                and c.id in
                <foreach collection="courseIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </if>
            <if test="preferredSubjects != null">
                and c.subject_type in
                <foreach collection="preferredSubjects" item="subject" open="(" separator="," close=")">#{subject}</foreach>
            </if>
            order by
            <if test="popularFirst">selected_count desc,</if>
            c.published_at desc, c.id desc
            limit #{limit}
            </script>
            """)
    List<PublishedCourse> recall(@Param("studentId") long studentId, @Param("subjectType") Integer subjectType,
                                 @Param("courseIds") List<String> courseIds, @Param("preferredSubjects") List<Integer> preferredSubjects,
                                 @Param("popularFirst") boolean popularFirst, @Param("limit") int limit);

    @Select("""
            select c.id, c.course_name, c.subject_type, c.college, c.intro, teacher.real_name as teacher_name
            from teacher_custom_course c
            join sys_user teacher on teacher.id = c.teacher_id and teacher.status = 1 and teacher.is_deleted = 0
            where c.published_at is not null
            order by c.id
            """)
    List<CourseIndexDocument> publishedCoursesForIndex();

    @Select("""
            select c.id, c.course_name, c.subject_type, c.college, c.intro, teacher.real_name as teacher_name
            from teacher_custom_course c
            join sys_user teacher on teacher.id = c.teacher_id and teacher.status = 1 and teacher.is_deleted = 0
            where c.id = #{courseId} and c.published_at is not null
            """)
    CourseIndexDocument publishedCourseForIndex(@Param("courseId") long courseId);

    @Select("select id from teacher_custom_course where teacher_id = #{teacherId} order by id")
    List<Long> courseIdsForTeacher(@Param("teacherId") long teacherId);

    @Select("""
            <script>
            select
            """ + PUBLIC_COLUMNS + ", 0 as heat, " + SELECTED_COUNT + STUDENT_STATES + PUBLIC_FROM + """
            where c.published_at is not null and c.id in
            <foreach collection="courseIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<PublishedCourse> searchResults(@Param("studentId") long studentId, @Param("courseIds") List<String> courseIds);

    @Select("select " + PUBLIC_COLUMNS + ", 0 as heat, " + SELECTED_COUNT + STUDENT_STATES + PUBLIC_FROM
            + "where c.id = #{courseId} and c.published_at is not null")
    PublishedCourse publishedCourse(@Param("studentId") long studentId, @Param("courseId") long courseId);

    @Select("select " + PUBLIC_COLUMNS + ", 0 as heat, " + SELECTED_COUNT + STUDENT_STATES + PUBLIC_FROM + """
            join student_custom_course_action selection on selection.course_id = c.id
              and selection.student_id = #{studentId} and selection.reaction_type = 'SELECT' and selection.active = 1
            where c.published_at is not null
            order by selection.update_time desc, c.id desc
            """)
    List<PublishedCourse> selectedCourses(long studentId);

    @Select("select " + PUBLIC_COLUMNS + ", 0 as heat, " + SELECTED_COUNT + STUDENT_STATES + PUBLIC_FROM
            + "where c.course_code = #{code} and c.published_at is not null")
    PublishedCourse publishedByCode(@Param("studentId") long studentId, @Param("code") String code);

    @Select("select c.id " + PUBLIC_FROM + "where c.id = #{courseId} and c.published_at is not null for share")
    Long lockPublishedCourse(@Param("courseId") long courseId);

    @Insert("""
            insert into student_custom_course_action (student_id, course_id, reaction_type)
            values (#{studentId}, #{courseId}, #{type}) on duplicate key update active = active
            """)
    void ensureReaction(@Param("studentId") long studentId, @Param("courseId") long courseId,
                        @Param("type") ReactionType type);

    @Update("""
            update student_custom_course_action set active = #{active}, update_time = current_timestamp
            where student_id = #{studentId} and course_id = #{courseId} and reaction_type = #{type}
              and active <> #{active}
            """)
    int setReaction(@Param("studentId") long studentId, @Param("courseId") long courseId,
                    @Param("type") ReactionType type, @Param("active") boolean active);

    @Insert("""
            insert into teacher_custom_course (teacher_id, course_code, request_id, source_catalog_id, course_name,
                subject_type, college, credit, intro)
            values (#{teacherId}, #{courseCode}, #{form.requestId}, #{form.sourceCatalogId}, trim(#{form.courseName}),
                #{form.subjectType}, nullif(trim(#{form.college}), ''), #{form.credit}, nullif(trim(#{form.intro}), ''))
            on duplicate key update id = id
            """)
    void insertCustomCourse(@Param("teacherId") long teacherId, @Param("courseCode") String courseCode,
                            @Param("form") NewCourse form);

    @Select("select exists(select 1 from teacher_custom_course where course_code = #{courseCode})")
    boolean customCourseCodeExists(@Param("courseCode") String courseCode);

    @Select("select " + CUSTOM_COLUMNS + " from teacher_custom_course where teacher_id = #{teacherId} and request_id = #{requestId}")
    CustomCourse customCourse(@Param("teacherId") long teacherId, @Param("requestId") String requestId);

    @Select("select " + CUSTOM_COLUMNS + " from teacher_custom_course where teacher_id = #{teacherId} and request_id = #{requestId} for update")
    CustomCourse lockCustomCourse(@Param("teacherId") long teacherId, @Param("requestId") String requestId);

    @Select("""
            <script>
            select c.id, c.course_code, c.course_name, c.subject_type, c.college, c.credit, c.intro, c.source_catalog_id,
                   c.create_time, c.published_at,
                   (select count(*) from chapter ch where ch.custom_course_id = c.id and ch.is_deleted = 0) as chapter_count,
                   (select count(*) from knowledge_point kp where kp.custom_course_id = c.id and kp.is_deleted = 0) as knowledge_point_count,
                   (select count(*) from class_info ci where ci.custom_course_id = c.id and ci.is_deleted = 0) as class_count,
                   (select count(distinct cm.user_id) from class_info ci
                      join class_member cm on cm.class_id = ci.id and cm.member_type = 1 and cm.is_deleted = 0
                      join sys_user u on u.id = cm.user_id and u.role = 1 and u.is_deleted = 0
                    where ci.custom_course_id = c.id and ci.is_deleted = 0) as student_count
            from teacher_custom_course c
            where c.teacher_id = #{teacherId}
            order by c.id desc
            <if test="!all">limit 20</if>
            </script>
            """)
    List<CourseData.CustomCourseOverview> customCourseOverviews(@Param("teacherId") long teacherId, @Param("all") boolean all);

    @Select("select " + CUSTOM_COLUMNS + " from teacher_custom_course where id = #{courseId} and teacher_id = #{teacherId}")
    CustomCourse findOwnedCourse(@Param("teacherId") long teacherId, @Param("courseId") long courseId);

    @Select("select exists(select 1 from teacher_custom_course where id = #{courseId} and teacher_id = #{teacherId})")
    boolean ownsCustomCourse(@Param("teacherId") long teacherId, @Param("courseId") long courseId);

    @Update("""
            update teacher_custom_course
            set published_at = case when #{published} then coalesce(published_at, current_timestamp) else null end
            where id = #{courseId} and teacher_id = #{teacherId}
            """)
    void setPublication(@Param("teacherId") long teacherId, @Param("courseId") long courseId,
                        @Param("published") boolean published);

    @Select("select " + CUSTOM_COLUMNS + " from teacher_custom_course where id = #{courseId} and teacher_id = #{teacherId} for update")
    CustomCourse ownedCourse(@Param("teacherId") long teacherId, @Param("courseId") long courseId);

    @Update("""
            update teacher_custom_course
            set course_name = trim(#{form.courseName}),
                subject_type = #{form.subjectType},
                college = nullif(trim(#{form.college}), ''),
                credit = #{form.credit},
                intro = nullif(trim(#{form.intro}), '')
            where id = #{courseId} and teacher_id = #{teacherId}
            """)
    int updateCustomCourse(@Param("teacherId") long teacherId, @Param("courseId") long courseId,
                           @Param("form") UpdateCourse form);

    /** 学生查找教师自建课程：支持课程号精确匹配或课程名称模糊匹配 */
    @Select("""
            select c.id as courseId, c.course_code as courseCode, c.course_name as courseName,
                   u.real_name as teacherName, c.college, c.credit, c.intro
            from teacher_custom_course c
            join sys_user u on u.id = c.teacher_id and u.role = 2 and u.status = 1 and u.is_deleted = 0
            where c.published_at is not null
              and (c.course_code = #{keyword} or c.course_name like concat('%', #{keyword}, '%'))
            order by (c.course_code = #{keyword}) desc, c.id desc
            limit #{limit}
            """)
    List<CourseData.StudentCustomCourseRow> discoverCustomCourses(@Param("keyword") String keyword,
                                                                  @Param("limit") int limit);

    /** 学生查找课程时，批量查询这些自建课下的班级及其本人的加入/申请状态 */
    @Select("""
            <script>
            select ci.custom_course_id as courseId, ci.id as id, ci.class_code as classCode, ci.class_name as className,
                   ci.college,
                   (cm.id is not null) as joined,
                   r.status as requestStatus,
                   exists(select 1 from teacher_custom_course tcc
                          join sys_user tu on tu.id = tcc.teacher_id and tu.role = 2 and tu.status = 1 and tu.is_deleted = 0
                          where tcc.id = ci.custom_course_id and tcc.published_at is not null) as openForApplications
            from class_info ci
            left join class_member cm on cm.class_id = ci.id and cm.user_id = #{studentId}
                and cm.member_type = 1 and cm.is_deleted = 0
            left join class_join_request r on r.id = (
                select latest.id from class_join_request latest
                where latest.class_id = ci.id and latest.student_id = #{studentId}
                order by latest.id desc limit 1
            )
            where ci.status = 1 and ci.is_deleted = 0 and ci.custom_course_id in
            <foreach collection="courseIds" item="cid" open="(" separator="," close=")">#{cid}</foreach>
            order by ci.class_name, ci.id
            </script>
            """)
    List<CourseData.StudentCustomClassRow> customCourseClassesForStudent(@Param("courseIds") List<Long> courseIds,
                                                                        @Param("studentId") long studentId);
}
