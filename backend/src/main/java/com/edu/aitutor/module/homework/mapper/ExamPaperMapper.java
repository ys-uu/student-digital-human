package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.dto.ExamPaperQuery;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Course;
import com.edu.aitutor.module.homework.vo.ExamPaperViews.Summary;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface ExamPaperMapper {
    String VISIBLE_COURSES = """
            join course_catalog cc on cc.id = c.catalog_id and cc.status = 1 and cc.is_deleted = 0
            join class_info ci on ci.id = c.class_id and ci.status = 1 and ci.is_deleted = 0
            where c.status = 1 and c.is_deleted = 0
              and exists (
                  select 1 from class_member cm
                  where cm.class_id = ci.id and cm.user_id = #{studentId}
                    and cm.member_type = 1 and cm.is_deleted = 0
              )
            """;

    String VISIBLE_PAPERS = """
            from course c
            join exam_paper p on p.course_id = c.id and p.status = 1 and p.is_deleted = 0
            """ + VISIBLE_COURSES;

    String SUMMARY_COLUMNS = """
            cast(p.id as char) as id, cast(c.id as char) as course_id, cc.course_name, p.paper_name,
            p.paper_type, p.year, p.source_desc, p.total_score, p.duration_minutes
            """;

    String FILTERS = """
            and (#{query.courseId} is null or p.course_id = #{query.courseId})
            and (#{query.paperType} is null or p.paper_type = #{query.paperType})
            and (#{query.year} is null or p.year = #{query.year})
            """;

    @Select("select count(*) " + VISIBLE_PAPERS + FILTERS)
    long count(@Param("studentId") long studentId, @Param("query") ExamPaperQuery query);

    @Select("select " + SUMMARY_COLUMNS + VISIBLE_PAPERS + FILTERS + """
            order by p.year desc, p.id desc limit #{size} offset #{offset}
            """)
    List<Summary> list(@Param("studentId") long studentId, @Param("query") ExamPaperQuery query,
                       @Param("size") int size, @Param("offset") long offset);

    @Select("""
            select cast(c.id as char) as course_id, cc.course_name, ci.class_name, c.academic_term
            from course c
            """ + VISIBLE_COURSES + " order by cc.course_name, ci.class_name, c.id")
    List<Course> courses(long studentId);

    @Select("select " + SUMMARY_COLUMNS + ", p.analysis_url " + VISIBLE_PAPERS + " and p.id = #{paperId}")
    DetailRow detail(@Param("studentId") long studentId, @Param("paperId") long paperId);

    @Select("""
            select cast(q.id as char) as question_id, item.paper_order as sort_order, q.question_type,
                   q.content, q.options, q.answer, q.analysis, cast(kp.id as char) as kp_id, kp.kp_name
            from exam_paper p
            join json_table(coalesce(p.question_ids, json_array()), '$[*]' columns (
                paper_order for ordinality,
                question_id bigint unsigned path '$' null on empty null on error
            )) as item on true
            join question q on q.id = item.question_id and q.course_id = p.course_id
                           and q.status = 1 and q.is_deleted = 0
            left join knowledge_point kp on kp.id = q.kp_id and kp.course_id = q.course_id and kp.is_deleted = 0
            where p.id = #{paperId}
            order by item.paper_order
            """)
    List<QuestionRow> questions(long paperId);

    record DetailRow(String id, String courseId, String courseName, String paperName, int paperType, Integer year,
                     String sourceDesc, BigDecimal totalScore, int durationMinutes, String analysisUrl) {
    }

    record QuestionRow(String questionId, int sortOrder, int questionType, String content, String options,
                       String answer, String analysis, String kpId, String kpName) {
    }
}
