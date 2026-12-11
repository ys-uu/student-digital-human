package com.edu.aitutor.module.user.service.impl;

import com.alibaba.excel.EasyExcel;
import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.rbac.entity.SysRole;
import com.edu.aitutor.module.rbac.mapper.RoleMapper;
import com.edu.aitutor.module.user.dto.UserCreateDTO;
import com.edu.aitutor.module.user.dto.UserImportRow;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.mapper.UserMapper;
import com.edu.aitutor.module.user.service.UserAdminService;
import com.edu.aitutor.module.user.vo.UserImportResultVO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 管理端用户维护实现。
 * 新建/导入的账号统一 status=2（待激活），密码字段存的是初始密码哈希，
 * 用户必须通过 /auth/activate 校验初始密码后才会转为正常状态。
 */
@Slf4j
@Service
public class UserAdminServiceImpl implements UserAdminService {

    private static final int STATUS_DISABLED = 0;
    private static final int STATUS_NORMAL = 1;
    private static final int STATUS_PENDING = 2;

    private static final String ROLE_STUDENT_CODE = "student";
    private static final String ROLE_TEACHER_CODE = "teacher";

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /** 未指定初始密码时统一使用，管理员可分发给学生/教师 */
    @Value("${aitutor.activation.default-initial-password:Aitutor@123456}")
    private String defaultInitialPassword;

    @Resource
    private UserMapper userMapper;
    @Resource
    private RoleMapper roleMapper;

    @Override
    public PageResult<User> page(String keyword, Integer status, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = size <= 0 ? 10 : Math.min(size, 100);
        int offset = (pageNum - 1) * pageSize;
        long total = userMapper.countUsers(keyword, status);
        return new PageResult<>(total, userMapper.selectUserPage(keyword, status, offset, pageSize));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void create(UserCreateDTO dto) {
        String userNo = trimToNull(dto.getUserNo());
        String realName = trimToNull(dto.getRealName());
        if (userNo == null || realName == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "学号/工号和姓名不能为空");
        }
        if (userMapper.countByUserNoAny(userNo) > 0) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "账号已存在");
        }
        String phone = trimToNull(dto.getPhone());
        if (phone != null && userMapper.selectByPhone(phone) != null) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "手机号已被占用");
        }
        String initialPassword = trimToNull(dto.getInitialPassword());
        if (initialPassword == null) {
            initialPassword = defaultInitialPassword;
        }
        requirePasswordLength(initialPassword);

        User user = new User();
        user.setUserNo(userNo);
        user.setPasswordHash(passwordEncoder.encode(initialPassword));
        user.setRealName(realName);
        user.setRole(dto.getRole());
        user.setGender(0);
        user.setPhone(phone);
        user.setPhoneVerified(0);
        user.setStatus(STATUS_PENDING);
        userMapper.insert(user);

        assignDefaultRole(user.getId(), dto.getRole());
        log.info("管理员新增用户 userId={} userNo={} role={} status=待激活 operator={}",
                user.getId(), userNo, dto.getRole(), operator());
    }

    @Override
    public UserImportResultVO importUsers(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择要导入的 Excel 文件");
        }
        String filename = file.getOriginalFilename();
        String lower = filename == null ? "" : filename.toLowerCase();
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "只支持 .xlsx 或 .xls 文件");
        }

        List<UserImportRow> rows;
        try {
            rows = EasyExcel.read(file.getInputStream()).head(UserImportRow.class).sheet().doReadSync();
        } catch (IOException e) {
            log.warn("读取用户导入文件失败 filename={}", filename, e);
            throw new BusinessException(ErrorCode.PARAM_ERROR, "读取 Excel 失败，请检查文件格式");
        }

        UserImportResultVO result = new UserImportResultVO();
        result.setTotal(rows.size());
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            UserImportRow row = rows.get(i);
            String userNo = trimToNull(row.getUserNo());
            String realName = trimToNull(row.getRealName());
            if (userNo == null && realName == null) {
                // 整行空白不计入统计
                result.setTotal(result.getTotal() - 1);
                continue;
            }
            int rowNum = i + 2; // 第 1 行是表头
            try {
                importOne(row, seen);
                result.setSuccess(result.getSuccess() + 1);
            } catch (BusinessException e) {
                result.addFailure(rowNum, userNo == null ? "" : userNo, e.getMessage());
            } catch (Exception e) {
                log.warn("导入用户异常 row={} userNo={}", rowNum, userNo, e);
                result.addFailure(rowNum, userNo == null ? "" : userNo, "系统异常，请重试");
            }
        }
        log.info("管理员批量导入用户 total={} success={} failed={} operator={}",
                result.getTotal(), result.getSuccess(), result.getFailures().size(), operator());
        return result;
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (status == null || (status != STATUS_DISABLED && status != STATUS_NORMAL)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "状态只能是 0 禁用或 1 正常");
        }
        if (user.getStatus() != null && user.getStatus() == STATUS_PENDING && status == STATUS_NORMAL) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "待激活账号不能直接启用，请让用户先完成激活");
        }
        userMapper.updateStatus(id, status);
        log.info("管理员{}用户 userId={} userNo={} operator={}",
                status == STATUS_DISABLED ? "禁用" : "启用", id, user.getUserNo(), operator());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, String newPassword) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        String password = trimToNull(newPassword);
        if (password == null) {
            password = defaultInitialPassword;
        }
        requirePasswordLength(password);
        userMapper.resetToPending(id, passwordEncoder.encode(password));
        log.info("管理员重置用户密码 userId={} userNo={} 账号回到待激活 operator={}",
                id, user.getUserNo(), operator());
    }

    @Override
    public void writeTemplate(HttpServletResponse response) {
        try {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setCharacterEncoding("utf-8");
            String fileName = URLEncoder.encode("用户导入模板", StandardCharsets.UTF_8).replace("+", "%20");
            response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName + ".xlsx");

            UserImportRow example = new UserImportRow();
            example.setUserNo("20230001");
            example.setRealName("张三");
            example.setRole("学生");
            example.setPhone("13800138000");
            example.setInitialPassword(defaultInitialPassword);
            List<UserImportRow> examples = new ArrayList<>();
            examples.add(example);
            EasyExcel.write(response.getOutputStream(), UserImportRow.class)
                    .sheet("用户导入").doWrite(examples);
        } catch (IOException e) {
            log.error("下载用户导入模板失败", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模板下载失败");
        }
    }

    /** 单行导入：校验 -> 建号 -> 分配默认角色，失败抛 BusinessException 由调用方收集 */
    private void importOne(UserImportRow row, Set<String> seen) {
        String userNo = trimToNull(row.getUserNo());
        if (userNo == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "学号/工号为空");
        }
        if (userNo.length() > 32) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "学号/工号超过32位");
        }
        String realName = trimToNull(row.getRealName());
        if (realName == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "姓名为空");
        }
        if (realName.length() > 50) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "姓名超过50字");
        }
        Integer role = parseRole(row.getRole());
        if (role == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "角色只能填「学生」或「教师」");
        }
        String phone = trimToNull(row.getPhone());
        if (phone != null && !phone.matches("^1[3-9]\\d{9}$")) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "手机号格式不正确");
        }
        if (userMapper.countByUserNoAny(userNo) > 0) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "账号已存在");
        }
        if (!seen.add(userNo)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "文件内学号/工号重复");
        }
        if (phone != null && userMapper.selectByPhone(phone) != null) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "手机号已被占用");
        }
        String initialPassword = trimToNull(row.getInitialPassword());
        if (initialPassword == null) {
            initialPassword = defaultInitialPassword;
        }
        if (initialPassword.length() < 8 || initialPassword.length() > 20) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "初始密码长度需为8-20位");
        }

        User user = new User();
        user.setUserNo(userNo);
        user.setPasswordHash(passwordEncoder.encode(initialPassword));
        user.setRealName(realName);
        user.setRole(role);
        user.setGender(0);
        user.setPhone(phone);
        user.setPhoneVerified(0);
        user.setStatus(STATUS_PENDING);
        userMapper.insert(user);
        assignDefaultRole(user.getId(), role);
    }

    /** 角色文本兼容「学生/教师」与「1/2」两种填法 */
    private Integer parseRole(String text) {
        String value = trimToNull(text);
        if (value == null) {
            return null;
        }
        if ("1".equals(value) || "学生".equals(value) || "student".equalsIgnoreCase(value)) {
            return 1;
        }
        if ("2".equals(value) || "教师".equals(value) || "老师".equals(value)
                || "teacher".equalsIgnoreCase(value)) {
            return 2;
        }
        return null;
    }

    private void assignDefaultRole(Long userId, Integer role) {
        String roleCode = role != null && role == 2 ? ROLE_TEACHER_CODE : ROLE_STUDENT_CODE;
        SysRole sysRole = roleMapper.selectByCode(roleCode);
        if (sysRole == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "系统角色缺失：" + roleCode);
        }
        roleMapper.insertUserRole(userId, sysRole.getId());
    }

    private void requirePasswordLength(String password) {
        if (password.length() < 8 || password.length() > 20) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "密码长度需为8-20位");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Long operator() {
        try {
            return com.edu.aitutor.framework.security.SecurityUtils.currentUserId();
        } catch (Exception e) {
            return null;
        }
    }
}
