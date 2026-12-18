package com.edu.aitutor.module.studystat.mapper;

import com.edu.aitutor.module.studystat.entity.StudyStatDaily;
import com.edu.aitutor.module.studystat.mapper.model.DailySumRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentWindowRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * study_stat_daily 的写入与查询（D 独占写权，dashboard 只读）。
 *
 * <p>按《学情统计口径基线(成员D)》第 3 节第 3 条：D 不写 course_id=0 的汇总行，
 * 跨课程口径由查询时 SUM 课程行得到。</p>
 */
@Mapper
public interface StudyStatDailyMapper {

    /**
     * 按唯一键 uk_user_course_date upsert：同一天重复跑日结不会多出行，直接覆盖为最新事实。
     * focus_score 一期不计算，统一写入 null（顺带覆盖演示期残留值）。
     */
    @Insert("""
            insert into study_stat_daily
                (user_id, course_id, stat_date, effective_minutes, qa_count, homework_count,
                 exercise_count, correct_count, focus_score, review_finished, avg_answer_seconds)
            values
                (#{userId}, #{courseId}, #{statDate}, #{effectiveMinutes}, #{qaCount}, #{homeworkCount},
                 #{exerciseCount}, #{correctCount}, #{focusScore}, #{reviewFinished}, #{avgAnswerSeconds})
            on duplicate key update
                effective_minutes = values(effective_minutes),
                qa_count          = values(qa_count),
                homework_count    = values(homework_count),
                exercise_count    = values(exercise_count),
                correct_count     = values(correct_count),
                focus_score       = values(focus_score),
                review_finished   = values(review_finished),
                avg_answer_seconds = values(avg_answer_seconds),
                is_deleted        = 0,
                update_time       = current_timestamp
            """)
    int upsert(StudyStatDaily row);

    /** 学生某区间的每日明细，courseId 为空时查全部课程，按日期升序 */
    @Select("""
            <script>
            select id, user_id, course_id, stat_date, effective_minutes, qa_count, homework_count,
                   exercise_count, correct_count, focus_score, review_finished, avg_answer_seconds
            from study_stat_daily
            where user_id = #{userId} and is_deleted = 0
              and stat_date &gt;= #{start} and stat_date &lt;= #{end}
              <if test="courseId != null"> and course_id = #{courseId} </if>
            order by stat_date
            </script>
            """)
    List<StudyStatDaily> selectDaily(@Param("userId") Long userId,
                                     @Param("start") LocalDate start,
                                     @Param("end") LocalDate end,
                                     @Param("courseId") Long courseId);

    /** 学生累计汇总（全量，courseId 为空时跨课程 SUM 课程行） */
    @Select("""
            <script>
            select user_id,
                   sum(effective_minutes) as total_minutes,
                   sum(qa_count)          as total_qa,
                   sum(homework_count)    as total_homework,
                   sum(exercise_count)    as total_exercise,
                   sum(correct_count)     as total_correct
            from study_stat_daily
            where user_id = #{userId} and is_deleted = 0
              <if test="courseId != null"> and course_id = #{courseId} </if>
            group by user_id
            </script>
            """)
    DailySumRow selectTotal(@Param("userId") Long userId, @Param("courseId") Long courseId);

    /** 学生有有效学习的自然日（effective_minutes > 0），倒序，用于计算连续学习天数 */
    @Select("""
            select distinct stat_date
            from study_stat_daily
            where user_id = #{userId} and is_deleted = 0 and effective_minutes > 0
            order by stat_date desc
            limit 400
            """)
    List<LocalDate> selectActiveDates(@Param("userId") Long userId);

    /**
     * 班级内学生近 N 天的逐人汇总（教师端班级分析 / 预警共用）。
     * 课程行通过 course.class_id 圈定班级范围；无记录的学生不出现在结果里，由花名册补齐。
     */
    @Select("""
            select s.user_id,
                   count(distinct s.stat_date)  as active_days,
                   sum(s.effective_minutes)     as total_minutes,
                   sum(s.homework_count)        as homework_count,
                   sum(s.exercise_count)        as exercise_count,
                   sum(s.correct_count)         as correct_count,
                   max(s.stat_date)             as last_date
            from study_stat_daily s
            where s.is_deleted = 0
              and s.stat_date >= #{start} and s.stat_date <= #{end}
              and exists (
                  select 1 from course c
                  where c.id = s.course_id and c.is_deleted = 0 and c.class_id = #{classId}
              )
            group by s.user_id
            """)
    List<StudentWindowRow> selectStudentWindow(@Param("classId") Long classId,
                                               @Param("start") LocalDate start,
                                               @Param("end") LocalDate end);

    /** 某周期内有学习记录的学生 id（周一自动生成上周周报的范围） */
    @Select("""
            select distinct user_id
            from study_stat_daily
            where is_deleted = 0 and stat_date >= #{start} and stat_date <= #{end}
            """)
    List<Long> selectActiveUsers(@Param("start") LocalDate start, @Param("end") LocalDate end);
}
