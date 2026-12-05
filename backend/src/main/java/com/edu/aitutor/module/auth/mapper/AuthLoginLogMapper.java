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
            "device_id, ip, user_agent) values (#{userId}, #{account}, #{loginType}, #{loginResult}, " +
            "#{failReason}, #{deviceId}, #{ip}, #{userAgent})")
    int insert(AuthLoginLog log);

    /** 分页查询：账号模糊 + 登录结果精确，按时间倒序 */
    @Select("select * from auth_login_log " +
            "where (#{account} is null or account like concat('%', #{account}, '%')) " +
            "and (#{loginResult} is null or login_result = #{loginResult}) " +
            "order by id desc limit #{offset}, #{size}")
    List<AuthLoginLog> page(@Param("account") String account,
                            @Param("loginResult") Integer loginResult,
                            @Param("offset") int offset,
                            @Param("size") int size);

    @Select("select count(*) from auth_login_log " +
            "where (#{account} is null or account like concat('%', #{account}, '%')) " +
            "and (#{loginResult} is null or login_result = #{loginResult})")
    long count(@Param("account") String account,
               @Param("loginResult") Integer loginResult);
}
