package com.edu.aitutor.module.user.controller;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.user.dto.ResetPasswordDTO;
import com.edu.aitutor.module.user.dto.UserCreateDTO;
import com.edu.aitutor.module.user.dto.UserStatusDTO;
import com.edu.aitutor.module.user.entity.User;
import com.edu.aitutor.module.user.service.UserAdminService;
import com.edu.aitutor.module.user.vo.UserImportResultVO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理端用户维护接口：账号由管理员新增或 Excel 批量导入产生，初始状态为待激活。
 */
@RestController
@RequestMapping("/api/v1/admin/users")
public class UserAdminController {

    @Resource
    private UserAdminService userAdminService;

    /** 用户分页列表，支持账号/姓名关键字与状态过滤 */
    @PreAuthorize("@ss.hasPerm('system:user:list')")
    @GetMapping
    public Result<PageResult<User>> page(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) Integer status,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "10") int size) {
        return Result.success(userAdminService.page(keyword, status, page, size));
    }

    /** 手动新增单个账号 */
    @OperationLog(title = "新增用户", businessType = BusinessType.INSERT, saveParam = false, requireBizLog = false)
    @PreAuthorize("@ss.hasPerm('system:user:assign')")
    @PostMapping
    public Result<Void> create(@Valid @RequestBody UserCreateDTO dto) {
        userAdminService.create(dto);
        return Result.success(null);
    }

    /** Excel 批量导入，返回逐行失败原因 */
    @OperationLog(title = "批量导入用户", businessType = BusinessType.INSERT, saveParam = false, requireBizLog = false)
    @PreAuthorize("@ss.hasPerm('system:user:assign')")
    @PostMapping("/import")
    public Result<UserImportResultVO> importUsers(@RequestParam("file") MultipartFile file) {
        return Result.success(userAdminService.importUsers(file));
    }

    /** 下载导入模板 */
    @PreAuthorize("@ss.hasPerm('system:user:list')")
    @GetMapping("/import-template")
    public void template(HttpServletResponse response) {
        userAdminService.writeTemplate(response);
    }

    /** 启用 / 禁用账号（待激活账号不能直接启用） */
    @OperationLog(title = "启用或禁用用户", businessType = BusinessType.UPDATE, saveParam = false, requireBizLog = false)
    @PreAuthorize("@ss.hasPerm('system:user:assign')")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody UserStatusDTO dto) {
        userAdminService.updateStatus(id, dto.getStatus());
        return Result.success(null);
    }

    /** 重置密码：留空重置为默认初始密码，账号回到待激活 */
    @OperationLog(title = "重置用户密码", businessType = BusinessType.UPDATE, saveParam = false, requireBizLog = false)
    @PreAuthorize("@ss.hasPerm('system:user:assign')")
    @PutMapping("/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody(required = false) ResetPasswordDTO dto) {
        userAdminService.resetPassword(id, dto == null ? null : dto.getNewPassword());
        return Result.success(null);
    }
}
