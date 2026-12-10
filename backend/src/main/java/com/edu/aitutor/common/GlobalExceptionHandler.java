package com.edu.aitutor.common;

import com.edu.aitutor.framework.log.OperationContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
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

import java.sql.SQLTransientConnectionException;
import java.util.Set;

/**
 * 全局异常处理：保证所有接口响应结构统一为 Result，并按《异常处理与日志分级工作卡片》
 * 把异常翻译成「谁的问题 + 什么级别 + 带不带堆栈」。
 *
 * <p>三条硬约定（组员改动前务必先读）：
 *
 * <ol>
 *   <li>业务可预期错误（参数不对、状态不允许、数据撞车）→ WARN，<b>不打堆栈</b>，返回 1001/业务码；</li>
 *   <li>环境坏了或代码有 bug（连不上库、表不存在、NPE）→ ERROR，<b>必须带堆栈</b>，返回 9999；</li>
 *   <li>同一个异常只打一次：Service 不要先 {@code log.warn} 再抛，交给这里统一记录。</li>
 * </ol>
 *
 * <p>日志里统一带 {@code operation/uri/method}，失败时能直接看出是哪个操作、哪个接口；
 * 操作名由 {@code OperationLogAspect} 通过 {@link OperationContext} 写入。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：按携带的错误码返回，WARN 但不打堆栈（这是预期内结果，不是故障） */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e, HttpServletRequest request) {
        log.warn("业务异常 operation={} uri={} method={} code={} msg={}",
                operationOf(request), uriOf(request), methodOf(request), e.getCode(), e.getMessage());
        return Result.error(e.getCode(), e.getMessage());
    }

    /** 方法级鉴权拒绝：@PreAuthorize 抛出，统一返回 1004 */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(AccessDeniedException e, HttpServletResponse response,
                                           HttpServletRequest request) {
        log.warn("权限不足 operation={} uri={} method={} msg={}",
                operationOf(request), uriOf(request), methodOf(request), e.getMessage());
        response.setStatus(HttpStatus.FORBIDDEN.value());
        return Result.error(ErrorCode.NO_PERMISSION, "权限不足，禁止访问");
    }

    /** 认证异常兜底：凭证失效等，统一返回 1002 */
    @ExceptionHandler(AuthenticationException.class)
    public Result<Void> handleAuthentication(AuthenticationException e, HttpServletResponse response,
                                             HttpServletRequest request) {
        log.warn("认证失败 uri={} method={} msg={}",
                uriOf(request), methodOf(request), e.getMessage());
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        return Result.error(ErrorCode.TOKEN_INVALID, "未登录或登录已过期，请重新登录");
    }

    /** @RequestBody 校验失败 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e, HttpServletRequest request) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String message = fieldError == null ? "参数校验失败" : fieldError.getDefaultMessage();
        warnParamInvalid(request, fieldError == null ? "-" : fieldError.getField(), message);
        return Result.error(ErrorCode.PARAM_ERROR, message);
    }

    /** 表单 / 参数校验失败 */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e, HttpServletRequest request) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String message = fieldError == null ? "参数校验失败" : fieldError.getDefaultMessage();
        warnParamInvalid(request, fieldError == null ? "-" : fieldError.getField(), message);
        return Result.error(ErrorCode.PARAM_ERROR, message);
    }

    /** 方法参数 / 路径变量校验失败（@Validated 在 Controller 类上时走这里） */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraint(ConstraintViolationException e, HttpServletRequest request) {
        Set<ConstraintViolation<?>> violations = e.getConstraintViolations();
        String field = "-";
        String message = e.getMessage();
        if (violations != null && !violations.isEmpty()) {
            ConstraintViolation<?> violation = violations.iterator().next();
            field = String.valueOf(violation.getPropertyPath());
            message = violation.getMessage();
        }
        warnParamInvalid(request, field, message);
        return Result.error(ErrorCode.PARAM_ERROR, message);
    }

    /** 参数缺失 / 类型不匹配 / 请求体解析失败：属于调用方参数问题，不应报成系统异常 */
    @ExceptionHandler({MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            HandlerMethodValidationException.class})
    public Result<Void> handleBadRequest(Exception e, HttpServletRequest request) {
        warnParamInvalid(request, "-", e.getMessage());
        return Result.error(ErrorCode.PARAM_ERROR, "请求参数缺失或格式不正确，请检查后重试");
    }

    /**
     * 数据库完整性约束异常：唯一键冲突、外键引用不存在、非空、字段超长，
     * 都由调用方数据引起，归为参数错误并记 WARN，避免把用户输入问题误报成系统级 ERROR。
     *
     * <p>例外：如果根因 SQLState 是 08/42/28（连接断了、表没了、账号没权限），
     * 那就是环境问题，按 ERROR + 9999 处理，不再当成「数据重复」。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public Result<Void> handleDataIntegrity(DataIntegrityViolationException e, HttpServletRequest request) {
        DbExceptionClassifier.DbIssue issue = DbExceptionClassifier.classify(e);
        if (issue.isInfrastructure()) {
            return databaseFailure(e, request, "数据完整性异常（根因为数据库配置/连接问题）");
        }
        String detail = e.getMostSpecificCause().getMessage();
        DbExceptionClassifier.Conflict conflict = DbExceptionClassifier.conflictOf(detail);
        log.warn("数据完整性异常 operation={} uri={} method={} conflict={} sqlState={} detail={}",
                operationOf(request), uriOf(request), methodOf(request), conflict,
                DbExceptionClassifier.sqlStateOf(e), detail);
        return Result.error(ErrorCode.PARAM_ERROR, conflict.hint());
    }

    /**
     * 数据库连接 / 配置故障：连不上库、连接中断、库或表不存在、SQL 语法错、死锁重试耗尽。
     * 这些是「环境坏了」，必须 ERROR + 完整堆栈，返回 9999，绝不能包装成业务异常。
     */
    @ExceptionHandler({CannotGetJdbcConnectionException.class,
            DataAccessResourceFailureException.class,
            BadSqlGrammarException.class,
            ConcurrencyFailureException.class,
            SQLTransientConnectionException.class})
    public Result<Void> handleDatabaseFailure(Exception e, HttpServletRequest request) {
        return databaseFailure(e, request, "数据库连接/配置异常");
    }

    /**
     * 兜底：未预期异常（NPE、类型转换等），ERROR + 堆栈。
     *
     * <p>例外：异常链里若藏着数据库连接/配置故障，仍按「数据库故障」记——
     * MyBatis 会把取不到连接包成 {@code MyBatisSystemException}，
     * 只看最外层类型就会把环境故障误标成普通系统异常。
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e, HttpServletRequest request) {
        if (DbExceptionClassifier.isDatabaseConfigFailure(e)) {
            return databaseFailure(e, request, "数据库连接/配置异常");
        }
        log.error("系统异常 operation={} uri={} method={}",
                operationOf(request), uriOf(request), methodOf(request), e);
        return Result.error(ErrorCode.SYSTEM_ERROR, "系统繁忙，请稍后再试");
    }

    /** 数据库故障统一出口：ERROR + 堆栈 + SQLState，响应 9999 */
    private Result<Void> databaseFailure(Throwable e, HttpServletRequest request, String scene) {
        log.error("{} operation={} uri={} method={} sqlState={}",
                scene, operationOf(request), uriOf(request), methodOf(request),
                DbExceptionClassifier.sqlStateOf(e), e);
        return Result.error(ErrorCode.SYSTEM_ERROR, "系统繁忙，请稍后再试");
    }

    /**
     * 参数错误的日志：写操作打 WARN（用户真被挡住了，需要留痕），
     * 读操作降到 DEBUG（GET 参数错量大、单条价值低，避免刷屏）。
     */
    private void warnParamInvalid(HttpServletRequest request, String field, String reason) {
        if (request == null) {
            return;
        }
        if (isWrite(request.getMethod())) {
            log.warn("参数校验失败 operation={} uri={} method={} field={} reason={}",
                    operationOf(request), request.getRequestURI(), request.getMethod(), field, reason);
        } else {
            log.debug("参数校验失败 uri={} method={} field={} reason={}",
                    request.getRequestURI(), request.getMethod(), field, reason);
        }
    }

    /** 写操作：非 GET/HEAD/OPTIONS 即视为写 */
    private boolean isWrite(String method) {
        if (method == null) {
            return false;
        }
        return !("GET".equalsIgnoreCase(method)
                || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method));
    }

    private String operationOf(HttpServletRequest request) {
        String title = OperationContext.title(request);
        return title == null || title.isBlank() ? "-" : title;
    }

    private String uriOf(HttpServletRequest request) {
        return request == null ? "-" : request.getRequestURI();
    }

    private String methodOf(HttpServletRequest request) {
        return request == null ? "-" : request.getMethod();
    }
}
