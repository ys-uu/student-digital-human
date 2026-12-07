package com.edu.aitutor.module.system.aspect;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.framework.log.BizLogGuard;
import com.edu.aitutor.framework.log.TraceContext;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.system.entity.SysOperationLog;
import com.edu.aitutor.module.system.service.OperationLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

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

    @AfterEach
    void clearContext() {
        TraceContext.clear();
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
