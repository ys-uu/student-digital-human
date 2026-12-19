package com.edu.aitutor.module.courseguide;

import com.edu.aitutor.module.courseguide.CourseGuideData.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 课程导学 Mapper：课程列表/详情、章节、知识点、班级归属。
 * 仅查询，不修改任何既有表数据。
 */
@Mapper
public interface CourseGuideMapper {

    /** 4.1 学生可浏览的开课记录（status=1），支持关键词与学科门类过滤 */
    @Select("""
            select c.id as courseId, c.catalog_id as catalogId, cc.course_code as courseCode,
                   cc.course_name as courseName, cc.college, cc.credit, cc.course_category as courseCategory,
                   cc.subject_type as subjectType, cc.cover_url as coverUrl, cc.intro,
                   c.academic_term as academicTerm, c.class_id as classId, ci.class_name as className,
                   c.teacher_id as teacherId, u.real_name as teacherName, c.status
            from course c
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            left join sys_user u on u.id = c.teacher_id and u.is_deleted = 0
            where c.is_deleted = 0 and c.status = 1
              and (#{keyword} = '' or locate(#{keyword}, cc.course_name) > 0 or locate(#{keyword}, cc.course_code) > 0)
              and (#{subjectType} is null or cc.subject_type = #{subjectType})
            order by cc.course_name, c.id
            limit #{offset}, #{size}
            """)
    List<CourseListItem> listCourses(@Param("keyword") String keyword,
                                     @Param("subjectType") Integer subjectType,
                                     @Param("offset") long offset,
                                     @Param("size") int size);

    @Select("""
            select count(*)
            from course c
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            where c.is_deleted = 0 and c.status = 1
              and (#{keyword} = '' or locate(#{keyword}, cc.course_name) > 0 or locate(#{keyword}, cc.course_code) > 0)
              and (#{subjectType} is null or cc.subject_type = #{subjectType})
            """)
    long countCourses(@Param("keyword") String keyword, @Param("subjectType") Integer subjectType);

    /** 4.2 课程详情 + 导学总览统计 */
    @Select("""
            select c.id as courseId, c.catalog_id as catalogId, cc.course_code as courseCode,
                   cc.course_name as courseName, cc.college, cc.credit, cc.course_category as courseCategory,
                   cc.subject_type as subjectType, cc.cover_url as coverUrl, cc.intro,
                   c.academic_term as academicTerm, c.class_id as classId, ci.class_name as className,
                   c.teacher_id as teacherId, u.real_name as teacherName, c.status,
                   (select count(*) from chapter ch where ch.course_id = c.id and ch.is_deleted = 0) as chapterCount,
                   (select count(*) from knowledge_point kp where kp.course_id = c.id and kp.is_deleted = 0) as knowledgePointCount,
                   (select count(*) from knowledge_point kp where kp.course_id = c.id and kp.is_deleted = 0 and kp.is_key = 1) as keyPointCount,
                   (select count(*) from knowledge_point kp where kp.course_id = c.id and kp.is_deleted = 0 and kp.is_exam_point = 1) as examPointCount
            from course c
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            left join sys_user u on u.id = c.teacher_id and u.is_deleted = 0
            where c.id = #{courseId} and c.is_deleted = 0 and c.status = 1
            """)
    CourseDetail findCourseDetail(@Param("courseId") long courseId);

    /** 4.4 章节扁平列表（按 sort_order / chapter_no 排序，Service 组装树） */
    @Select("""
            select id, course_id as courseId, chapter_no as chapterNo, chapter_name as chapterName,
                   parent_id as parentId, sort_order as sortOrder, suggest_minutes as suggestMinutes
            from chapter
            where course_id = #{courseId} and is_deleted = 0
            order by sort_order, chapter_no
            """)
    List<ChapterRow> listChapters(@Param("courseId") long courseId);

    /** 4.5 知识点列表，可按章节过滤 */
    @Select("""
            select id, course_id as courseId, chapter_id as chapterId, kp_code as kpCode, kp_name as kpName,
                   is_key as isKey, is_hard as isHard, is_exam_point as isExamPoint,
                   is_error_prone as isErrorProne, importance, mastery_threshold as masteryThreshold,
                   sort_order as sortOrder
            from knowledge_point
            where course_id = #{courseId} and is_deleted = 0
              and (#{chapterId} is null or chapter_id = #{chapterId})
            order by sort_order, id
            """)
    List<KnowledgePointItem> listKnowledgePoints(@Param("courseId") long courseId,
                                                 @Param("chapterId") Long chapterId);

    /** 4.6 班级归属：该课的开课班级 + 当前学生是否在班 */
    @Select("""
            select c.id as courseId, c.class_id as classId, ci.class_name as className,
                   (select count(*) from class_member cm
                    where cm.class_id = c.class_id and cm.user_id = #{userId}
                      and cm.member_type = 1 and cm.is_deleted = 0) as joined
            from course c
            left join class_info ci on ci.id = c.class_id and ci.is_deleted = 0
            where c.id = #{courseId} and c.is_deleted = 0
            """)
    CourseMembership findMembership(@Param("courseId") long courseId, @Param("userId") long userId);
}
