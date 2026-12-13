package com.edu.aitutor.module.studystat.mapper;

import com.edu.aitutor.module.studystat.mapper.model.JudgedAggRow;
import com.edu.aitutor.module.studystat.mapper.model.KpJudgedRow;
import com.edu.aitutor.module.studystat.mapper.model.KpReviewRow;
import com.edu.aitutor.module.studystat.mapper.model.UserCourseValueRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学情事实只读 Mapper：直接 SELECT answer_record / homework_submission / homework /
 * review_reminder / chat_message / chat_session 等事务表。
 *
 * <p>《学情统计口径基线(成员D)》第 4 节硬约束（C 已确认 2026-12-12）：
 * 本 Mapper 对这些表只读，绝不 insert / update（包括不回写 used_seconds、submit_status）。</p>
 */
@Mapper
public interface HomeworkFactReadMapper {

    // ==================== 日结事实（按 [from, until) 左闭右开） ====================

    /**
     * 当日作答总用时（秒）按「用户 × 课程」聚合。
     * 口径：所有 answer_record 行（含未判、待人工判），课程取作业归属课程或题目课程。
     * homework_submission.used_seconds 是整卷耗时，与逐题用时重复，仅用于核对、不累加。
     */
    @Select("""
            select a.user_id,
                   coalesce(h.course_id, q.course_id) as course_id,
                   sum(coalesce(a.used_seconds, 0))   as value
            from answer_record a
            left join homework_submission s on s.id = a.submission_id and s.is_deleted = 0
            left join homework h on h.id = s.homework_id and h.is_deleted = 0
            left join question q on q.id = a.question_id
            where a.is_deleted = 0
              and a.answer_time >= #{from} and a.answer_time < #{until}
              and (h.course_id is not null or q.course_id is not null)
            group by a.user_id, coalesce(h.course_id, q.course_id)
            """)
    List<UserCourseValueRow> answerSecondsDaily(@Param("from") LocalDateTime from,
                                                @Param("until") LocalDateTime until);

    /**
     * 当日作业 / 模考已判题聚合（按提交时间 submit_at 落在区间内）。
     * 去重口径：同一提交内同一题只取最新一条（row_number 按 answer_record.id 倒序）。
     */
    @Select("""
            with submitted as (
                select s.id as submission_id, h.course_id
                from homework_submission s
                join homework h on h.id = s.homework_id and h.is_deleted = 0
                where s.is_deleted = 0 and s.submit_status in (2, 3)
                  and s.submit_at >= #{from} and s.submit_at < #{until}
            ),
            ranked as (
                select a.user_id, s.course_id, a.used_seconds, a.is_correct,
                       row_number() over (partition by a.submission_id, a.question_id order by a.id desc) as rn
                from answer_record a
                join submitted s on s.submission_id = a.submission_id
                where a.is_deleted = 0 and a.source_type in (1, 4) and a.is_correct in (0, 1, 2)
            )
            select user_id, course_id,
                   count(*)                                            as judged,
                   sum(case when is_correct = 1 then 1 else 0 end)     as correct,
                   sum(coalesce(used_seconds, 0))                      as total_seconds
            from ranked
            where rn = 1
            group by user_id, course_id
            """)
    List<JudgedAggRow> submissionJudgedDaily(@Param("from") LocalDateTime from,
                                             @Param("until") LocalDateTime until);

    /**
     * 当日同类题练习已判题聚合（answer_time 落在区间内）。
     * 练习无提交记录，每一条作答即一次有效练习，不做去重。
     */
    @Select("""
            select a.user_id, q.course_id as course_id,
                   count(*)                                            as judged,
                   sum(case when a.is_correct = 1 then 1 else 0 end)   as correct,
                   sum(coalesce(a.used_seconds, 0))                    as total_seconds
            from answer_record a
            join question q on q.id = a.question_id
            where a.is_deleted = 0 and a.source_type = 3 and a.submission_id is null
              and a.is_correct in (0, 1, 2)
              and a.answer_time >= #{from} and a.answer_time < #{until}
            group by a.user_id, q.course_id
            """)
    List<JudgedAggRow> practiceJudgedDaily(@Param("from") LocalDateTime from,
                                           @Param("until") LocalDateTime until);

    /** 当日提交作业数：submit_status 2/3 且 submit_at 落在区间内 */
    @Select("""
            select s.user_id, h.course_id as course_id, count(*) as value
            from homework_submission s
            join homework h on h.id = s.homework_id and h.is_deleted = 0
            where s.is_deleted = 0 and s.submit_status in (2, 3)
              and s.submit_at >= #{from} and s.submit_at < #{until}
            group by s.user_id, h.course_id
            """)
    List<UserCourseValueRow> submissionCountDaily(@Param("from") LocalDateTime from,
                                                  @Param("until") LocalDateTime until);

    /** 当日完成复习任务数：finished_at 落在区间内，课程取知识点课程 */
    @Select("""
            select rr.user_id, kp.course_id as course_id, count(*) as value
            from review_reminder rr
            join knowledge_point kp on kp.id = rr.kp_id and kp.is_deleted = 0
            where rr.is_deleted = 0
              and rr.finished_at >= #{from} and rr.finished_at < #{until}
            group by rr.user_id, kp.course_id
            """)
    List<UserCourseValueRow> reviewFinishedDaily(@Param("from") LocalDateTime from,
                                                 @Param("until") LocalDateTime until);

    /**
     * 当日答疑次数：学生消息数（sender_role=1）。
     * B 的口径尚未确认，先按基线默认值实现（消息数）；课程取会话课程，无课程归属的会话暂不计入。
     */
    @Select("""
            select s.user_id, s.course_id as course_id, count(*) as value
            from chat_message m
            join chat_session s on s.id = m.session_id and s.is_deleted = 0
            where m.sender_role = 1 and s.course_id is not null
              and m.create_time >= #{from} and m.create_time < #{until}
            group by s.user_id, s.course_id
            """)
    List<UserCourseValueRow> qaDaily(@Param("from") LocalDateTime from,
                                     @Param("until") LocalDateTime until);

    // ==================== 掌握度事实（全量，无时间窗口） ====================

    /**
     * 全量已判题聚合按「用户 × 知识点」：作业/模考部分（同提交同题取最新）+ 练习部分合并。
     * kp 取 answer_record.kp_id（题目主考知识点为空时退化为 question.kp_id）。
     */
    @Select("""
            with submission_part as (
                select a.user_id,
                       coalesce(a.kp_id, q.kp_id) as kp_id,
                       count(*)                                        as judged,
                       sum(case when a.is_correct = 1 then 1 else 0 end) as correct,
                       sum(coalesce(a.used_seconds, 0))                as total_seconds
                from (
                    select ar.*,
                           row_number() over (partition by ar.submission_id, ar.question_id order by ar.id desc) as rn
                    from answer_record ar
                    where ar.is_deleted = 0 and ar.submission_id is not null
                      and ar.source_type in (1, 4) and ar.is_correct in (0, 1, 2)
                ) a
                left join question q on q.id = a.question_id
                where a.rn = 1 and coalesce(a.kp_id, q.kp_id) is not null
                group by a.user_id, coalesce(a.kp_id, q.kp_id)
            ),
            practice_part as (
                select a.user_id,
                       coalesce(a.kp_id, q.kp_id) as kp_id,
                       count(*)                                        as judged,
                       sum(case when a.is_correct = 1 then 1 else 0 end) as correct,
                       sum(coalesce(a.used_seconds, 0))                as total_seconds
                from answer_record a
                left join question q on q.id = a.question_id
                where a.is_deleted = 0 and a.submission_id is null and a.source_type = 3
                  and a.is_correct in (0, 1, 2)
                  and coalesce(a.kp_id, q.kp_id) is not null
                group by a.user_id, coalesce(a.kp_id, q.kp_id)
            )
            select coalesce(sp.user_id, pp.user_id)          as user_id,
                   coalesce(sp.kp_id, pp.kp_id)              as kp_id,
                   coalesce(sp.judged, 0) + coalesce(pp.judged, 0)   as judged,
                   coalesce(sp.correct, 0) + coalesce(pp.correct, 0) as correct,
                   coalesce(sp.total_seconds, 0) + coalesce(pp.total_seconds, 0) as total_seconds
            from submission_part sp
            left join practice_part pp on pp.user_id = sp.user_id and pp.kp_id = sp.kp_id
            union
            select pp.user_id, pp.kp_id, pp.judged, pp.correct, pp.total_seconds
            from practice_part pp
            left join submission_part sp on sp.user_id = pp.user_id and sp.kp_id = pp.kp_id
            where sp.kp_id is null
            """)
    List<KpJudgedRow> kpJudgedAll();

    /** 全量复习任务聚合按「用户 × 知识点」（复习完成度 = finished / total） */
    @Select("""
            select user_id, kp_id,
                   count(*)                                        as total,
                   sum(case when status = 1 then 1 else 0 end)     as finished
            from review_reminder
            where is_deleted = 0
            group by user_id, kp_id
            """)
    List<KpReviewRow> kpReviewAll();

    // ==================== 教师端作业事实（只读） ====================

    /** 教师待批改数：自己发布且已提交未批改的作业提交数 */
    @Select("""
            select count(*)
            from homework_submission s
            join homework h on h.id = s.homework_id and h.is_deleted = 0
            where s.is_deleted = 0 and h.teacher_id = #{teacherId}
              and s.submit_status in (2, 3) and s.grade_status = 0
            """)
    long pendingGradeCount(@Param("teacherId") Long teacherId);

    /** 周期内面向学生所在班级发布过的作业数（按 publish_at 落在周期内，作业完成率分母） */
    @Select("""
            select count(distinct h.id)
            from homework h
            join course c on c.id = h.course_id and c.is_deleted = 0
            join class_member cm on cm.class_id = coalesce(h.class_id, c.class_id)
               and cm.user_id = #{userId} and cm.member_type = 1 and cm.is_deleted = 0
            where h.is_deleted = 0 and h.status in (1, 2)
              and h.publish_at >= #{from} and h.publish_at < #{until}
            """)
    long publishedHomeworkCount(@Param("userId") Long userId,
                                @Param("from") LocalDateTime from,
                                @Param("until") LocalDateTime until);

    /** 周期内学生提交的作业数（submit_at 落在周期内，作业完成率分子） */
    @Select("""
            select count(distinct s.homework_id)
            from homework_submission s
            where s.user_id = #{userId} and s.is_deleted = 0 and s.submit_status in (2, 3)
              and s.submit_at >= #{from} and s.submit_at < #{until}
            """)
    long submittedHomeworkCount(@Param("userId") Long userId,
                                @Param("from") LocalDateTime from,
                                @Param("until") LocalDateTime until);

    /** 周期内面向该班级发布过的作业数（班级作业完成率分母） */
    @Select("""
            select count(distinct h.id)
            from homework h
            join course c on c.id = h.course_id and c.is_deleted = 0
            where h.is_deleted = 0 and h.status in (1, 2)
              and coalesce(h.class_id, c.class_id) = #{classId}
              and h.publish_at >= #{from} and h.publish_at < #{until}
            """)
    long publishedHomeworkCountForClass(@Param("classId") Long classId,
                                        @Param("from") LocalDateTime from,
                                        @Param("until") LocalDateTime until);

    /** 周期内该班级学生提交的作业数（班级作业完成率分子） */
    @Select("""
            select count(*)
            from homework_submission s
            join homework h on h.id = s.homework_id and h.is_deleted = 0
            join course c on c.id = h.course_id and c.is_deleted = 0
            where s.is_deleted = 0 and s.submit_status in (2, 3)
              and coalesce(h.class_id, c.class_id) = #{classId}
              and s.submit_at >= #{from} and s.submit_at < #{until}
            """)
    long submittedHomeworkCountForClass(@Param("classId") Long classId,
                                        @Param("from") LocalDateTime from,
                                        @Param("until") LocalDateTime until);

    /** 周期内复习任务总数 / 完成数（学生周报「复习巩固」维度） */
    @Select("""
            select count(*)                                        as total,
                   sum(case when rr.status = 1 then 1 else 0 end)  as finished
            from review_reminder rr
            where rr.user_id = #{userId} and rr.is_deleted = 0
              and rr.remind_at >= #{from} and rr.remind_at < #{until}
            """)
    KpReviewRow reviewPeriodSummary(@Param("userId") Long userId,
                                    @Param("from") LocalDateTime from,
                                    @Param("until") LocalDateTime until);

    /** 学生错题本累计条数（教师端学生画像，只读） */
    @Select("""
            select count(*)
            from wrong_question
            where user_id = #{userId} and is_deleted = 0
            """)
    long wrongQuestionCount(@Param("userId") Long userId);

    /** 学生某个统计日是否有学习记录（预警规则：连续 3 天无学习） */
    @Select("""
            select count(*) > 0
            from study_stat_daily
            where user_id = #{userId} and is_deleted = 0
              and stat_date >= #{since} and stat_date <= #{end}
            """)
    boolean hasStudySince(@Param("userId") Long userId,
                          @Param("since") LocalDate since,
                          @Param("end") LocalDate end);
}
