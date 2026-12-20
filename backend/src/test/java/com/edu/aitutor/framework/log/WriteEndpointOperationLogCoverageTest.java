package com.edu.aitutor.framework.log;

import com.edu.aitutor.framework.log.annotation.OperationLog;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 写接口审计的自动化版本：全量扫描 Controller，保证没有漏标 {@link OperationLog} 的写接口，
 * 也没有靠 {@code requireBizLog = false} 绕过业务日志校验的存量欠账。
 *
 * <p>启动日志里的 {@code WriteEndpointLogAudit} 只能在应用启动后暴露问题；
 * 这个测试把同一份约束前移到构建阶段，避免“改完忘了补注解”合入主干。</p>
 */
class WriteEndpointOperationLogCoverageTest {

    private static final List<RequestMethod> WRITE_METHODS = List.of(
            RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH, RequestMethod.DELETE);

    @Test
    void everyWriteEndpointDeclaresOperationLogWithoutExemption() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        List<String> missing = new ArrayList<>();
        List<String> exempt = new ArrayList<>();
        for (var definition : scanner.findCandidateComponents("com.edu.aitutor")) {
            Class<?> controller = Class.forName(definition.getBeanClassName());
            for (Method method : controller.getDeclaredMethods()) {
                if (!isWriteEndpoint(method)) {
                    continue;
                }
                String endpoint = controller.getSimpleName() + "#" + method.getName();
                OperationLog annotation = method.getAnnotation(OperationLog.class);
                if (annotation == null) {
                    missing.add(endpoint);
                } else if (!annotation.requireBizLog()) {
                    exempt.add(endpoint);
                }
            }
        }

        assertTrue(missing.isEmpty(),
                "以下写接口未声明 @OperationLog，操作日志与业务日志校验都不会生效：" + missing);
        assertTrue(exempt.isEmpty(),
                "以下写接口仍标着 requireBizLog=false，补完业务日志后请删除该属性：" + exempt);
    }

    private boolean isWriteEndpoint(Method method) {
        if (method.isAnnotationPresent(PostMapping.class)
                || method.isAnnotationPresent(PutMapping.class)
                || method.isAnnotationPresent(PatchMapping.class)
                || method.isAnnotationPresent(DeleteMapping.class)) {
            return true;
        }
        RequestMapping mapping = method.getAnnotation(RequestMapping.class);
        if (mapping == null) {
            return false;
        }
        for (RequestMethod writeMethod : WRITE_METHODS) {
            for (RequestMethod declared : mapping.method()) {
                if (declared == writeMethod) {
                    return true;
                }
            }
        }
        return false;
    }
}