package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.model.HomeworkData.GeneratedKey;
import com.edu.aitutor.module.homework.model.HomeworkData.Question;
import com.edu.aitutor.module.homework.model.QuestionBankScope;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface HomeworkQuestionMapper {
    String FIELDS = """
            select id, coalesce(course_id, custom_course_id) as course_id, kp_id, question_type, difficulty,
                   content, options, answer, analysis
            from question
            """;
    String SELECTABLE = """
            and (question_type not in (1, 2)
              or (json_type(options) in ('OBJECT', 'ARRAY') and json_length(options) >= 2))
            """;

    String SCOPE = " (course_id = #{scope.courseId} or custom_course_id = #{scope.customCourseId}) ";

    @Select("""
            select course_id, custom_course_id from question where id = #{id} and status = 1 and is_deleted = 0
            """ + SELECTABLE)
    QuestionBankScope scope(long id);

    @Select("""
            select cast(c.id as char) as id, cc.course_name, ci.class_name, false as custom_course
            from course c join course_catalog cc on cc.id = c.catalog_id
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            where c.teacher_id = #{teacher} and c.status = 1 and c.is_deleted = 0
            union all
            select cast(id as char), course_name, null, true from teacher_custom_course where teacher_id = #{teacher}
            order by custom_course, course_name, id
            """)
    List<BankCourse> courses(long teacher);

    @Select("select id from teacher_custom_course where id = #{id} and teacher_id = #{teacher}")
    Long customCourse(@Param("id") long id, @Param("teacher") long teacher);

    @Select("select id from teacher_custom_course where id = #{id} and teacher_id = #{teacher} for update")
    Long lockCustomCourse(@Param("id") long id, @Param("teacher") long teacher);

    @Select(FIELDS + " where " + SCOPE + " and status = 1 and is_deleted = 0 " + SELECTABLE + """
            order by id desc limit #{limit} offset #{offset}
            """)
    List<Question> list(@Param("scope") QuestionBankScope scope, @Param("limit") int limit, @Param("offset") long offset);

    @Select("select count(*) from question where " + SCOPE + " and status = 1 and is_deleted = 0 " + SELECTABLE)
    long count(@Param("scope") QuestionBankScope scope);

    @Select("""
            <script>
            select distinct question_id from homework_question where is_deleted = 0 and question_id in
            <foreach item="id" collection="ids" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> referencedIds(@Param("ids") List<Long> ids);

    @Select("""
            <script>
            select id from question where course_id = #{courseId} and status = 1 and is_deleted = 0
            """ + SELECTABLE + """
            and id in
            <foreach item="id" collection="ids" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> validIds(@Param("courseId") long courseId, @Param("ids") List<Long> ids);

    @Select("select count(*) from homework_question where question_id = #{id} and is_deleted = 0")
    long references(long id);

    @Select("select count(*) from knowledge_point where id = #{id} and course_id = #{courseId} and is_deleted = 0")
    int knowledgePoint(@Param("id") long id, @Param("courseId") long courseId);

    @Insert("""
            insert into question (course_id, custom_course_id, kp_id, question_type, difficulty, content, options, answer, analysis,
                                  source_type, author_teacher_id)
            values (#{scope.courseId}, #{scope.customCourseId}, #{form.kpId}, #{form.questionType}, #{form.difficulty}, #{form.content},
                    #{options}, #{form.answer}, #{form.analysis}, 3, #{teacherId})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insert(@Param("key") GeneratedKey key, @Param("scope") QuestionBankScope scope,
               @Param("teacherId") long teacherId, @Param("form") QuestionForm form, @Param("options") String options);

    @Update("""
            update question set kp_id = #{form.kpId}, question_type = #{form.questionType}, difficulty = #{form.difficulty},
                    content = #{form.content}, options = #{options}, answer = #{form.answer}, analysis = #{form.analysis}
            where id = #{id}
            """)
    int edit(@Param("id") long id, @Param("form") QuestionForm form, @Param("options") String options);

    @Update("update question set is_deleted = 1 where id = #{id}")
    int remove(long id);

    record BankCourse(String id, String courseName, String className, boolean customCourse) {}
}
