package com.edu.aitutor.common;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 全局异常处理：保证所有接口响应结构统一为 Result。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：按携带的错误码返回 */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        log.warn("业务异常 code={} msg={}", e.getCode(), e.getMessage());
        return Result.error(e.getCode(), e.getMessage());
    }

    /** 方法级鉴权拒绝：@PreAuthorize 抛出，统一返回 1004 */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e, HttpServletResponse response) {
        log.warn("权限不足: {}", e.getMessage());
        response.setStatus(HttpStatus.FORBIDDEN.value());
        return Result.error(ErrorCode.NO_PERMISSION, "权限不足，禁止访问");
    }

    /** 认证异常兜底：凭证失效等，统一返回 1002 */
    @ExceptionHandler(AuthenticationException.class)
    public Result<Void> handleAuthentication(AuthenticationException e, HttpServletResponse response) {
        log.warn("认证失败: {}", e.getMessage());
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        return Result.error(ErrorCode.TOKEN_INVALID, "未登录或登录已过期，请重新登录");
    }

    /** @RequestBody 校验失败 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {
        String msg = firstError(e);
        return Result.error(ErrorCode.PARAM_ERROR, msg);
    }

    /** 表单 / 参数校验失败 */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        return Result.error(ErrorCode.PARAM_ERROR, firstError(e));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraint(ConstraintViolationException e) {
        return Result.error(ErrorCode.PARAM_ERROR, e.getMessage());
    }

    /** 参数缺失 / 类型不匹配 / 请求体解析失败：属于调用方参数问题，不应报成系统异常 */
    @ExceptionHandler({MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            HandlerMethodValidationException.class})
    public Result<Void> handleBadRequest(Exception e) {
        log.warn("请求参数不合法: {}", e.getMessage());
        return Result.error(ErrorCode.PARAM_ERROR, "请求参数缺失或格式不正确，请检查后重试");
    }

    /**
     * 数据库完整性约束异常：外键引用不存在、唯一键冲突等多由调用方数据引起，
     * 归为参数错误并记 WARN，避免把用户输入问题误报成系统级 ERROR。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public Result<Void> handleDataIntegrity(DataIntegrityViolationException e) {
        String detail = e.getMostSpecificCause().getMessage();
        String message = "提交的数据不符合约束，请检查后重试";
        if (detail != null && detail.contains("foreign key constraint fails")) {
            message = "关联的记录不存在或已被删除，请检查后重试";
        } else if (detail != null && detail.contains("Duplicate entry")) {
            message = "数据已存在，请勿重复提交";
        }
        log.warn("数据完整性异常: {}", detail);
        return Result.error(ErrorCode.PARAM_ERROR, message);
    }

    /** 兜底：未预期异常 */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常", e);
        return Result.error(ErrorCode.SYSTEM_ERROR, "系统繁忙，请稍后再试");
    }

    private String firstError(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        return fieldError == null ? "参数校验失败" : fieldError.getDefaultMessage();
    }
}
