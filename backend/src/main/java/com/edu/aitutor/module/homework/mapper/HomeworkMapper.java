package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.dto.HomeworkForms.Choice;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Form;
import com.edu.aitutor.module.homework.model.HomeworkData.*;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface HomeworkMapper {
    String ASSIGNMENT_FIELDS = """
            select h.id, h.course_id, coalesce(h.class_id, c.class_id) as class_id, h.teacher_id,
                   cc.course_name, h.title, h.description, h.homework_type, h.publish_at, h.deadline,
                   h.estimated_minutes, h.allow_late, h.status
            from homework h join course c on c.id = h.course_id and c.is_deleted = 0
            join course_catalog cc on cc.id = c.catalog_id
            """;

    @Select("""
            select c.id, cc.course_name, c.class_id, ci.class_name
            from course c join course_catalog cc on cc.id = c.catalog_id
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0 and ci.status = 1
            where c.teacher_id = #{teacherId} and c.is_deleted = 0 and c.status = 1
            order by cc.course_name, c.id
            """)
    List<Course> courses(long teacherId);

    @Select("""
            select id from course
            where id = #{courseId} and teacher_id = #{teacher} and status = 1 and is_deleted = 0
            for update
            """)
    Long lockTeachingCourse(@Param("courseId") long courseId, @Param("teacher") long teacher);

    @Select("""
            select c.id, cc.course_name, c.class_id, ci.class_name
            from course c join course_catalog cc on cc.id = c.catalog_id
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0 and ci.status = 1
            where c.id = #{courseId} and c.teacher_id = #{teacher} and c.status = 1 and c.is_deleted = 0
            """)
    Course teachingCourse(@Param("courseId") long courseId, @Param("teacher") long teacher);

    @Select("""
            select id from homework where id = #{id} and is_deleted = 0 for update
            """)
    Long lockHomework(long id);

    @Select(ASSIGNMENT_FIELDS + " where h.id = #{id} and h.is_deleted = 0")
    Assignment assignment(long id);

    @Select("""
            select count(*) from class_member cm
            join class_info ci on ci.id = cm.class_id and ci.is_deleted = 0 and ci.status = 1
            where cm.class_id = #{classId} and cm.user_id = #{studentId}
              and cm.member_type = 1 and cm.is_deleted = 0
            """)
    int membership(@Param("classId") Long classId, @Param("studentId") long studentId);

    String TEACHER_FILTER = """
            from homework h join course c on c.id = h.course_id and c.is_deleted = 0
            join course_catalog cc on cc.id = c.catalog_id
            where h.teacher_id = #{teacherId} and h.is_deleted = 0 and h.status in (1, 2)
              and (#{courseId} is null or h.course_id = #{courseId})
              and (#{completed} is null or #{completed} = (
                  exists (select 1 from class_member cm where cm.class_id = coalesce(h.class_id, c.class_id)
                          and cm.member_type = 1 and cm.is_deleted = 0)
                  and not exists (
                      select 1 from class_member cm where cm.class_id = coalesce(h.class_id, c.class_id)
                        and cm.member_type = 1 and cm.is_deleted = 0
                        and not exists (select 1 from homework_submission s where s.homework_id = h.id
                            and s.user_id = cm.user_id and s.is_deleted = 0 and s.submit_status >= 2)
                  )
              ))
            """;

    @Select("""
            select h.id, h.course_id, cc.course_name, h.title, h.deadline, h.status, h.homework_type,
                   (select count(*) from homework_submission s where s.homework_id = h.id
                       and s.is_deleted = 0 and s.submit_status >= 2) as submission_count,
                   (select count(*) from homework_question hq join question q on q.id = hq.question_id and q.is_deleted = 0
                      where hq.homework_id = h.id and hq.is_deleted = 0) as question_count
            """ + TEACHER_FILTER + " order by h.publish_at desc, h.id desc limit #{limit} offset #{offset}")
    List<TeacherSummary> teacherList(@Param("teacherId") long teacherId, @Param("courseId") Long courseId,
                                     @Param("completed") Boolean completed, @Param("limit") int limit,
                                     @Param("offset") long offset);

    @Select("select count(*) " + TEACHER_FILTER)
    long teacherCount(@Param("teacherId") long teacherId, @Param("courseId") Long courseId,
                      @Param("completed") Boolean completed);

    @Insert("""
            insert into homework (course_id, class_id, teacher_id, title, description, homework_type,
                                  publish_at, deadline, estimated_minutes, allow_late, status)
            values (#{form.courseId}, #{classId}, #{teacher}, #{form.title}, #{form.description}, #{type},
                    #{now}, #{deadline}, #{form.estimatedMinutes}, #{form.allowLate}, 1)
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insert(@Param("key") GeneratedKey key, @Param("teacher") long teacher, @Param("classId") long classId,
               @Param("form") Form form, @Param("type") int type,
               @Param("now") LocalDateTime now, @Param("deadline") LocalDateTime deadline);

    @Update("""
            update homework set title = #{form.title}, description = #{form.description}, homework_type = #{type},
                    deadline = #{deadline}, estimated_minutes = #{form.estimatedMinutes},
                    allow_late = #{form.allowLate}, status = #{status}
            where id = #{id}
            """)
    int edit(@Param("id") long id, @Param("form") Form form, @Param("type") int type,
             @Param("deadline") LocalDateTime deadline, @Param("status") int status);

    @Update("update homework set status = 3 where id = #{id}")
    int archive(long id);

    @Select("""
            select q.id as question_id, q.kp_id, q.question_type, q.difficulty, q.content, q.options,
                   q.answer, q.analysis, hq.score, hq.sort_order, hq.require_guide
            from homework_question hq join question q on q.id = hq.question_id and q.is_deleted = 0
            where hq.homework_id = #{id} and hq.is_deleted = 0
            order by hq.sort_order, hq.id
            """)
    List<Item> items(long id);

    @Update("update homework_question set is_deleted = 1 where homework_id = #{id} and is_deleted = 0")
    int clearItems(long id);

    @Insert("""
            insert into homework_question (homework_id, question_id, sort_order, score, require_guide)
            values (#{id}, #{item.questionId}, #{order}, #{item.score}, #{guide})
            on duplicate key update sort_order = #{order}, score = #{item.score}, require_guide = #{guide},
                                    is_deleted = 0
            """)
    int saveItem(@Param("id") long id, @Param("item") Choice item, @Param("order") int order, @Param("guide") int guide);
}
