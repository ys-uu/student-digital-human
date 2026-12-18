package com.edu.aitutor.module.mycourse;

import com.edu.aitutor.module.mycourse.MyCourseData.ChapterStat;
import com.edu.aitutor.module.mycourse.MyCourseData.CourseCard;
import com.edu.aitutor.module.mycourse.MyCourseData.HomeworkBrief;
import com.edu.aitutor.module.mycourse.MyCourseData.PlanBrief;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 我的课程只读查询。
 *
 * <p>record 采用位置映射，SELECT 的列顺序必须与 record 组件顺序完全一致。</p>
 */
@Mapper
public interface MyCourseMapper {

    /** 学生已加入班级对应的开课课程 + 课程内学习数据；courseId 为空时返回全部 */
    @Select("""
            select c.id as courseId, cc.course_name as courseName, cc.course_code as courseCode,
                   ci.class_name as className, c.class_id as classId, u.real_name as teacherName,
                   c.academic_term as academicTerm, cc.credit, cc.subject_type as subjectType,
                   (select count(*) from chapter ch where ch.course_id = c.id and ch.is_deleted = 0) as chapterCount,
                   (select count(*) from knowledge_point kp where kp.course_id = c.id and kp.is_deleted = 0) as knowledgePointCount,
                   (select coalesce(sum(s.effective_minutes), 0) from study_stat_daily s
                     where s.user_id = #{userId} and s.course_id = c.id and s.is_deleted = 0) as studyMinutes,
                   (select round(avg(km.mastery_score)) from knowledge_mastery km
                     where km.user_id = #{userId} and km.course_id = c.id and km.is_deleted = 0) as masteryRate,
                   (select count(*) from study_plan sp
                     where sp.user_id = #{userId} and sp.course_id = c.id and sp.is_deleted = 0) as planCount,
                   (select coalesce(sum(sp.item_count), 0) from study_plan sp
                     where sp.user_id = #{userId} and sp.course_id = c.id and sp.is_deleted = 0) as planItemCount,
                   (select coalesce(sum(sp.finished_count), 0) from study_plan sp
                     where sp.user_id = #{userId} and sp.course_id = c.id and sp.is_deleted = 0) as planFinishedCount,
                   (select count(*) from review_reminder rr
                      join study_plan sp on sp.id = rr.plan_id and sp.is_deleted = 0
                     where rr.user_id = #{userId} and rr.is_deleted = 0 and sp.course_id = c.id
                       and rr.status = 0 and rr.remind_at < curdate() + interval 1 day) as pendingTaskCount,
                   (select count(*) from review_reminder rr
                      join study_plan sp on sp.id = rr.plan_id and sp.is_deleted = 0
                     where rr.user_id = #{userId} and rr.is_deleted = 0 and sp.course_id = c.id
                       and rr.status = 0 and rr.remind_at < curdate()) as overdueTaskCount,
                   (select count(*) from homework h
                     where h.course_id = c.id and h.is_deleted = 0 and h.status = 1) as homeworkCount,
                   (select count(*) from homework h
                      join homework_submission hs on hs.homework_id = h.id
                           and hs.user_id = #{userId} and hs.is_deleted = 0
                     where h.course_id = c.id and h.is_deleted = 0 and h.status = 1
                       and hs.submit_status in (1, 2)) as homeworkDoneCount
            from course c
            join class_member cm on cm.class_id = c.class_id and cm.user_id = #{userId}
                 and cm.member_type = 1 and cm.is_deleted = 0
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            left join sys_user u on u.id = c.teacher_id and u.is_deleted = 0
            where c.is_deleted = 0 and c.status = 1
              and (#{courseId} is null or c.id = #{courseId})
            order by c.id
            """)
    List<CourseCard> myCourses(@Param("userId") long userId, @Param("courseId") Long courseId);

    /** 是否已加入该课的开班班级 */
    @Select("""
            select count(*)
            from course c
            join class_member cm on cm.class_id = c.class_id and cm.user_id = #{userId}
                 and cm.member_type = 1 and cm.is_deleted = 0
            where c.id = #{courseId} and c.is_deleted = 0 and c.status = 1
            """)
    int enrolled(@Param("userId") long userId, @Param("courseId") long courseId);

    /** 章节维度知识点数与该学生的掌握度 */
    @Select("""
            select ch.id as chapterId, ch.chapter_name as chapterName,
                   (select count(*) from knowledge_point kp
                     where kp.chapter_id = ch.id and kp.is_deleted = 0) as knowledgePointCount,
                   (select round(avg(km.mastery_score)) from knowledge_mastery km
                      join knowledge_point kp2 on kp2.id = km.kp_id and kp2.is_deleted = 0
                     where km.user_id = #{userId} and km.is_deleted = 0
                       and kp2.chapter_id = ch.id) as masteryRate
            from chapter ch
            where ch.course_id = #{courseId} and ch.is_deleted = 0
            order by ch.sort_order, ch.chapter_no, ch.id
            """)
    List<ChapterStat> chapterStats(@Param("userId") long userId, @Param("courseId") long courseId);

    /** 该课程下学生的学情计划 */
    @Select("""
            select id as planId, plan_type as planType, title, item_count as itemCount,
                   finished_count as finishedCount, progress, status
            from study_plan
            where user_id = #{userId} and course_id = #{courseId} and is_deleted = 0
            order by create_time desc, id desc
            limit 20
            """)
    List<PlanBrief> plans(@Param("userId") long userId, @Param("courseId") long courseId);

    /** 该课程作业与本人提交状态 */
    @Select("""
            select h.id as homeworkId, h.title, h.deadline,
                   coalesce(hs.submit_status, 0) as submitStatus, hs.total_score as totalScore
            from homework h
            left join homework_submission hs on hs.homework_id = h.id
                 and hs.user_id = #{userId} and hs.is_deleted = 0
            where h.course_id = #{courseId} and h.is_deleted = 0 and h.status = 1
            order by h.deadline desc, h.id desc
            limit 20
            """)
    List<HomeworkBrief> homework(@Param("userId") long userId, @Param("courseId") long courseId);

    /** 近 7 天该课程的有效学习时长（分钟） */
    @Select("""
            select coalesce(sum(effective_minutes), 0)
            from study_stat_daily
            where user_id = #{userId} and course_id = #{courseId} and is_deleted = 0
              and stat_date >= curdate() - interval 6 day
            """)
    int weekMinutes(@Param("userId") long userId, @Param("courseId") long courseId);

    /** 该课程的记忆保持率（复习完成度均值，无记录返回 null） */
    @Select("""
            select round(avg(review_completion))
            from knowledge_mastery
            where user_id = #{userId} and course_id = #{courseId} and is_deleted = 0
            """)
    Integer retention(@Param("userId") long userId, @Param("courseId") long courseId);
}
