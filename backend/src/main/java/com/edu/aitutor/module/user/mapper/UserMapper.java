package com.edu.aitutor.module.user.mapper;

import com.edu.aitutor.module.user.dto.UserUpdateDTO;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.vo.UserInfoVO.StudentProfile;
import com.edu.aitutor.module.user.vo.UserInfoVO.TeacherProfile;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface UserMapper {

    @Select("""
            select student_no, college, major, grade, class_name, enrollment_year, exam_target
            from student_profile where user_id = #{id} and is_deleted = 0
            """)
    StudentProfile studentProfile(@Param("id") Long id);

    @Select("""
            select teacher_no, college, department, title, research_direction
            from teacher_profile where user_id = #{id} and is_deleted = 0
            """)
    TeacherProfile teacherProfile(@Param("id") Long id);

    String COLUMNS = "id, user_no, password_hash, real_name, role, gender, phone, phone_verified, " +
            "email, avatar_url, status, last_login_at, last_login_ip, create_time, update_time, is_deleted";

    /**
     * 根据账号查询
     */
    @Select("select " + COLUMNS + " from sys_user where user_no = #{userNo} and is_deleted = 0")
    User selectByUserNo(@Param("userNo") String userNo);

    /**
     * 根据主键查询
     */
    @Select("select " + COLUMNS + " from sys_user where id = #{id} and is_deleted = 0")
    User selectById(@Param("id") Long id);

    /**
     * 根据手机号查询（验证码登录反查账号）
     */
    @Select("select " + COLUMNS + " from sys_user where phone = #{phone} and is_deleted = 0")
    User selectByPhone(@Param("phone") String phone);

    /**
     * 新增用户（注册 / 短信自动注册），回填主键
     */
    @Insert("insert into sys_user (user_no, password_hash, real_name, role, gender, phone, phone_verified, " +
            "email, avatar_url, status) values (#{userNo}, #{passwordHash}, #{realName}, #{role}, #{gender}, " +
            "#{phone}, #{phoneVerified}, #{email}, #{avatarUrl}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    /**
     * 更新登录时间与登录 IP
     */
    @Update("update sys_user set last_login_at = #{lastLoginAt}, last_login_ip = #{lastLoginIp} where id = #{id}")
    int updateLoginInfo(User user);

    /**
     * 模拟手机端候选账号（dev 环境 mock-users）
     */
    @Select("select id, user_no, real_name, role from sys_user where status = 1 and is_deleted = 0 order by id")
    List<User> selectMockUsers();

    /**
     * 可接收学习任务的学生（角色学生、账号正常、未删除），供教师发布页下拉选择
     */
    @Select("select id, user_no, real_name, role, status from sys_user " +
            "where role = 1 and status = 1 and is_deleted = 0 order by user_no")
    List<User> selectActiveStudents();

    /**
     * 更新个人资料 / 密码
     */
    @Update("""
            update sys_user set real_name = coalesce(#{patch.realName}, real_name),
                avatar_url = coalesce(#{patch.avatarUrl}, avatar_url),
                gender = coalesce(#{patch.gender}, gender),
                phone = coalesce(#{patch.phone}, phone),
                phone_verified = case when #{patch.phone} is null then phone_verified else 1 end,
                email = coalesce(#{patch.email}, email),
                password_hash = coalesce(#{newHash}, password_hash)
            where id = #{id} and is_deleted = 0
            """)
    int updateProfile(@Param("id") Long id, @Param("patch") UserUpdateDTO patch,
                      @Param("newHash") String newHash);

    /**
     * 管理端分页查询用户，role 取 sys_user_role 中的真实 RBAC 角色，支持按账号/姓名模糊搜索与状态过滤
     */
    @Select("<script>" +
            "select u.id, u.user_no, u.real_name, u.phone, u.email, u.status, u.create_time, ur.role_id as role " +
            "from sys_user u left join sys_user_role ur on ur.user_id = u.id " +
            "where u.is_deleted = 0 " +
            "<if test='keyword != null and keyword != \"\"'>" +
            "and (u.user_no like concat('%', #{keyword}, '%') or u.real_name like concat('%', #{keyword}, '%')) " +
            "</if>" +
            "<if test='status != null'>and u.status = #{status} </if>" +
            "order by u.id limit #{offset}, #{size}" +
            "</script>")
    List<User> selectUserPage(@Param("keyword") String keyword,
                              @Param("status") Integer status,
                              @Param("offset") int offset,
                              @Param("size") int size);

    /**
     * 分页查询总数，与 selectUserPage 的过滤条件保持一致
     */
    @Select("<script>" +
            "select count(*) from sys_user u where u.is_deleted = 0 " +
            "<if test='keyword != null and keyword != \"\"'>" +
            "and (u.user_no like concat('%', #{keyword}, '%') or u.real_name like concat('%', #{keyword}, '%')) " +
            "</if>" +
            "<if test='status != null'>and u.status = #{status} </if>" +
            "</script>")
    long countUsers(@Param("keyword") String keyword, @Param("status") Integer status);

    /**
     * 换角色时同步更新 sys_user.role 主角色冗余字段
     */
    @Update("update sys_user set role = #{roleId} where id = #{userId}")
    int updateRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    /**
     * 更新账号状态（启用/禁用），待激活状态只由激活流程写入
     */
    @Update("update sys_user set status = #{status} where id = #{id} and is_deleted = 0")
    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    /**
     * 激活落库：新密码、状态置正常、可选绑定手机号
     */
    @Update("update sys_user set password_hash = #{passwordHash}, status = #{status}, phone = #{phone}, " +
            "phone_verified = #{phoneVerified} where id = #{id} and is_deleted = 0")
    int updateActivation(@Param("id") Long id,
                         @Param("passwordHash") String passwordHash,
                         @Param("status") Integer status,
                         @Param("phone") String phone,
                         @Param("phoneVerified") Integer phoneVerified);

    /**
     * 重置密码：写回初始密码哈希，账号回到待激活，强制重新走激活
     */
    @Update("update sys_user set password_hash = #{passwordHash}, status = 2 where id = #{id} and is_deleted = 0")
    int resetToPending(@Param("id") Long id, @Param("passwordHash") String passwordHash);

    /**
     * 统计账号数量（含逻辑删除）：sys_user.uk_user_no 不区分 is_deleted，导入时按全量判重
     */
    @Select("select count(*) from sys_user where user_no = #{userNo}")
    long countByUserNoAny(@Param("userNo") String userNo);

    /**
     * 统计手机号被占用的账号数（排除指定用户，激活时校验绑定冲突）
     */
    @Select("select count(*) from sys_user where phone = #{phone} and is_deleted = 0 and id <> #{excludeId}")
    long countPhoneUsedByOther(@Param("phone") String phone, @Param("excludeId") Long excludeId);
}
