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
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 启动时审计：列出所有没有声明 {@link OperationLog} 的写接口。
 *
 * <p>运行期校验只能拦住“声明了注解却没打业务日志”的接口，漏掉注解的接口根本不会被切面拦截，
 * 所以在这里扫一遍 HandlerMapping，把欠账按 Controller 汇总打到启动日志里，避免没人发现。</p>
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
        Map<String, List<String>> byController = new TreeMap<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            Set<RequestMethod> methods = entry.getKey().getMethodsCondition().getMethods();
            if (methods.stream().noneMatch(WRITE_METHODS::contains)) {
                continue;
            }
            HandlerMethod handler = entry.getValue();
            if (handler.getMethodAnnotation(OperationLog.class) != null) {
                continue;
            }
            String methodText = methods.stream()
                    .filter(WRITE_METHODS::contains)
                    .map(RequestMethod::name)
                    .sorted()
                    .collect(Collectors.joining("/"));
            String pathText = String.join(",", entry.getKey().getPatternValues());
            byController.computeIfAbsent(handler.getBeanType().getSimpleName(), key -> new ArrayList<>())
                    .add(methodText + " " + pathText + " -> " + handler.getMethod().getName());
        }
        if (byController.isEmpty()) {
            log.info("写接口日志审计通过：全部写接口均已声明 @OperationLog");
            return;
        }
        int total = byController.values().stream().mapToInt(List::size).sum();
        log.error("写接口日志审计：{} 个写接口未声明 @OperationLog，操作日志与业务日志校验都不会生效，按 Controller 汇总：", total);
        byController.forEach((controller, items) -> {
            items.sort(String::compareTo);
            log.warn("未埋点写接口 {}（{}）：{}", controller, items.size(), String.join("；", items));
        });
    }
}
