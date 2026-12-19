package com.edu.aitutor.module.user.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.user.dto.UserCreateDTO;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.vo.UserImportResultVO;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理端用户维护：新增、Excel 批量导入、启停、重置密码、模板下载。
 * 新建账号一律为「待激活」，不在此处设置可登录密码。
 */
public interface UserAdminService {

    PageResult<User> page(String keyword, Integer status, int page, int size);

    void create(UserCreateDTO dto);

    UserImportResultVO importUsers(MultipartFile file);

    void updateStatus(Long id, Integer status);

    void resetPassword(Long id, String newPassword);

    void writeTemplate(HttpServletResponse response);
}
