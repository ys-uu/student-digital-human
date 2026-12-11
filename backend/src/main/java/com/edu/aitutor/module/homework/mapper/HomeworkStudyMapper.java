package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.model.HomeworkStudyData.JudgedAnswer;
import com.edu.aitutor.module.homework.model.HomeworkStudyData.Submission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface HomeworkStudyMapper {
    String SUBMITTED_WORK = """
            from homework_submission s
            join homework h on h.id = s.homework_id and h.is_deleted = 0
            where s.user_id = #{studentId} and s.is_deleted = 0 and s.submit_status in (2, 3)
              and s.submit_at >= #{from} and s.submit_at < #{until}
              and (#{courseId} is null or h.course_id = #{courseId})
            """;

    @Select("""
            select s.id as submission_id, h.id as homework_id, h.course_id, h.class_id, h.homework_type,
                   s.submit_at as submitted_at, s.submit_status, s.grade_status, s.objective_score,
                   s.subjective_score, case when s.grade_status in (1, 2) then s.total_score end as final_score
            """ + SUBMITTED_WORK + " order by s.submit_at, s.id")
    List<Submission> submissions(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                                 @Param("from") LocalDateTime from, @Param("until") LocalDateTime until);

    @Select("""
            with submitted as (
                select s.id, h.course_id, s.submit_at
            """ + SUBMITTED_WORK + """
            ), ranked_answers as (
                select a.id as answer_id, a.submission_id, s.course_id, a.question_id, a.kp_id,
                       a.source_type, a.is_correct, a.score, s.submit_at as activity_at,
                       row_number() over (partition by a.submission_id, a.question_id order by a.id desc) as answer_rank
                from submitted s join answer_record a on a.submission_id = s.id
                where a.user_id = #{studentId} and a.is_deleted = 0 and a.source_type in (1, 4)
            )
            select answer_id, submission_id, course_id, question_id, kp_id, source_type, is_correct, score, activity_at
            from ranked_answers
            where answer_rank = 1 and is_correct in (0, 1, 2)
            order by activity_at, answer_id
            """)
    List<JudgedAnswer> submissionAnswers(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                                         @Param("from") LocalDateTime from, @Param("until") LocalDateTime until);

    @Select("""
            select a.id as answer_id, a.submission_id, q.course_id, a.question_id, a.kp_id, a.source_type,
                   a.is_correct, a.score, a.answer_time as activity_at
            from answer_record a join question q on q.id = a.question_id
            where a.user_id = #{studentId} and a.is_deleted = 0 and a.submission_id is null
              and a.source_type = 3 and a.is_correct in (0, 1, 2)
              and a.answer_time >= #{from} and a.answer_time < #{until}
              and (#{courseId} is null or q.course_id = #{courseId})
            order by a.answer_time, a.id
            """)
    List<JudgedAnswer> practiceAnswers(@Param("studentId") long studentId, @Param("courseId") Long courseId,
                                       @Param("from") LocalDateTime from, @Param("until") LocalDateTime until);
}
