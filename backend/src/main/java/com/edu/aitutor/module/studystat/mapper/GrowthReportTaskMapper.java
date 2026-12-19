package com.edu.aitutor.module.studystat.mapper;

import com.edu.aitutor.module.studystat.entity.GrowthReportTask;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * growth_report_task 的写入与查询（v2.5 新增表，D 独占）。
 */
@Mapper
public interface GrowthReportTaskMapper {

    @Insert("""
            insert into growth_report_task
                (task_no, user_id, report_type, period_start, period_end, status)
            values
                (#{taskNo}, #{userId}, #{reportType}, #{periodStart}, #{periodEnd}, #{status})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(GrowthReportTask task);

    /** 推进任务状态：成功带 report_id，失败带 error_msg */
    @Update("""
            update growth_report_task
            set status = #{status},
                report_id = #{reportId},
                error_msg = #{errorMsg}
            where task_no = #{taskNo}
            """)
    int updateStatus(@Param("taskNo") String taskNo,
                     @Param("status") Integer status,
                     @Param("reportId") Long reportId,
                     @Param("errorMsg") String errorMsg);

    /** 按任务编号查询并校验归属（学生只能查自己的生成进度） */
    @Select("""
            select id, task_no, user_id, report_type, period_start, period_end,
                   status, report_id, error_msg, create_time, update_time
            from growth_report_task
            where task_no = #{taskNo} and user_id = #{userId}
            """)
    GrowthReportTask selectByTaskNo(@Param("taskNo") String taskNo, @Param("userId") Long userId);
}
