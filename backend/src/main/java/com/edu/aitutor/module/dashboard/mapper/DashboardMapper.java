package com.edu.aitutor.module.dashboard.mapper;

import com.edu.aitutor.module.dashboard.vo.DashboardOverviewVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 数据大屏聚合查询。所有口径均直接基于明细表或聚合统计表，避免前端二次汇总。
 */
@Mapper
public interface DashboardMapper {

    @Select("<script>" +
            "select count(distinct s.user_id) as active_students, " +
            "coalesce(sum(s.effective_minutes), 0) as study_minutes, " +
            "coalesce(sum(s.exercise_count), 0) as exercise_count, " +
            "coalesce(sum(s.correct_count), 0) as correct_count " +
            "from study_stat_daily s " +
            "where s.is_deleted = 0 and s.stat_date &gt;= #{start} " +
            "<if test='courseId != null'> and s.course_id = #{courseId} </if>" +
            "</script>")
    Map<String, Object> selectStudySummary(@Param("start") LocalDate start,
                                          @Param("courseId") Long courseId);

    @Select("<script>" +
            "select count(*) from chat_session c " +
            "where c.is_deleted = 0 and date(c.create_time) &gt;= #{start} " +
            "<if test='courseId != null'> and c.course_id = #{courseId} </if>" +
            "</script>")
    long countQaSessions(@Param("start") LocalDate start,
                         @Param("courseId") Long courseId);

    @Select("<script>" +
            "select coalesce(round(avg(km.mastery_score), 1), 0) from knowledge_mastery km " +
            "where km.is_deleted = 0 " +
            "<if test='courseId != null'> and km.course_id = #{courseId} </if>" +
            "</script>")
    double selectAverageMastery(@Param("courseId") Long courseId);

    @Select("select count(*) from homework_submission " +
            "where is_deleted = 0 and grade_status = 0 and submit_status in (2, 3)")
    long countPendingHomework();

    @Select("select count(*) as call_count, " +
            "coalesce(sum(total_tokens), 0) as total_tokens, " +
            "coalesce(round(avg(duration_ms)), 0) as avg_duration_ms, " +
            "coalesce(round(sum(status = 1) * 100 / count(*), 1), 0) as success_rate " +
            "from ai_usage_log where create_time >= #{start}")
    Map<String, Object> selectAiSummary(@Param("start") LocalDate start);

    /**
     * 学生活跃趋势：每日活跃学生数（按学习行为去重）+ 每日新增注册学生数。
     * 教务管理员关注平台活跃规模与注册增长，不看个人学习行为明细。
     */
    @Select("<script>" +
            "select date_format(t.d, '%m-%d') as `date`, " +
            "sum(t.active_students) as active_students, " +
            "sum(t.new_students) as new_students " +
            "from (" +
            "  select s.stat_date as d, count(distinct s.user_id) as active_students, 0 as new_students " +
            "  from study_stat_daily s " +
            "  where s.is_deleted = 0 and s.stat_date &gt;= #{start} " +
            "  <if test='courseId != null'> and s.course_id = #{courseId} </if>" +
            "  group by s.stat_date " +
            "  union all " +
            "  select date(u.create_time) as d, 0 as active_students, count(*) as new_students " +
            "  from sys_user u " +
            "  where u.is_deleted = 0 and u.role = 1 and u.create_time &gt;= #{start} " +
            "  group by date(u.create_time)" +
            ") t " +
            "group by t.d order by t.d" +
            "</script>")
    List<DashboardOverviewVO.TrendPoint> selectActiveTrend(@Param("start") LocalDate start,
                                                           @Param("courseId") Long courseId);

    @Select("<script>" +
            "select t.name as name, count(*) as value from (" +
            "  select case when km.mastery_score &lt; 60 then '薄弱' " +
            "              when km.mastery_score &lt; 75 then '一般' " +
            "              when km.mastery_score &lt; 90 then '良好' else '优秀' end as name " +
            "  from knowledge_mastery km where km.is_deleted = 0 " +
            "  <if test='courseId != null'> and km.course_id = #{courseId} </if>" +
            ") t group by t.name" +
            "</script>")
    List<DashboardOverviewVO.NameValue> selectMasteryDistribution(@Param("courseId") Long courseId);

    /** 课程学习排行：当前正在学习该课程的在读学生数（班级成员去重） */
    @Select("select cc.course_name as name, count(distinct cm.user_id) as value " +
            "from course c " +
            "join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0 " +
            "join class_member cm on cm.class_id = c.class_id and cm.member_type = 1 and cm.is_deleted = 0 " +
            "join sys_user u on u.id = cm.user_id and u.role = 1 and u.is_deleted = 0 " +
            "where c.is_deleted = 0 and c.status = 1 " +
            "group by cc.id, cc.course_name order by value desc, cc.course_name limit 8")
    List<DashboardOverviewVO.NameValue> selectCourseRanking();

    @Select("<script>" +
            "select kp.kp_name as name, round(avg(km.mastery_score), 1) as value " +
            "from knowledge_mastery km join knowledge_point kp on kp.id = km.kp_id " +
            "where km.is_deleted = 0 and kp.is_deleted = 0 " +
            "<if test='courseId != null'> and km.course_id = #{courseId} </if>" +
            "group by kp.id, kp.kp_name order by value asc limit 10" +
            "</script>")
    List<DashboardOverviewVO.NameValue> selectWeakPoints(@Param("courseId") Long courseId);

    @Select("select ci.class_name as name, count(distinct cm.user_id) as students, " +
            "coalesce(round(avg(t.minutes)), 0) as avg_minutes, " +
            "coalesce(round(avg(m.mastery), 1), 0) as avg_mastery " +
            "from class_info ci " +
            "join class_member cm on cm.class_id = ci.id and cm.member_type = 1 " +
            "left join (select s.user_id, sum(s.effective_minutes) as minutes from study_stat_daily s " +
            "           where s.is_deleted = 0 and s.stat_date >= #{start} group by s.user_id) t on t.user_id = cm.user_id " +
            "left join (select km.user_id, avg(km.mastery_score) as mastery from knowledge_mastery km " +
            "           where km.is_deleted = 0 group by km.user_id) m on m.user_id = cm.user_id " +
            "where ci.is_deleted = 0 " +
            "group by ci.id, ci.class_name order by ci.id")
    List<DashboardOverviewVO.ClassCompare> selectClassCompare(@Param("start") LocalDate start);

    @Select("select * from (" +
            "  select u.real_name as student_name, ci.class_name as class_name, '连续 3 天未学习' as reason " +
            "  from sys_user u " +
            "  join class_member cm on cm.user_id = u.id and cm.member_type = 1 " +
            "  join class_info ci on ci.id = cm.class_id " +
            "  where u.is_deleted = 0 and u.role = 1 " +
            "    and ci.is_deleted = 0 " +
            "    and not exists (select 1 from study_stat_daily s where s.user_id = u.id " +
            "                    and s.is_deleted = 0 and s.stat_date >= date_sub(curdate(), interval 3 day)) " +
            "  union all " +
            "  select u.real_name, ci.class_name, '平均掌握度低于 65 分' " +
            "  from sys_user u " +
            "  join class_member cm on cm.user_id = u.id and cm.member_type = 1 " +
            "  join class_info ci on ci.id = cm.class_id " +
            "  join (select user_id, avg(mastery_score) as avg_score from knowledge_mastery " +
            "        where is_deleted = 0 group by user_id) m on m.user_id = u.id " +
            "  where u.is_deleted = 0 and u.role = 1 and m.avg_score < 65 " +
            "    and ci.is_deleted = 0 " +
            "  union all " +
            "  select u.real_name, ci.class_name, '近 7 天正确率低于 70%' " +
            "  from sys_user u " +
            "  join class_member cm on cm.user_id = u.id and cm.member_type = 1 " +
            "  join class_info ci on ci.id = cm.class_id " +
            "  join (select user_id, sum(correct_count) * 100 / nullif(sum(exercise_count), 0) as rate " +
            "        from study_stat_daily where is_deleted = 0 " +
            "          and stat_date >= date_sub(curdate(), interval 7 day) group by user_id) r on r.user_id = u.id " +
            "  where u.is_deleted = 0 and u.role = 1 and r.rate < 70 " +
            "    and ci.is_deleted = 0 " +
            ") t limit 12")
    List<DashboardOverviewVO.WarningItem> selectWarnings();

    @Select("select scene_type as name, count(*) as value from ai_usage_log " +
            "where create_time >= #{start} group by scene_type order by value desc")
    List<DashboardOverviewVO.NameValue> selectAiSceneDistribution(@Param("start") LocalDate start);

    /**
     * 运营动态（教务管理员视角）：只保留人员注册、课程开设、班级创建、入班审批结果，
     * 不展示学生学习行为与教师作业发布等教学事务明细。
     */
    @Select("select t.type, t.user_name, t.content, date_format(t.at, '%m-%d %H:%i') as time from (" +
            "  (select 'user' as `type`, u.real_name as user_name, " +
            "          concat('注册为', case u.role when 1 then '学生' when 2 then '教师' else '管理员' end) as content, " +
            "          u.create_time as at " +
            "   from sys_user u where u.is_deleted = 0 order by u.id desc limit 8) " +
            "  union all " +
            "  (select 'course', coalesce(u.real_name, '教务管理员'), concat('开设课程《', cc.course_name, '》'), " +
            "          c.create_time " +
            "   from course c join course_catalog cc on cc.id = c.catalog_id " +
            "   left join sys_user u on u.id = c.teacher_id " +
            "   where c.is_deleted = 0 order by c.id desc limit 6) " +
            "  union all " +
            "  (select 'class', coalesce(u.real_name, '教务管理员'), concat('创建班级 ', ci.class_name), " +
            "          ci.create_time " +
            "   from class_info ci left join sys_user u on u.id = ci.owner_teacher_id " +
            "   where ci.is_deleted = 0 order by ci.id desc limit 6) " +
            "  union all " +
            "  (select 'join', u.real_name, " +
            "          concat('入班申请', case j.status when 'APPROVED' then '已通过' else '已驳回' end, ' · ', ci.class_name), " +
            "          j.reviewed_at " +
            "   from class_join_request j " +
            "   join sys_user u on u.id = j.student_id " +
            "   join class_info ci on ci.id = j.class_id " +
            "   where j.reviewed_at is not null " +
            "   order by j.id desc limit 6) " +
            ") t order by t.at desc limit 14")
    List<DashboardOverviewVO.LiveEvent> selectLiveEvents();

    /** 用户/课程/班级规模：教务管理员关注的注册量与本月新增 */
    @Select("select " +
            "(select count(*) from sys_user where is_deleted = 0 and role = 1) as students, " +
            "(select count(*) from sys_user where is_deleted = 0 and role = 1 and create_time >= #{monthStart}) as students_new, " +
            "(select count(*) from sys_user where is_deleted = 0 and role = 2) as teachers, " +
            "(select count(*) from sys_user where is_deleted = 0 and role = 2 and create_time >= #{monthStart}) as teachers_new, " +
            "(select count(*) from course where is_deleted = 0) as courses, " +
            "(select count(*) from class_info where is_deleted = 0) as classes")
    Map<String, Object> selectScaleSummary(@Param("monthStart") LocalDate monthStart);

    /** 今日作业提交情况：应交份数按已发布作业覆盖的班级人数统计 */
    @Select("select " +
            "(select count(*) from homework h where h.is_deleted = 0 and h.status = 1 and h.publish_at >= #{start}) as published, " +
            "(select count(*) from homework_submission s join homework h on h.id = s.homework_id " +
            "  where s.is_deleted = 0 and h.is_deleted = 0 and h.status in (1, 2, 3) " +
            "    and h.publish_at >= #{start} and s.submit_status in (2, 3)) as submitted, " +
            "(select count(*) from homework h join class_member cm on cm.class_id = h.class_id and cm.member_type = 1 " +
            "  where h.is_deleted = 0 and h.status = 1 and h.publish_at >= #{start}) as expected")
    Map<String, Object> selectHomeworkSubmitStat(@Param("start") LocalDate start);

    /** 待处理学情预警人数：三类预警条件去重统计 */
    @Select("select count(*) from (" +
            "  select u.id from sys_user u " +
            "  join class_member cm on cm.user_id = u.id and cm.member_type = 1 " +
            "  join class_info ci on ci.id = cm.class_id " +
            "  where u.is_deleted = 0 and u.role = 1 and ci.is_deleted = 0 " +
            "    and not exists (select 1 from study_stat_daily s where s.user_id = u.id " +
            "                    and s.is_deleted = 0 and s.stat_date >= date_sub(curdate(), interval 3 day)) " +
            "  union " +
            "  select u.id from sys_user u " +
            "  join class_member cm on cm.user_id = u.id and cm.member_type = 1 " +
            "  join class_info ci on ci.id = cm.class_id " +
            "  join (select user_id, avg(mastery_score) as avg_score from knowledge_mastery " +
            "        where is_deleted = 0 group by user_id) m on m.user_id = u.id " +
            "  where u.is_deleted = 0 and u.role = 1 and m.avg_score < 65 and ci.is_deleted = 0 " +
            "  union " +
            "  select u.id from sys_user u " +
            "  join class_member cm on cm.user_id = u.id and cm.member_type = 1 " +
            "  join class_info ci on ci.id = cm.class_id " +
            "  join (select user_id, sum(correct_count) * 100 / nullif(sum(exercise_count), 0) as rate " +
            "        from study_stat_daily where is_deleted = 0 " +
            "          and stat_date >= date_sub(curdate(), interval 7 day) group by user_id) r on r.user_id = u.id " +
            "  where u.is_deleted = 0 and u.role = 1 and r.rate < 70 and ci.is_deleted = 0 " +
            ") t")
    long countPendingWarnings();

    /** 今日教师新发布的作业数，用于教师动作在大屏上的即时反馈 */
    @Select("select count(*) from homework " +
            "where is_deleted = 0 and status = 1 and publish_at >= #{start}")
    long countTodayHomework(@Param("start") LocalDate start);

    @Select("select count(*) from sys_user_role ur join sys_role r on r.id = ur.role_id " +
            "where ur.user_id = #{userId} and r.role_code = 'admin'")
    int countAdminRole(@Param("userId") Long userId);

    // ---------------- 以下仅用于演示数据模拟器 ----------------

    /** 补齐当天缺失的学习统计，保证模拟器有行可累加 */
    @Insert("insert ignore into study_stat_daily " +
            "(user_id, course_id, stat_date, effective_minutes, qa_count, homework_count, " +
            " exercise_count, correct_count, focus_score, review_finished, avg_answer_seconds) " +
            "select u.id, c.id, curdate(), 30, 0, 0, 15, 10, 70, 0, 60 " +
            "from sys_user u cross join (" +
            "  select min(c.id) as id from course c join course_catalog cc on cc.id = c.catalog_id " +
            "  where c.is_deleted = 0 and cc.course_code in ('CS101', 'EN201', 'MA301') group by cc.id" +
            ") c where u.user_no like 'S2024%' and u.is_deleted = 0")
    int ensureTodayStudyStat();

    /** 随机挑一名学生写一条 AI 调用日志 */
    @Insert("insert into ai_usage_log " +
            "(user_id, model_name, scene_type, prompt_tokens, completion_tokens, total_tokens, " +
            " duration_ms, status, create_time) " +
            "select u.id, 'demo-simulator', 1 + floor(rand() * 5), " +
            "       260 + floor(rand() * 300), 140 + floor(rand() * 200), " +
            "       400 + floor(rand() * 500), 700 + floor(rand() * 1500), 1, now() " +
            "from sys_user u " +
            "where u.user_no like 'S2024%' and u.is_deleted = 0 " +
            "order by rand() limit 1")
    int insertSimulatedAiLog();

    /** 随机挑一名学生开一次答疑会话 */
    @Insert("insert into chat_session " +
            "(session_no, user_id, course_id, scene_type, title, status, message_count, " +
            " last_message_at, create_time) " +
            "select concat('DEMO-SIM-', unix_timestamp(), '-', u.id), u.id, " +
            "       (select min(c.id) from course c join course_catalog cc on cc.id = c.catalog_id " +
            "        where cc.course_code = 'CS101' and c.is_deleted = 0), " +
            "       1 + floor(rand() * 5), '实时模拟答疑', 0, 0, now(), now() " +
            "from sys_user u " +
            "where u.user_no like 'S2024%' and u.is_deleted = 0 " +
            "order by rand() limit 1")
    int insertSimulatedSession();

    /** 随机给当天某条学习统计累加学习行为 */
    @Update("update study_stat_daily " +
            "set effective_minutes = effective_minutes + 2, " +
            "    exercise_count = exercise_count + 1, " +
            "    correct_count = correct_count + if(rand() < 0.75, 1, 0), " +
            "    update_time = now() " +
            "where id = (select id from (" +
            "  select id from study_stat_daily " +
            "  where stat_date = curdate() and is_deleted = 0 order by rand() limit 1" +
            ") t)")
    int increaseTodayStudyStat();
}
