package com.edu.aitutor.module.auth.mapper;

import com.edu.aitutor.module.auth.entity.AuthLoginLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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

    /** 分页查询：账号模糊 + 登录结果精确 + traceId 精确，按时间倒序 */
    @Select("select * from auth_login_log " +
            "where (#{account} is null or account like concat('%', #{account}, '%')) " +
            "and (#{loginResult} is null or login_result = #{loginResult}) " +
            "and (#{traceId} is null or trace_id = #{traceId}) " +
            "order by id desc limit #{offset}, #{size}")
    List<AuthLoginLog> page(@Param("account") String account,
                            @Param("loginResult") Integer loginResult,
                            @Param("traceId") String traceId,
                            @Param("offset") int offset,
                            @Param("size") int size);

    @Select("select count(*) from auth_login_log " +
            "where (#{account} is null or account like concat('%', #{account}, '%')) " +
            "and (#{loginResult} is null or login_result = #{loginResult}) " +
            "and (#{traceId} is null or trace_id = #{traceId})")
    long count(@Param("account") String account,
               @Param("loginResult") Integer loginResult,
               @Param("traceId") String traceId);
}
