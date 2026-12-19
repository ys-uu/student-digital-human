package com.edu.aitutor.module.enrollment.mapper;

import com.edu.aitutor.module.enrollment.model.EnrollmentData.*;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ClassJoinMapper {
    String REVIEWER = """
            u.role = 2 and u.status = 1 and u.is_deleted = 0
            and (u.id = ci.owner_teacher_id or exists (
                select 1 from course c
                where c.class_id = ci.id and c.teacher_id = u.id and c.status = 1 and c.is_deleted = 0
            ))
            """;

    /** 开放申请的班级：存在启用中的开课记录，或班级归属教师的自建课 */
    String OPEN_CLASS = """
            ((exists (select 1 from course c where c.class_id = ci.id and c.status = 1 and c.is_deleted = 0)
              or exists (select 1 from teacher_custom_course tcc
                         join sys_user tu on tu.id = tcc.teacher_id and tu.role = 2 and tu.status = 1 and tu.is_deleted = 0
                         where tcc.id = ci.custom_course_id and tcc.published_at is not null))
             and exists (select 1 from sys_user u where
            """ + REVIEWER + "))";

    String STUDENT_CLASSES = """
            from class_info ci
            left join class_member cm on cm.class_id = ci.id and cm.user_id = #{studentId}
                and cm.member_type = 1 and cm.is_deleted = 0
            left join class_join_request r on r.id = (
                select latest.id from class_join_request latest
                where latest.class_id = ci.id and latest.student_id = #{studentId}
                order by latest.id desc limit 1
            )
            where ci.status = 1 and ci.is_deleted = 0
              and (cm.id is not null or r.id is not null or
            """ + OPEN_CLASS + """
              )
              and (#{college} = '' or trim(ci.college) = #{college}
                or exists (select 1 from course c join course_catalog cc on cc.id = c.catalog_id
                    where c.class_id = ci.id and c.status = 1 and c.is_deleted = 0 and trim(cc.college) = #{college})
                or exists (select 1 from teacher_custom_course tcc
                    where tcc.id = ci.custom_course_id and trim(tcc.college) = #{college}))
              and (#{scope} = 'ALL' or (#{scope} = 'JOINED' and cm.id is not null)
                or (#{scope} = 'PENDING' and cm.id is null and r.status = 'PENDING')
                or (#{scope} = 'AVAILABLE' and cm.id is null and coalesce(r.status, '') <> 'PENDING' and
            """ + OPEN_CLASS + """
              ))
              and (#{keyword} = '' or locate(#{keyword}, ci.class_code) > 0 or locate(#{keyword}, ci.class_name) > 0
                or exists (select 1 from course c join course_catalog cc on cc.id = c.catalog_id
                    where c.class_id = ci.id and c.status = 1 and c.is_deleted = 0
                      and locate(#{keyword}, cc.course_name) > 0)
                or exists (select 1 from teacher_custom_course tcc
                    where tcc.id = ci.custom_course_id and locate(#{keyword}, tcc.course_name) > 0))
            """;

    String TEACHER_PENDING = """
            from class_join_request r
            join class_info ci on ci.id = r.class_id and ci.status = 1 and ci.is_deleted = 0
            join sys_user s on s.id = r.student_id and s.role = 1 and s.status = 1 and s.is_deleted = 0
            join sys_user u on u.id = #{teacherId}
            where r.status = 'PENDING' and
            """ + REVIEWER;

    @Select("select ci.id, ci.class_code, ci.class_name, cm.id is not null as joined, r.status as request_status, "
            + OPEN_CLASS + " as open_for_applications, ci.college "
            + STUDENT_CLASSES + " order by ci.class_name, ci.id limit #{size} offset #{offset}")
    List<ClassState> studentClasses(@Param("studentId") long studentId, @Param("keyword") String keyword,
                                    @Param("college") String college, @Param("scope") String scope,
                                    @Param("offset") long offset, @Param("size") int size);

    @Select("select count(*) " + STUDENT_CLASSES)
    long countStudentClasses(@Param("studentId") long studentId, @Param("keyword") String keyword,
                                    @Param("college") String college, @Param("scope") String scope);

    @Select("""
            <script>
            select c.class_id, c.id as course_id, cc.course_name, u.real_name as teacher_name, cc.college, cc.credit, c.academic_term
            from course c join course_catalog cc on cc.id = c.catalog_id
            left join sys_user u on u.id = c.teacher_id and u.role = 2 and u.status = 1 and u.is_deleted = 0
            where c.status = 1 and c.is_deleted = 0 and c.class_id in
            <foreach collection="classIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            union all
            select ci.id as class_id, null as course_id, tcc.course_name, tu.real_name as teacher_name,
                   tcc.college, tcc.credit, null as academic_term
            from class_info ci
            join teacher_custom_course tcc on tcc.id = ci.custom_course_id
            left join sys_user tu on tu.id = tcc.teacher_id and tu.role = 2 and tu.status = 1 and tu.is_deleted = 0
            where ci.status = 1 and ci.is_deleted = 0 and ci.id in
            <foreach collection="classIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            order by course_name, class_id
            </script>
            """)
    List<ClassCourse> classCourses(@Param("classIds") List<Long> classIds);

    /**
     * 班级是否可开放申请：存在启用中的开课记录，或归属教师的自建课（班级由教师创建并设置 owner_teacher_id）。
     */
    @Select("""
            select exists(select 1 from course where class_id = #{classId} and status = 1 and is_deleted = 0)
                or exists(select 1 from class_info ci
                          join teacher_custom_course tcc on tcc.id = ci.custom_course_id
                          join sys_user u on u.id = tcc.teacher_id and u.role = 2 and u.status = 1 and u.is_deleted = 0
                          where ci.id = #{classId} and ci.status = 1 and ci.is_deleted = 0
                            and tcc.published_at is not null)
            """)
    boolean hasActiveCourse(long classId);

    @Select("""
            select u.id from class_info ci join sys_user u on (
                u.id = ci.owner_teacher_id or u.id in (
                    select c.teacher_id from course c where c.class_id = ci.id and c.status = 1 and c.is_deleted = 0
                      and c.id != coalesce(#{excludedCourseId}, 0)
                )
            )
            where ci.id = #{classId} and u.role = 2 and u.status = 1 and u.is_deleted = 0
            """)
    List<Long> reviewers(@Param("classId") long classId, @Param("excludedCourseId") Long excludedCourseId);

    @Select("select exists(select 1 from class_join_request where class_id = #{classId} and status = 'PENDING')")
    boolean hasPending(long classId);

    @Select("""
            select id, class_id, student_id, status from class_join_request
            where class_id = #{classId} and student_id = #{studentId}
            order by id desc limit 1
            """)
    Application latest(@Param("classId") long classId, @Param("studentId") long studentId);

    @Select("select id, class_id, student_id, status from class_join_request where id = #{id}")
    Application application(long id);

    @Insert("insert into class_join_request (class_id, student_id) values (#{classId}, #{studentId})")
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insertApplication(@Param("key") GeneratedId key, @Param("classId") long classId, @Param("studentId") long studentId);

    @Update("""
            update class_join_request set status = #{status}, reviewer_id = #{reviewerId}, reviewed_at = current_timestamp
            where id = #{id} and status = 'PENDING'
            """)
    int review(@Param("id") long id, @Param("reviewerId") long reviewerId, @Param("status") RequestStatus status);

    @Update("""
            update class_join_request set status = 'REJECTED', reviewer_id = #{adminId}, reviewed_at = current_timestamp
            where class_id = #{classId} and status = 'PENDING'
            """)
    int closePendingForDeletedClass(@Param("classId") long classId, @Param("adminId") long adminId);

    @Select("select count(*) as count, max(r.id) as latest_id " + TEACHER_PENDING)
    PendingSummary pendingSummary(long teacherId);

    @Select("select r.id, ci.class_name, s.user_no as student_no, s.real_name as student_name, r.requested_at "
            + TEACHER_PENDING + " order by r.id desc limit #{size} offset #{offset}")
    List<PendingApplication> pending(@Param("teacherId") long teacherId, @Param("offset") long offset, @Param("size") int size);
}
