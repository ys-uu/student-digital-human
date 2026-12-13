package com.edu.aitutor.module.studystat.mapper;

import com.edu.aitutor.module.studystat.entity.GrowthReport;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * growth_report 的写入与查询（D 独占写权）。
 */
@Mapper
public interface GrowthReportMapper {

    /**
     * 按唯一键 uk_user_period upsert：同一学生同一周期重复生成时更新同一行，
     * 不产生第二份报告（《学情统计口径基线(成员D)》第 1.4 节）。
     */
    @Insert("""
            insert into growth_report
                (user_id, report_type, period_start, period_end, total_minutes,
                 radar_data, weak_subjects, trend_data, diagnosis, suggestions, generate_type)
            values
                (#{userId}, #{reportType}, #{periodStart}, #{periodEnd}, #{totalMinutes},
                 #{radarData}, #{weakSubjects}, #{trendData}, #{diagnosis}, #{suggestions}, #{generateType})
            on duplicate key update
                period_end    = values(period_end),
                total_minutes = values(total_minutes),
                radar_data    = values(radar_data),
                weak_subjects = values(weak_subjects),
                trend_data    = values(trend_data),
                diagnosis     = values(diagnosis),
                suggestions   = values(suggestions),
                generate_type = values(generate_type),
                is_deleted    = 0,
                update_time   = current_timestamp
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int upsert(GrowthReport report);

    /** 按唯一键取报告（生成前查重 + 详情权限校验共用） */
    @Select("""
            select id, user_id, report_type, period_start, period_end, total_minutes,
                   radar_data, weak_subjects, trend_data, diagnosis, suggestions, generate_type,
                   create_time, update_time
            from growth_report
            where user_id = #{userId} and report_type = #{reportType}
              and period_start = #{periodStart} and is_deleted = 0
            """)
    GrowthReport selectByPeriod(@Param("userId") Long userId,
                                @Param("reportType") Integer reportType,
                                @Param("periodStart") LocalDate periodStart);

    /** 取单份报告并校验归属（学生只能看自己的报告） */
    @Select("""
            select id, user_id, report_type, period_start, period_end, total_minutes,
                   radar_data, weak_subjects, trend_data, diagnosis, suggestions, generate_type,
                   create_time, update_time
            from growth_report
            where id = #{id} and user_id = #{userId} and is_deleted = 0
            """)
    GrowthReport selectById(@Param("id") Long id, @Param("userId") Long userId);

    /** 学生报告列表，reportType 为空时查全部，按周期倒序 */
    @Select("""
            <script>
            select id, user_id, report_type, period_start, period_end, total_minutes,
                   radar_data, weak_subjects, trend_data, diagnosis, suggestions, generate_type,
                   create_time, update_time
            from growth_report
            where user_id = #{userId} and is_deleted = 0
              <if test="reportType != null"> and report_type = #{reportType} </if>
            order by period_start desc, id desc
            </script>
            """)
    List<GrowthReport> selectList(@Param("userId") Long userId,
                                  @Param("reportType") Integer reportType);

    /** 课程展示名（course.id → course_catalog.course_name），报告薄弱学科分组用 */
    @Select("""
            <script>
            select c.id as course_id, cc.course_name
            from course c
            join course_catalog cc on cc.id = c.catalog_id and cc.is_deleted = 0
            where c.is_deleted = 0
              and c.id in
              <foreach collection="courseIds" item="cid" open="(" separator="," close=")">#{cid}</foreach>
            </script>
            """)
    List<com.edu.aitutor.module.studystat.mapper.model.CourseNameRow> selectCourseNames(
            @Param("courseIds") java.util.List<Long> courseIds);
}
