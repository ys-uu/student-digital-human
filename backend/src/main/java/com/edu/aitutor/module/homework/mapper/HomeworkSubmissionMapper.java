package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.dto.HomeworkForms.Answer;
import com.edu.aitutor.module.homework.model.HomeworkData.*;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface HomeworkSubmissionMapper {
    String SUBMISSION_FIELDS = """
            select s.id, s.homework_id, s.user_id, u.real_name as student_name, s.submit_status,
                   s.start_at, s.submit_at, s.objective_score, s.subjective_score,
                   s.total_score, s.grade_status, s.teacher_comment
            from homework_submission s join sys_user u on u.id = s.user_id
            """;

    @Select(SUBMISSION_FIELDS + " where s.id = #{id} and s.is_deleted = 0")
    Submission submission(long id);

    @Select(SUBMISSION_FIELDS + " where s.homework_id = #{homeworkId} and s.user_id = #{studentId} and s.is_deleted = 0")
    Submission studentSubmission(@Param("homeworkId") long homeworkId, @Param("studentId") long studentId);

    String MISSING = """
            from class_member cm join sys_user u on u.id = cm.user_id
            left join homework_submission s on s.homework_id = #{id} and s.user_id = cm.user_id and s.is_deleted = 0
            where cm.class_id = #{classId} and cm.member_type = 1 and cm.is_deleted = 0
              and coalesce(s.submit_status, 0) < 2
            """;

    @Select("""
            select null as submission_id, cast(#{id} as char) as homework_id, cast(cm.user_id as char) as user_id,
                   u.real_name as student_name, coalesce(s.submit_status, 0) as submit_status,
                   null as start_at, null as submit_at, null as objective_score, null as subjective_score,
                   null as total_score, 0 as grade_status, null as teacher_comment
            """ + MISSING + " order by cm.user_id limit #{limit} offset #{offset}")
    List<com.edu.aitutor.module.homework.vo.HomeworkViews.Submission> missing(
            @Param("id") long id, @Param("classId") Long classId, @Param("limit") int limit, @Param("offset") long offset);

    @Select("select count(*) " + MISSING)
    long missingCount(@Param("id") long id, @Param("classId") Long classId);

    @Select(SUBMISSION_FIELDS + """
            where s.homework_id = #{id} and s.is_deleted = 0 and s.submit_status >= 2
            order by s.submit_at desc, s.id desc limit #{limit} offset #{offset}
            """)
    List<Submission> submissions(@Param("id") long id, @Param("limit") int limit, @Param("offset") long offset);

    @Select("select count(*) from homework_submission where homework_id = #{id} and is_deleted = 0 and submit_status >= 2")
    long submittedCount(long id);

    @Select("select count(*) from homework_submission where homework_id = #{id} and is_deleted = 0 and submit_status > 0")
    long startedCount(long id);

    @Insert("""
            insert into homework_submission (homework_id, user_id, submit_status, start_at)
            values (#{homeworkId}, #{studentId}, 1, #{now})
            on duplicate key update start_at = #{now}, submit_status = 1, is_deleted = 0
            """)
    int start(@Param("homeworkId") long homeworkId, @Param("studentId") long studentId,
              @Param("now") LocalDateTime now);

    @Select("""
            select a.id, a.question_id, a.user_answer, a.is_correct, a.score
            from answer_record a
            join (
                select max(id) as latest_id
                from answer_record
                where submission_id = #{submissionId} and source_type in (1, 4) and is_deleted = 0
                group by question_id
            ) latest on latest.latest_id = a.id
            """)
    List<Response> answers(long submissionId);

    @Insert("""
            insert into answer_record (submission_id, user_id, question_id, kp_id, source_type, user_answer,
                                       is_correct, score, used_seconds, guide_rounds, answer_time)
            values (#{submissionId}, #{studentId}, #{item.questionId}, #{item.kpId}, #{sourceType}, #{answer.userAnswer},
                    #{correct}, #{score}, #{answer.usedSeconds}, coalesce(#{answer.guideRounds}, 0), #{now})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "key.id", keyColumn = "id")
    int insertAnswer(@Param("key") GeneratedKey key, @Param("submissionId") long submissionId,
                     @Param("studentId") long studentId, @Param("item") Item item, @Param("sourceType") int sourceType,
                     @Param("answer") Answer answer, @Param("correct") Integer correct,
                     @Param("score") BigDecimal score, @Param("now") LocalDateTime now);

    @Update("""
            update answer_record set user_answer = #{answer.userAnswer}, is_correct = #{correct}, score = #{score},
                    used_seconds = #{answer.usedSeconds}, guide_rounds = coalesce(#{answer.guideRounds}, 0),
                    answer_time = #{now}
            where id = #{id}
            """)
    int updateAnswer(@Param("id") long id, @Param("answer") Answer answer, @Param("correct") Integer correct,
                     @Param("score") BigDecimal score, @Param("now") LocalDateTime now);

    @Update("""
            update answer_record set is_correct = #{correct}, score = #{score}, answer_time = #{now}
            where id = #{id}
            """)
    int finalizeDraft(@Param("id") long id, @Param("correct") int correct,
                      @Param("score") BigDecimal score, @Param("now") LocalDateTime now);

    @Update("""
            update homework_submission set submit_status = #{status}, submit_at = #{now},
                    used_seconds = #{elapsed}, objective_score = #{objectiveScore}, total_score = #{totalScore},
                    grade_status = #{gradeStatus}
            where id = #{id}
            """)
    int submit(@Param("id") long id, @Param("status") int status, @Param("now") LocalDateTime now,
               @Param("elapsed") int elapsed, @Param("objectiveScore") BigDecimal objectiveScore,
               @Param("totalScore") BigDecimal totalScore, @Param("gradeStatus") int gradeStatus);

    @Update("""
            update homework_submission set subjective_score = #{subjective}, total_score = #{total},
                    teacher_comment = #{comment}, grade_status = 2 where id = #{id}
            """)
    int grade(@Param("id") long id, @Param("subjective") BigDecimal subjective,
              @Param("total") BigDecimal total, @Param("comment") String comment);

    @Select("""
            select count(*) as submitted,
                   (select count(*) from class_member cm where cm.class_id = #{classId}
                    and cm.member_type = 1 and cm.is_deleted = 0) as total,
                   avg(case when s.grade_status in (1,2) then s.total_score end) as avg_score,
                   max(case when s.grade_status in (1,2) then s.total_score end) as max_score,
                   min(case when s.grade_status in (1,2) then s.total_score end) as min_score
            from homework_submission s
            where s.homework_id = #{id} and s.is_deleted = 0 and s.submit_status >= 2
            """)
    Statistics statistics(@Param("id") long id, @Param("classId") Long classId);

    @Select("""
            select a.question_id,
                   sum(case when a.is_correct in (0, 2) then 1 else 0 end) as wrong_count,
                   count(*) as judged_count
            from answer_record a join (
                select max(r.id) as latest_id
                from answer_record r join homework_submission s on s.id = r.submission_id
                where s.homework_id = #{id} and s.submit_status >= 2 and s.is_deleted = 0
                  and r.is_deleted = 0 and r.source_type in (1, 4)
                group by r.submission_id, r.question_id
            ) latest on latest.latest_id = a.id
            where a.is_correct in (0, 1, 2)
            group by a.question_id
            order by 1.0 * sum(case when a.is_correct in (0, 2) then 1 else 0 end) / count(*) desc, a.question_id
            """)
    List<ErrorCount> judgedCounts(long id);

    @Select("""
            select total_score from homework_submission
            where homework_id = #{id} and is_deleted = 0 and submit_status in (2,3)
              and grade_status in (1,2) and total_score is not null
            """)
    List<BigDecimal> finalScores(long id);
}
