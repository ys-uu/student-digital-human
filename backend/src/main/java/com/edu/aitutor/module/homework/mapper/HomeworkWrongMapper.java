package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.model.HomeworkData.*;
import com.edu.aitutor.module.homework.vo.HomeworkViews.Topic;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface HomeworkWrongMapper {
    String WRONG_FIELDS = """
            select w.id, q.id as question_id, c.id as course_id, cc.course_name, q.kp_id, kp.kp_name,
                   q.content, q.question_type, q.options, a.user_answer, q.answer, q.analysis, w.wrong_count, w.mastery_status, w.last_wrong_at
            """;

    String VISIBLE = """
            from wrong_question w
            join question q on q.id = w.question_id and q.is_deleted = 0
            join course c on c.id = q.course_id and c.is_deleted = 0
            join course_catalog cc on cc.id = c.catalog_id
            left join knowledge_point kp on kp.id = q.kp_id and kp.is_deleted = 0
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
            <if test="kp != null">and q.kp_id = #{kp}</if>
            <if test="mastery != null">and w.mastery_status = #{mastery}</if>
            order by w.last_wrong_at desc, w.id desc limit #{limit} offset #{offset}
            </script>
            """)
    List<WrongItem> list(@Param("student") long student, @Param("course") Long course, @Param("kp") Long kp, @Param("mastery") Integer mastery,
                         @Param("limit") int limit, @Param("offset") long offset);

    @Select("""
            <script>select count(*)
            """ + VISIBLE + """
            <if test="course != null">and q.course_id = #{course}</if>
            <if test="kp != null">and q.kp_id = #{kp}</if>
            <if test="mastery != null">and w.mastery_status = #{mastery}</if>
            </script>
            """)
    long count(@Param("student") long student, @Param("course") Long course, @Param("kp") Long kp, @Param("mastery") Integer mastery);

    @Select("""
            <script>select w.mastery_status, count(*) as count
            """ + VISIBLE + """
            <if test="course != null">and q.course_id = #{course}</if>
            <if test="kp != null">and q.kp_id = #{kp}</if>
            group by w.mastery_status</script>
            """)
    List<MasteryCount> statistics(@Param("student") long student, @Param("course") Long course, @Param("kp") Long kp);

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

    @Select("select distinct cast(kp.id as char) as id, concat(cc.course_name, ' · ', kp.kp_name) as label "
            + VISIBLE + " and kp.id is not null order by label, id")
    List<Topic> topics(long student);

    @Select(WRONG_FIELDS + VISIBLE + " and q.id = #{question} and q.status = 1")
    WrongItem source(@Param("student") long student, @Param("question") long question);

    // A practice answer must never reveal a solution for an outstanding assignment.
    @Select("""
            select q.id, q.course_id, q.kp_id, q.question_type, q.difficulty, q.content, q.options, q.answer, q.analysis
            from question q join question origin on origin.id = #{source} and q.course_id = origin.course_id
            join course c on c.id = q.course_id and c.is_deleted = 0 and c.status = 1
            where q.status = 1 and q.is_deleted = 0 and q.question_type between 1 and 4
              and length(trim(q.answer)) > 0
              and exists (select 1 from class_member cm where cm.class_id = c.class_id
                          and cm.user_id = #{student} and cm.member_type = 1 and cm.is_deleted = 0)
              and ((#{similar} = false and q.id = origin.id)
                or (#{similar} = true and q.id <> origin.id and q.kp_id = origin.kp_id
                    and q.content <> origin.content
                    and abs(cast(q.difficulty as signed) - cast(origin.difficulty as signed)) <= 1))
              and not exists (
                  select 1 from homework_question hq join homework h on h.id = hq.homework_id
                  where hq.question_id = q.id and hq.is_deleted = 0 and h.is_deleted = 0 and h.status <> 3
                    and not exists (select 1 from homework_submission s where s.homework_id = h.id
                                    and s.user_id = #{student} and s.is_deleted = 0 and s.submit_status in (2,3)))
            order by (q.difficulty = origin.difficulty) desc, (q.question_type = origin.question_type) desc,
                     (q.source_type = origin.source_type) desc, q.id desc limit #{limit}
            """)
    List<Question> practice(@Param("student") long student, @Param("source") long source,
                            @Param("similar") boolean similar, @Param("limit") int limit);

    @Insert("""
            insert into answer_record (user_id, question_id, kp_id, source_type, user_answer, is_correct, answer_time)
            values (#{student}, #{q.id}, #{q.kpId}, 3, #{answer}, #{correct}, #{now})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int savePractice(@Param("key") GeneratedKey key, @Param("student") long student, @Param("q") Question question,
                     @Param("answer") String answer, @Param("correct") int correct, @Param("now") LocalDateTime now);
}
