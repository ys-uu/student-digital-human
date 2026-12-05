package com.edu.aitutor.framework.log;

import com.edu.aitutor.framework.log.annotation.OperationLog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 启动时审计：列出所有没有声明 {@link OperationLog} 的写接口。
 *
 * <p>运行期校验只能拦住“声明了注解却没打业务日志”的接口，漏掉注解的接口根本不会被切面拦截，
 * 所以在这里扫一遍 HandlerMapping，把欠账以 ERROR 级别打到启动日志里，避免没人发现。</p>
 */
@Slf4j
@Component
public class WriteEndpointLogAudit implements ApplicationRunner {

    private static final Set<RequestMethod> WRITE_METHODS =
            Set.of(RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH, RequestMethod.DELETE);

    private final RequestMappingHandlerMapping handlerMapping;

    public WriteEndpointLogAudit(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping) {
        this.handlerMapping = handlerMapping;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            Set<RequestMethod> methods = entry.getKey().getMethodsCondition().getMethods();
            if (methods.stream().noneMatch(WRITE_METHODS::contains)) {
                continue;
            }
            HandlerMethod handler = entry.getValue();
            if (handler.getMethodAnnotation(OperationLog.class) != null) {
                continue;
            }
            missing.add(entry.getKey() + "  ->  " + handler.getShortLogMessage());
        }
        if (missing.isEmpty()) {
            log.info("写接口日志审计通过：全部写接口均已声明 @OperationLog");
            return;
        }
        log.error("写接口日志审计：{} 个写接口未声明 @OperationLog，操作日志与业务日志校验都不会生效：{}",
                missing.size(), String.join(" | ", missing));
    }
}
