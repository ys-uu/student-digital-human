package com.edu.aitutor.module.knowledge.controller;

import com.edu.aitutor.framework.log.annotation.OperationLog;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 写接口日志接入自检：知识库模块所有写映射方法必须声明 @OperationLog 且未豁免业务日志校验。
 */
class KnowledgeWriteAnnotationTest {

    private static final Class<?>[] CONTROLLERS = {
            KnowledgeBaseController.class,
            KnowledgeDocumentController.class,
            KnowledgeInternalController.class
    };

    @Test
    void allWriteEndpointsDeclareOperationLog() {
        for (Class<?> controller : CONTROLLERS) {
            for (Method method : controller.getDeclaredMethods()) {
                boolean write = method.isAnnotationPresent(PostMapping.class)
                        || method.isAnnotationPresent(PutMapping.class)
                        || method.isAnnotationPresent(DeleteMapping.class);
                if (!write) {
                    continue;
                }
                OperationLog log = method.getAnnotation(OperationLog.class);
                assertThat(log)
                        .as("%s.%s 缺少 @OperationLog", controller.getSimpleName(), method.getName())
                        .isNotNull();
                assertThat(log.requireBizLog()).isTrue();
            }
        }
    }

    @Test
    void readEndpointsDoNotNeedOperationLog() {
        long writeCount = 0;
        for (Class<?> controller : CONTROLLERS) {
            assertThat(controller.isAnnotationPresent(RequestMapping.class)).isTrue();
            for (Method method : controller.getDeclaredMethods()) {
                boolean write = method.isAnnotationPresent(PostMapping.class)
                        || method.isAnnotationPresent(PutMapping.class)
                        || method.isAnnotationPresent(DeleteMapping.class);
                if (write) {
                    writeCount++;
                }
            }
        }
        // 建库 / 改库 / 删库 / 挂载 / 移除文档 / 触发入库 / 入库回调
        assertThat(writeCount).isEqualTo(7);
    }
}
