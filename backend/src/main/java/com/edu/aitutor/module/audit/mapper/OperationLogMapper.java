package com.edu.aitutor.module.audit.mapper;

import com.edu.aitutor.module.audit.entity.SysOperationLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface OperationLogMapper {

    /** 写入操作日志（追加型） */
    @Insert("insert into sys_operation_log (title, business_type, request_url, request_method, " +
            "trace_id, request_param, user_id, operator_account, ip, status, error_msg, cost_time, create_time) " +
            "values (#{title}, #{businessType}, #{requestUrl}, #{requestMethod}, " +
            "#{traceId}, #{requestParam}, #{userId}, #{operatorAccount}, #{ip}, #{status}, #{errorMsg}, " +
            "#{costTime}, #{createTime})")
    int insert(SysOperationLog log);

    /**
     * 分页查询：标题模糊 + 类型/traceId/操作人/结果/IP 精确 + 时间范围，按时间倒序。
     * <p>
     * 「操作人」既可传 userId（程序关联），也可传账号（人工排查）；
     * 两者同时传时取交集。用 {@code <script>} 做动态 SQL，空条件不参与拼接；
     * create_time 已建索引（见 docs/sql/v2.2_log_query_index.sql）。
     */
    @Select("""
            <script>
            select * from sys_operation_log
            <where>
              <if test="title != null">and title like concat('%', #{title}, '%')</if>
              <if test="businessType != null">and business_type = #{businessType}</if>
              <if test="traceId != null">and trace_id = #{traceId}</if>
              <if test="userId != null">and user_id = #{userId}</if>
              <if test="operatorAccount != null">and operator_account = #{operatorAccount}</if>
              <if test="status != null">and status = #{status}</if>
              <if test="ip != null">and ip = #{ip}</if>
              <if test="from != null">and create_time &gt;= #{from}</if>
              <if test="to != null">and create_time &lt;= #{to}</if>
            </where>
            order by id desc limit #{offset}, #{size}
            </script>
            """)
    List<SysOperationLog> page(@Param("title") String title,
                               @Param("businessType") Integer businessType,
                               @Param("traceId") String traceId,
                               @Param("userId") Long userId,
                               @Param("operatorAccount") String operatorAccount,
                               @Param("status") Integer status,
                               @Param("ip") String ip,
                               @Param("from") LocalDateTime from,
                               @Param("to") LocalDateTime to,
                               @Param("offset") int offset,
                               @Param("size") int size);

    @Select("""
            <script>
            select count(*) from sys_operation_log
            <where>
              <if test="title != null">and title like concat('%', #{title}, '%')</if>
              <if test="businessType != null">and business_type = #{businessType}</if>
              <if test="traceId != null">and trace_id = #{traceId}</if>
              <if test="userId != null">and user_id = #{userId}</if>
              <if test="operatorAccount != null">and operator_account = #{operatorAccount}</if>
              <if test="status != null">and status = #{status}</if>
              <if test="ip != null">and ip = #{ip}</if>
              <if test="from != null">and create_time &gt;= #{from}</if>
              <if test="to != null">and create_time &lt;= #{to}</if>
            </where>
            </script>
            """)
    long count(@Param("title") String title,
               @Param("businessType") Integer businessType,
               @Param("traceId") String traceId,
               @Param("userId") Long userId,
               @Param("operatorAccount") String operatorAccount,
               @Param("status") Integer status,
               @Param("ip") String ip,
               @Param("from") LocalDateTime from,
               @Param("to") LocalDateTime to);
}
