package com.edu.aitutor.module.system.mapper;

import com.edu.aitutor.module.system.entity.SysOperationLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface OperationLogMapper {

    /** 写入操作日志（追加型） */
    @Insert("insert into sys_operation_log (title, business_type, request_url, request_method, " +
            "trace_id, request_param, user_id, ip, status, error_msg, cost_time, create_time) " +
            "values (#{title}, #{businessType}, #{requestUrl}, #{requestMethod}, " +
            "#{traceId}, #{requestParam}, #{userId}, #{ip}, #{status}, #{errorMsg}, #{costTime}, #{createTime})")
    int insert(SysOperationLog log);

    /** 分页查询：标题模糊 + 业务类型精确 + traceId 精确，按时间倒序 */
    @Select("select * from sys_operation_log " +
            "where (#{title} is null or title like concat('%', #{title}, '%')) " +
            "and (#{businessType} is null or business_type = #{businessType}) " +
            "and (#{traceId} is null or trace_id = #{traceId}) " +
            "order by id desc limit #{offset}, #{size}")
    List<SysOperationLog> page(@Param("title") String title,
                               @Param("businessType") Integer businessType,
                               @Param("traceId") String traceId,
                               @Param("offset") int offset,
                               @Param("size") int size);

    @Select("select count(*) from sys_operation_log " +
            "where (#{title} is null or title like concat('%', #{title}, '%')) " +
            "and (#{businessType} is null or business_type = #{businessType}) " +
            "and (#{traceId} is null or trace_id = #{traceId})")
    long count(@Param("title") String title,
               @Param("businessType") Integer businessType,
               @Param("traceId") String traceId);
}
