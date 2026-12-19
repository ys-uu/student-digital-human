package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.model.QuestionBankScope;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SharedQuestionMapper {
    String CATEGORY_KEY = """
            case when author.id is not null then concat('teacher:', author.id)
                 when x.id is not null then concat('custom:', x.id) else concat('course:', cc.id) end
            """;
    String CATEGORY_LABEL = """
            case when author.id is null then coalesce(cc.course_name, x.course_name)
                 when author.real_name like '%老师' then author.real_name else concat(author.real_name, '老师') end
            """;
    String SOURCE = """
            from question q
            left join course c on c.id = q.course_id
            left join course_catalog cc on cc.id = c.catalog_id
            left join teacher_custom_course x on x.id = q.custom_course_id
            left join sys_user author on author.id = q.author_teacher_id
            """;
    String AVAILABLE = """
            where q.shared_origin_id is null and q.status = 1 and q.is_deleted = 0
              and (q.question_type not in (1, 2)
                or (json_type(q.options) in ('OBJECT', 'ARRAY') and json_length(q.options) >= 2))
            """;
    String FILTERS = """
            and (#{category} is null or
            """ + CATEGORY_KEY + """
                 = #{category})
            and (#{type} is null or q.question_type = #{type})
            and (#{keyword} is null or instr(q.content, #{keyword}) > 0)
            """;

    @Select("select distinct " + CATEGORY_KEY + " as category_key, " + CATEGORY_LABEL + " as label "
            + SOURCE + AVAILABLE + " order by label, category_key")
    List<Category> categories();

    @Select("select count(*) " + SOURCE + AVAILABLE + FILTERS)
    long count(@Param("category") String category, @Param("type") Integer type, @Param("keyword") String keyword);

    @Select("""
            select q.id, q.question_type, q.difficulty, q.content, q.options, q.answer, q.analysis,
            """ + CATEGORY_KEY + " as category_key, " + CATEGORY_LABEL + """
            as category_label, ((q.course_id <=> #{scope.courseId} and q.custom_course_id <=> #{scope.customCourseId})
                                 or copied.id is not null) as in_course
            """ + SOURCE + """
            left join question copied on (copied.course_id = #{scope.courseId} or copied.custom_course_id = #{scope.customCourseId})
                                      and copied.shared_origin_id = q.id
                                      and copied.status = 1 and copied.is_deleted = 0
            """ + AVAILABLE + FILTERS + " order by q.id desc limit #{limit} offset #{offset}")
    List<Row> list(@Param("scope") QuestionBankScope scope, @Param("category") String category, @Param("type") Integer type,
                   @Param("keyword") String keyword, @Param("limit") int limit, @Param("offset") long offset);

    @Select("""
            <script>
            select count(*)
            """ + SOURCE + AVAILABLE + """
            and q.id in <foreach item="id" collection="ids" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    long available(@Param("ids") List<Long> ids);

    @Select("""
            select count(*) from question
            where (course_id = #{scope.courseId} or custom_course_id = #{scope.customCourseId})
              and status = 1 and is_deleted = 0
              and (id = #{originId} or shared_origin_id = #{originId})
            """)
    int inCourse(@Param("scope") QuestionBankScope scope, @Param("originId") long originId);

    @Insert("""
            insert into question (course_id, custom_course_id, question_type, difficulty, content, options, answer, analysis,
                                  source_type, source_desc, estimated_minutes, shared_origin_id)
            select #{scope.courseId}, #{scope.customCourseId}, q.question_type, q.difficulty, q.content, q.options, q.answer, q.analysis,
                   q.source_type, q.source_desc, q.estimated_minutes, q.id
            """ + SOURCE + AVAILABLE + """
            and q.id = #{originId}
              and not (q.course_id <=> #{scope.courseId} and q.custom_course_id <=> #{scope.customCourseId})
            on duplicate key update is_deleted = 0, status = 1
            """)
    int copy(@Param("scope") QuestionBankScope scope, @Param("originId") long originId);

    record Category(String categoryKey, String label) {}

    record Row(long id, int questionType, int difficulty, String content, String options, String answer,
               String analysis, String categoryKey, String categoryLabel, boolean inCourse) {}
}
