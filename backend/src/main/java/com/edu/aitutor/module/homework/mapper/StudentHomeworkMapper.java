package com.edu.aitutor.module.homework.mapper;

import com.edu.aitutor.module.homework.dto.HomeworkListQuery;
import com.edu.aitutor.module.homework.vo.HomeworkListItemVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface StudentHomeworkMapper {

    String VISIBLE_HOMEWORK = """
            where h.is_deleted = 0
              and h.status in (1, 2)
              and h.publish_at &lt;= #{now}
              and exists (
                  select 1 from class_member cm
                  join class_info ci on ci.id = cm.class_id and ci.is_deleted = 0 and ci.status = 1
                  where cm.class_id = coalesce(h.class_id, c.class_id)
                    and cm.user_id = #{studentId}
                    and cm.member_type = 1
                    and cm.is_deleted = 0
              )
            <if test="query.courseId != null">
              and h.course_id = #{query.courseId}
            </if>
            <if test="query.homeworkType != null">
              and h.homework_type = #{query.homeworkType}
            </if>
            <choose>
              <when test="query.status == 1">
                and h.status = 1 and h.deadline &gt; #{now}
              </when>
              <when test="query.status == 2">
                and (h.status = 2 or h.deadline &lt;= #{now})
              </when>
            </choose>
            """;

    String HOMEWORK_COURSE = """
            from homework h
            join course c on c.id = h.course_id and c.is_deleted = 0
            """;

    @Select("<script>select count(*) " + HOMEWORK_COURSE + VISIBLE_HOMEWORK + "</script>")
    long countVisible(@Param("studentId") long studentId,
                      @Param("query") HomeworkListQuery query,
                      @Param("now") LocalDateTime now);

    @Select("""
            <script>
            select h.id as homework_id, h.course_id,
                   cc.course_name, h.title, h.homework_type, h.publish_at, h.deadline,
                   h.estimated_minutes, h.allow_late,
                   case when h.status = 2 or h.deadline &lt;= #{now} then 2 else 1 end as status,
                   (select count(*) from homework_question hq
                    join question q on q.id = hq.question_id and q.is_deleted = 0
                    where hq.homework_id = h.id and hq.is_deleted = 0) as question_count,
                   coalesce(s.submit_status, 0) as submission_status,
                   case when s.submit_status in (2, 3) then s.total_score end as total_score
            """ + HOMEWORK_COURSE + """
            join course_catalog cc on cc.id = c.catalog_id
            left join homework_submission s on s.homework_id = h.id
                 and s.user_id = #{studentId} and s.is_deleted = 0
            """ + VISIBLE_HOMEWORK + """
            order by h.deadline asc, h.id desc
            limit #{limit} offset #{offset}
            </script>
            """)
    List<HomeworkListItemVO> findVisible(@Param("studentId") long studentId,
                                        @Param("query") HomeworkListQuery query,
                                        @Param("now") LocalDateTime now,
                                        @Param("limit") int limit,
                                        @Param("offset") long offset);
}
