package com.edu.aitutor.module.system.aspect;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.framework.log.BizLogGuard;
import com.edu.aitutor.framework.log.TraceContext;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.framework.security.SecurityUtils;
import com.edu.aitutor.framework.web.ClientIpUtil;
import com.edu.aitutor.module.system.entity.SysOperationLog;
import com.edu.aitutor.module.system.service.OperationLogService;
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
    private ObjectMapper objectMapper;

    /** 业务日志强制校验总开关，默认开启；生产可置 false 降级为只告警 */
    @Value("${log.biz-check.enabled:true}")
    private boolean bizCheckEnabled;

    @Around("@annotation(annotation)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog annotation) throws Throwable {
        long start = System.currentTimeMillis();
        SysOperationLog entity = new SysOperationLog();
        entity.setTitle(annotation.title());
        entity.setBusinessType(annotation.businessType().getCode());
        entity.setStatus(1);

        fillRequestInfo(entity);
        fillCurrentUser(entity);
        if (annotation.saveParam()) {
            entity.setRequestParam(serializeArgs(joinPoint.getArgs()));
        }

        BizLogGuard.reset();
        try {
            Object result = joinPoint.proceed();
            verifyBizLog(annotation, joinPoint);
            return result;
        } catch (Throwable e) {
            entity.setStatus(0);
            entity.setErrorMsg(truncate(e.getMessage(), MAX_ERROR_LENGTH));
            throw e;
        } finally {
            BizLogGuard.clear();
            entity.setCostTime(System.currentTimeMillis() - start);
            entity.setCreateTime(LocalDateTime.now());
            // 仍在请求线程，提前取好 traceId 再交给异步落库；不要在异步线程里再取 MDC
            entity.setTraceId(TraceContext.get());
            try {
                operationLogService.saveAsync(entity);
            } catch (Exception e) {
                log.error("操作日志提交失败 title={}", annotation.title(), e);
            }
        }
    }

    /**
     * 业务日志校验：写接口成功返回前，必须至少输出一条 com.edu.aitutor.module.* 的业务日志。
     * 不满足直接抛业务异常，请求以失败返回，避免“只有数据库审计、没有业务日志”的接口悄悄上线。
     */
    private void verifyBizLog(OperationLog annotation, ProceedingJoinPoint joinPoint) {
        if (!bizCheckEnabled || !annotation.requireBizLog()) {
            return;
        }
        if (BizLogGuard.count() > 0) {
            return;
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR,
                "接口「" + annotation.title() + "」（" + joinPoint.getSignature().toShortString()
                        + "）未输出业务日志：请在成功路径补一行 log.info"
                        + "（包含关键 id 与 operator），规范见 docs/日志规范与埋点清单");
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

    private void fillCurrentUser(SysOperationLog entity) {
        try {
            entity.setUserId(SecurityUtils.currentUserId());
        } catch (Exception ignored) {
            // 未登录或匿名场景（如登录接口本身），用户 ID 留空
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
