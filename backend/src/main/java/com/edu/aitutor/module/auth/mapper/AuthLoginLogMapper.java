package com.edu.aitutor.module.auth.mapper;

import com.edu.aitutor.module.auth.entity.AuthLoginLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AuthLoginLogMapper {

    /**
     * 写入登录审计日志（追加型）
     */
    @Insert("insert into auth_login_log (user_id, account, login_type, login_result, fail_reason, " +
            "device_id, ip, user_agent, trace_id) values (#{userId}, #{account}, #{loginType}, #{loginResult}, " +
            "#{failReason}, #{deviceId}, #{ip}, #{userAgent}, #{traceId})")
    int insert(AuthLoginLog log);

    /** 分页查询：账号模糊 + 结果/traceId/IP 精确 + 时间范围，按时间倒序 */
    @Select("""
            <script>
            select * from auth_login_log
            <where>
              <if test="account != null">and account like concat('%', #{account}, '%')</if>
              <if test="loginResult != null">and login_result = #{loginResult}</if>
              <if test="traceId != null">and trace_id = #{traceId}</if>
              <if test="ip != null">and ip = #{ip}</if>
              <if test="from != null">and create_time &gt;= #{from}</if>
              <if test="to != null">and create_time &lt;= #{to}</if>
            </where>
            order by id desc limit #{offset}, #{size}
            </script>
            """)
    List<AuthLoginLog> page(@Param("account") String account,
                            @Param("loginResult") Integer loginResult,
                            @Param("traceId") String traceId,
                            @Param("ip") String ip,
                            @Param("from") LocalDateTime from,
                            @Param("to") LocalDateTime to,
                            @Param("offset") int offset,
                            @Param("size") int size);

    @Select("""
            <script>
            select count(*) from auth_login_log
            <where>
              <if test="account != null">and account like concat('%', #{account}, '%')</if>
              <if test="loginResult != null">and login_result = #{loginResult}</if>
              <if test="traceId != null">and trace_id = #{traceId}</if>
              <if test="ip != null">and ip = #{ip}</if>
              <if test="from != null">and create_time &gt;= #{from}</if>
              <if test="to != null">and create_time &lt;= #{to}</if>
            </where>
            </script>
            """)
    long count(@Param("account") String account,
               @Param("loginResult") Integer loginResult,
               @Param("traceId") String traceId,
               @Param("ip") String ip,
               @Param("from") LocalDateTime from,
               @Param("to") LocalDateTime to);
}
