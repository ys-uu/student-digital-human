package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.model.HomeworkData.Question;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface HomeworkQuestionMapper {
    String FIELDS = """
            select id, course_id, kp_id, question_type, difficulty, content, options, answer, analysis
            from question
            """;

    @Select(FIELDS + " where id = #{id} and status = 1 and is_deleted = 0")
    Question question(long id);

    @Select(FIELDS + """
            where course_id = #{courseId} and status = 1 and is_deleted = 0
            order by id desc limit #{limit} offset #{offset}
            """)
    List<Question> list(@Param("courseId") long courseId, @Param("limit") int limit, @Param("offset") long offset);

    @Select("select count(*) from question where course_id = #{courseId} and status = 1 and is_deleted = 0")
    long count(long courseId);

    @Select("""
            <script>
            select distinct question_id from homework_question where is_deleted = 0 and question_id in
            <foreach item="id" collection="ids" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> referencedIds(@Param("ids") List<Long> ids);

    @Select("""
            <script>
            select id from question where course_id = #{courseId} and status = 1 and is_deleted = 0 and id in
            <foreach item="id" collection="ids" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> validIds(@Param("courseId") long courseId, @Param("ids") List<Long> ids);

    @Select("select count(*) from homework_question where question_id = #{id} and is_deleted = 0")
    long references(long id);

    @Select("select count(*) from knowledge_point where id = #{id} and course_id = #{courseId} and is_deleted = 0")
    int knowledgePoint(@Param("id") long id, @Param("courseId") long courseId);

    @Insert("""
            insert into question (course_id, kp_id, question_type, difficulty, content, options, answer, analysis, source_type)
            values (#{courseId}, #{form.kpId}, #{form.questionType}, #{form.difficulty}, #{form.content},
                    #{options}, #{form.answer}, #{form.analysis}, 3)
            """)
    int insert(@Param("courseId") long courseId, @Param("form") QuestionForm form, @Param("options") String options);

    @Update("""
            update question set kp_id = #{form.kpId}, question_type = #{form.questionType}, difficulty = #{form.difficulty},
                    content = #{form.content}, options = #{options}, answer = #{form.answer}, analysis = #{form.analysis}
            where id = #{id}
            """)
    int edit(@Param("id") long id, @Param("form") QuestionForm form, @Param("options") String options);

    @Update("update question set is_deleted = 1 where id = #{id}")
    int remove(long id);
}
