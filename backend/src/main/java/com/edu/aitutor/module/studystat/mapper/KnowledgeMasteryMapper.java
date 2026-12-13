package com.edu.aitutor.module.studystat.mapper;

import com.edu.aitutor.module.studystat.entity.KnowledgeMastery;
import com.edu.aitutor.module.studystat.mapper.model.KpInfoRow;
import com.edu.aitutor.module.studystat.mapper.model.MasteryJoinRow;
import com.edu.aitutor.module.studystat.mapper.model.UserAvgRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * knowledge_mastery 的写入与查询（D 独占写权，dashboard 只读）。
 */
@Mapper
public interface KnowledgeMasteryMapper {

    /**
     * 按唯一键 uk_user_kp upsert：全量重算时覆盖同一行，不产生历史冗余。
     */
    @Insert("""
            insert into knowledge_mastery
                (user_id, kp_id, course_id, mastery_score, accuracy_rate, avg_answer_seconds,
                 review_completion, exercise_total, weak_flag, last_calc_at)
            values
                (#{userId}, #{kpId}, #{courseId}, #{masteryScore}, #{accuracyRate}, #{avgAnswerSeconds},
                 #{reviewCompletion}, #{exerciseTotal}, #{weakFlag}, #{lastCalcAt})
            on duplicate key update
                course_id         = values(course_id),
                mastery_score     = values(mastery_score),
                accuracy_rate     = values(accuracy_rate),
                avg_answer_seconds = values(avg_answer_seconds),
                review_completion = values(review_completion),
                exercise_total    = values(exercise_total),
                weak_flag         = values(weak_flag),
                last_calc_at      = values(last_calc_at),
                is_deleted        = 0,
                update_time       = current_timestamp
            """)
    int upsert(KnowledgeMastery row);

    /**
     * 学生掌握度列表（含知识点名），courseId / weakOnly 为空时不过滤。
     * 排序：薄弱优先，再按掌握度升序，方便前端直接取“最需要补的点”。
     */
    @Select("""
            <script>
            select m.user_id, m.kp_id, m.course_id, m.mastery_score, m.accuracy_rate,
                   m.avg_answer_seconds, m.review_completion, m.exercise_total, m.weak_flag,
                   kp.kp_name, kp.mastery_threshold
            from knowledge_mastery m
            join knowledge_point kp on kp.id = m.kp_id and kp.is_deleted = 0
            where m.user_id = #{userId} and m.is_deleted = 0
              <if test="courseId != null"> and m.course_id = #{courseId} </if>
              <if test="weakOnly != null and weakOnly"> and m.weak_flag = 1 </if>
            order by m.weak_flag desc, m.mastery_score asc, m.exercise_total desc
            </script>
            """)
    List<MasteryJoinRow> selectByUser(@Param("userId") Long userId,
                                      @Param("courseId") Long courseId,
                                      @Param("weakOnly") Boolean weakOnly);

    /** 全量知识点阈值与课程映射：掌握度重算与薄弱判定共用 */
    @Select("""
            select id as kp_id, kp_name, course_id, mastery_threshold
            from knowledge_point
            where is_deleted = 0
            """)
    List<KpInfoRow> selectKpInfo();

    /** 指定学生的掌握度平均分（教师端预警：平均掌握度 < 65） */
    @Select("""
            <script>
            select user_id, avg(mastery_score) as avg_score
            from knowledge_mastery
            where is_deleted = 0
              and user_id in
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">#{uid}</foreach>
            group by user_id
            </script>
            """)
    List<UserAvgRow> selectAvgByUsers(@Param("userIds") List<Long> userIds);

    /** 班级薄弱知识点分布（教师工作台），按薄弱人数倒序取前 10 */
    @Select("""
            select m.kp_id, kp.kp_name, m.course_id, count(*) as weak_students
            from knowledge_mastery m
            join knowledge_point kp on kp.id = m.kp_id and kp.is_deleted = 0
            where m.weak_flag = 1 and m.is_deleted = 0
              and exists (
                  select 1 from course c
                  where c.id = m.course_id and c.is_deleted = 0 and c.class_id = #{classId}
              )
            group by m.kp_id, kp.kp_name, m.course_id
            order by weak_students desc, m.kp_id
            limit 10
            """)
    List<MasteryJoinRow> selectWeakDistribution(@Param("classId") Long classId);

    /**
     * 班级内学生的掌握度明细（教师端班级分析）。
     * 平均掌握度按 exercise_total 加权，避免只做过 1 道题的学生拉偏平均值。
     */
    @Select("""
            select m.user_id, m.kp_id, m.course_id, m.mastery_score, m.exercise_total
            from knowledge_mastery m
            where m.is_deleted = 0
              and exists (
                  select 1 from course c
                  where c.id = m.course_id and c.is_deleted = 0 and c.class_id = #{classId}
              )
            """)
    List<MasteryJoinRow> selectClassMastery(@Param("classId") Long classId);
}
