package com.edu.aitutor.module.audit.aspect;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.framework.log.BizLogGuard;
import com.edu.aitutor.framework.log.OperationContext;
import com.edu.aitutor.framework.log.OperationLogFallback;
import com.edu.aitutor.framework.log.TraceContext;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.LoginUser;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.framework.web.ClientIpUtil;
import com.edu.aitutor.module.audit.entity.SysOperationLog;
import com.edu.aitutor.module.audit.service.OperationLogService;
import tools.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

/**
 * 操作日志切面：环绕带 {@link OperationLog} 的方法，自动采集请求信息并异步落库。
 * 任何采集环节的异常都只做兜底，不影响被拦截的业务方法。
 */
@Slf4j
@Aspect
@Component
public class OperationLogAspect {

    /** 参数与异常消息长度封顶，避免超长文本撑爆字段 */
    private static final int MAX_PARAM_LENGTH = 5000;
    private static final int MAX_ERROR_LENGTH = 2000;

    @Resource
    private OperationLogService operationLogService;
    @Resource
    private OperationLogFallback operationLogFallback;
    @Resource
    private ObjectMapper objectMapper;

    /** 业务日志校验总开关，默认开启（只统计与告警） */
    @Value("${log.biz-check.enabled:true}")
    private boolean bizCheckEnabled;

    /**
     * 是否强制拦截：默认 false，缺失业务日志只打 ERROR 告警，请求仍然成功。
     * <p>
     * 原因：切面在业务方法已经执行、事务已提交之后才做校验，此时抛异常会把
     * 「实际成功」的请求返回成 9999，并让操作日志记成 status=0，属于误导。
     * 只有开发/测试环境（application-dev）才建议置 true，把问题尽早暴露。
     */
    @Value("${log.biz-check.enforce:false}")
    private boolean bizCheckEnforce;

    @Around("@annotation(annotation)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog annotation) throws Throwable {
        /* around, 前置处理 */
        long start = System.currentTimeMillis();

        SysOperationLog entity = new SysOperationLog();// 初始化日志实体
        entity.setTitle(annotation.title()); // 设置标题
        entity.setBusinessType(annotation.businessType().getCode()); // 设置业务类型
        entity.setStatus(1); // 默认状态为成功

        fillRequestInfo(entity); // 填充请求 URL 与方法
        // 把操作标题挂到请求上：业务方法抛异常时，GlobalExceptionHandler 才能打出「哪个操作失败了」
        OperationContext.putTitle(annotation.title());
        fillCurrentUser(entity); // 填充当前用户 ID
        if (annotation.saveParam()) {
            entity.setRequestParam(serializeArgs(joinPoint.getArgs())); // 填充请求参数
        }

        /* around, 后置处理 */
        BizLogGuard.reset();
        try {
            Object result = joinPoint.proceed();// 执行被拦截的业务方法
            verifyBizLog(annotation, joinPoint); // 业务日志校验，确保在成功路径执行
            return result;
        } catch (Throwable e) {
            entity.setStatus(0);
            entity.setErrorMsg(truncate(e.getMessage(), MAX_ERROR_LENGTH)); // 填充异常消息
            throw e;
        } finally {
            /* around, 最终处理 */
            BizLogGuard.clear();
            // 匿名接口的操作人由业务方法内部写入，必须等业务执行完再兜底读取；
            // 登录态此时已有值，不会被覆盖
            fillAnonymousOperator(entity);
            entity.setCostTime(System.currentTimeMillis() - start); // 填充耗时
            entity.setCreateTime(LocalDateTime.now()); // 填充创建时间
            // 仍在请求线程，提前取好 traceId 再交给异步落库；不要在异步线程里再取 MDC
            entity.setTraceId(TraceContext.get()); // 填充 traceId
            try {
                operationLogService.saveAsync(entity); // 异步落库
            } catch (Exception e) {
                // 线程池拒绝等提交阶段失败：转兜底文件，不能让审计记录静默消失
                log.error("操作日志提交失败，转兜底文件 title={} traceId={}",
                        annotation.title(), entity.getTraceId(), e);
                operationLogFallback.append(entity);
            }
        }
    }

    /**
     * 业务日志校验：写接口成功返回前，应至少输出一条 com.edu.aitutor.module.* 的业务日志。
     * <p>
     * enforce=true 时抛业务异常，让请求 9999 失败（仅建议开发/测试）；
     * 默认 enforce=false 只打 ERROR 告警，避免「实际已成功的事务」被报告成失败。
     */
    private void verifyBizLog(OperationLog annotation, ProceedingJoinPoint joinPoint) {
        if (!bizCheckEnabled || !annotation.requireBizLog()) {
            return;
        }
        if (BizLogGuard.count() > 0) {
            return;
        }
        String detail = "接口「" + annotation.title() + "」（" + joinPoint.getSignature().toShortString()
                + "）未输出业务日志：请在成功路径补一行 log.info"
                + "（包含关键 id 与 operator），规范见 docs/日志规范与埋点清单";
        if (!bizCheckEnforce) {
            log.error("业务日志校验未通过（仅告警，未拦截）：{}", detail);
            return;
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, detail);
    }

    private void fillRequestInfo(SysOperationLog entity) {
        try {
            ServletRequestAttributes attributes = (ServletRequestAttributes)
                    RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return;
            }
            HttpServletRequest request = attributes.getRequest();
            entity.setRequestUrl(request.getRequestURI());
            entity.setRequestMethod(request.getMethod());
            entity.setIp(ClientIpUtil.resolve(request));
        } catch (Exception e) {
            log.warn("操作日志请求信息采集失败", e);
        }
    }

    /**
     * 填充操作人：登录态一次取齐 userId 与账号，匿名接口走业务方兜底。
     *
     * <p>为什么账号要和 ID 一起记：userId 是关联键，但排查时只看到 41 并不知道是谁；
     * 账号（学号/工号）可读，且用户行被删除后仍能追溯。{@code LoginUser.username}
     * 存的正是 user_no，因此登录态无需额外查库。
     */
    private void fillCurrentUser(SysOperationLog entity) {
        LoginUser loginUser = SecurityUtils.currentLoginUserOrNull();
        if (loginUser != null) {
            entity.setUserId(loginUser.getUserId());
            entity.setOperatorAccount(loginUser.getUsername());
        }
    }

    /**
     * 匿名接口兜底：账号激活这类接口发生在登录之前，没有安全上下文，
     * 只能等业务方法执行后读取 {@code OperationContext.putOperator} 写入的账号。
     * 登录态已有值时直接跳过，避免覆盖。
     */
    private void fillAnonymousOperator(SysOperationLog entity) {
        if (entity.getOperatorAccount() == null) {
            entity.setOperatorAccount(OperationContext.operator());
        }
    }

    private String serializeArgs(Object[] args) {
        try {
            return truncate(objectMapper.writeValueAsString(args), MAX_PARAM_LENGTH);
        } catch (Exception e) {
            return "参数无法序列化";
        }
    }

    private String truncate(String raw, int maxLength) {
        if (raw == null) {
            return null;
        }
        return raw.length() <= maxLength ? raw : raw.substring(0, maxLength);
    }
}
