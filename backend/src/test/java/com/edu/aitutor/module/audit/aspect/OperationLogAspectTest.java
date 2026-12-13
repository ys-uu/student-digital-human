package com.edu.aitutor.module.audit.aspect;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.framework.log.BizLogGuard;
import com.edu.aitutor.framework.log.OperationContext;
import com.edu.aitutor.framework.log.TraceContext;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.audit.entity.SysOperationLog;
import com.edu.aitutor.module.audit.service.OperationLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 切面的业务日志校验：成功路径没打业务日志要直接失败，打了或显式豁免则正常返回。
 */
class OperationLogAspectTest {

    private OperationLogAspect aspect;
    private OperationLog annotation;

    @BeforeEach
    void setUp() {
        aspect = new OperationLogAspect();
        ReflectionTestUtils.setField(aspect, "operationLogService", mock(OperationLogService.class));
        ReflectionTestUtils.setField(aspect, "bizCheckEnabled", true);
        // 默认生产语义是「只告警不拦截」，强制拦截只在开发/测试打开；本类默认按强制模式验证原有行为
        ReflectionTestUtils.setField(aspect, "bizCheckEnforce", true);

        annotation = mock(OperationLog.class);
        when(annotation.title()).thenReturn("测试操作");
        when(annotation.businessType()).thenReturn(BusinessType.OTHER);
        when(annotation.saveParam()).thenReturn(false);
        when(annotation.requireBizLog()).thenReturn(true);
    }

    @Test
    void failsWhenNoBusinessLogEmitted() throws Throwable {
        ProceedingJoinPoint joinPoint = newJoinPoint("ok");

        assertThrows(BusinessException.class, () -> aspect.around(joinPoint, annotation));
    }

    @Test
    void passesWhenBusinessLogEmitted() throws Throwable {
        Signature signature = signature();
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenAnswer(invocation -> {
            BizLogGuard.mark();
            return "ok";
        });

        assertEquals("ok", aspect.around(joinPoint, annotation));
    }

    @Test
    void skipsCheckWhenExempted() throws Throwable {
        when(annotation.requireBizLog()).thenReturn(false);
        ProceedingJoinPoint joinPoint = newJoinPoint("ok");

        assertEquals("ok", aspect.around(joinPoint, annotation));
    }

    @Test
    void skipsCheckWhenSwitchOff() throws Throwable {
        ReflectionTestUtils.setField(aspect, "bizCheckEnabled", false);
        ProceedingJoinPoint joinPoint = newJoinPoint("ok");

        assertEquals("ok", aspect.around(joinPoint, annotation));
    }

    @Test
    void warnsButPassesWhenEnforceDisabled() throws Throwable {
        // 生产默认：事务已提交，缺业务日志只告警，不能把成功请求报成失败
        ReflectionTestUtils.setField(aspect, "bizCheckEnforce", false);
        ProceedingJoinPoint joinPoint = newJoinPoint("ok");

        assertEquals("ok", aspect.around(joinPoint, annotation));
    }

    @AfterEach
    void clearContext() {
        TraceContext.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void readsAnonymousOperatorAfterBusinessMethodRuns() throws Throwable {
        // 账号激活等匿名接口：操作人要到业务方法内部才识别出来，切面必须在 proceed 之后再兜底读取
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
        OperationLogService service = mock(OperationLogService.class);
        ReflectionTestUtils.setField(aspect, "operationLogService", service);

        Signature signature = signature();
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenAnswer(invocation -> {
            OperationContext.putOperator(" S2024001 ");
            BizLogGuard.mark();
            return "ok";
        });

        aspect.around(joinPoint, annotation);

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).saveAsync(captor.capture());
        assertEquals("S2024001", captor.getValue().getOperatorAccount());
    }

    @Test
    void savesEntityWithCurrentTraceId() throws Throwable {
        TraceContext.set("trace-from-request");
        OperationLogService service = mock(OperationLogService.class);
        ReflectionTestUtils.setField(aspect, "operationLogService", service);

        Signature signature = signature();
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenAnswer(invocation -> {
            BizLogGuard.mark();
            return "ok";
        });

        aspect.around(joinPoint, annotation);

        ArgumentCaptor<SysOperationLog> captor = ArgumentCaptor.forClass(SysOperationLog.class);
        verify(service).saveAsync(captor.capture());
        // 落库实体的 traceId 必须来自请求线程的 MDC，而非异步线程重新获取
        assertEquals("trace-from-request", captor.getValue().getTraceId());
    }

    private ProceedingJoinPoint newJoinPoint(Object result) throws Throwable {
        Signature signature = signature();
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenReturn(result);
        return joinPoint;
    }

    private Signature signature() {
        Signature signature = mock(Signature.class);
        when(signature.toShortString()).thenReturn("DemoController.create(..)");
        return signature;
    }
}
