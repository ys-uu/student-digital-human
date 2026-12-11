package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.model.HomeworkData.*;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface HomeworkWrongMapper {
    String WRONG_FIELDS = """
            select w.id, q.id as question_id, c.id as course_id, cc.course_name, q.kp_id, kp.kp_name,
                   q.content, a.user_answer, q.answer, q.analysis, w.wrong_count, w.mastery_status, w.last_wrong_at
            """;

    String VISIBLE = """
            from wrong_question w
            join question q on q.id = w.question_id and q.is_deleted = 0
            join course c on c.id = q.course_id and c.is_deleted = 0
            join course_catalog cc on cc.id = c.catalog_id
            left join knowledge_point kp on kp.id = w.kp_id and kp.is_deleted = 0
            left join answer_record a on a.id = w.answer_record_id and a.is_deleted = 0
            left join homework_submission s on s.id = a.submission_id
            where w.user_id = #{student} and w.is_deleted = 0
              and (a.submission_id is null or s.submit_status >= 2)
            """;

    @Insert("""
            insert into wrong_question (user_id, question_id, kp_id, answer_record_id, last_wrong_at, wrong_count)
            values (#{student}, #{question}, #{kp}, #{answer}, #{now}, 1)
            on duplicate key update answer_record_id = #{answer}, last_wrong_at = #{now}, wrong_count = wrong_count + 1,
                                    mastery_status = 0, resolved_at = null, is_deleted = 0
            """)
    int addWrong(@Param("student") long student, @Param("question") long question, @Param("kp") Long kp,
                 @Param("answer") long answer, @Param("now") LocalDateTime now);

    @Select("""
            <script>
            """ + WRONG_FIELDS + VISIBLE + """
            <if test="course != null">and q.course_id = #{course}</if>
            <if test="mastery != null">and w.mastery_status = #{mastery}</if>
            order by w.last_wrong_at desc, w.id desc limit #{limit} offset #{offset}
            </script>
            """)
    List<WrongItem> list(@Param("student") long student, @Param("course") Long course, @Param("mastery") Integer mastery,
                         @Param("limit") int limit, @Param("offset") long offset);

    @Select("""
            <script>select count(*)
            """ + VISIBLE + """
            <if test="course != null">and q.course_id = #{course}</if>
            <if test="mastery != null">and w.mastery_status = #{mastery}</if>
            </script>
            """)
    long count(@Param("student") long student, @Param("course") Long course, @Param("mastery") Integer mastery);

    @Select("""
            <script>select w.mastery_status, count(*) as count
            """ + VISIBLE + """
            <if test="course != null">and q.course_id = #{course}</if>
            group by w.mastery_status</script>
            """)
    List<MasteryCount> statistics(@Param("student") long student, @Param("course") Long course);

    @Select(WRONG_FIELDS + VISIBLE + " and w.id = #{id}")
    WrongItem wrong(@Param("student") long student, @Param("id") long id);

    @Update("""
            update wrong_question
            set resolved_at = case when #{status} <> 2 then null
                                   when mastery_status <> 2 then #{now}
                                   else resolved_at end,
                mastery_status = #{status}
            where id = #{id} and user_id = #{student} and is_deleted = 0
            """)
    int setMastery(@Param("student") long student, @Param("id") long id, @Param("status") int status,
                   @Param("now") LocalDateTime now);
}
