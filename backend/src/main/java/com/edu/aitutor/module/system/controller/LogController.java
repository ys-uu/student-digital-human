package com.edu.aitutor.module.system.controller;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.common.Result;
import com.edu.aitutor.module.auth.entity.AuthLoginLog;
import com.edu.aitutor.module.auth.mapper.AuthLoginLogMapper;
import com.edu.aitutor.module.system.entity.SysOperationLog;
import com.edu.aitutor.module.system.service.OperationLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedList;
import java.util.List;

/**
 * 日志统一查询接口：登录日志、操作日志（MySQL 分页）与异常日志（文件尾部读取）。
 * 全部接口仅对持有 system:log:list 权限的用户开放。
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/logs")
public class LogController {

    @Resource
    private AuthLoginLogMapper authLoginLogMapper;
    @Resource
    private OperationLogService operationLogService;

    @Value("${logging.file.path:./logs}")
    private String logPath;

    /** 登录日志分页 */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/login")
    public Result<PageResult<AuthLoginLog>> pageLogin(
            @RequestParam(required = false) String account,
            @RequestParam(required = false) Integer loginResult,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int offset = (safePage - 1) * safeSize;
        String kw = blankToNull(account);
        List<AuthLoginLog> list = authLoginLogMapper.page(kw, loginResult, offset, safeSize);
        long total = authLoginLogMapper.count(kw, loginResult);
        return Result.success(new PageResult<>(total, list));
    }

    /** 操作日志分页 */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/operation")
    public Result<PageResult<SysOperationLog>> pageOperation(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Integer businessType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.success(operationLogService.page(blankToNull(title), businessType, page, size));
    }

    /**
     * 异常日志：流式读取 error 文件，只返回最后 N 行，支持关键字过滤。
     * 文件名固定、行数封顶，并校验归一化路径，防止路径穿越。
     */
    @PreAuthorize("@ss.hasPerm('system:log:list')")
    @GetMapping("/errors")
    public Result<List<String>> errorLines(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "500") int limit) {
        int safeLimit = Math.min(Math.max(1, limit), 1000);

        Path base = Path.of(logPath).toAbsolutePath().normalize();
        Path file = base.resolve("aitutor-error.log").normalize();
        if (!file.startsWith(base)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "非法日志路径");
        }
        if (!Files.exists(file)) {
            return Result.success(List.of());
        }

        String kw = blankToNull(keyword);
        List<String> tail = new LinkedList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (kw == null || line.contains(kw)) {
                    tail.add(line);
                    if (tail.size() > safeLimit) {
                        tail.remove(0);
                    }
                }
            }
        } catch (IOException e) {
            log.error("读取异常日志文件失败", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "读取日志文件失败");
        }
        return Result.success(tail);
    }

    private String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }
}
