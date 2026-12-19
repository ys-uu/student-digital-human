package com.edu.aitutor.framework.log;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作名上下文：把 {@code @OperationLog(title=...)} 的标题挂到当前请求上，
 * 让失败的请求在运行日志里也能看到「是哪个操作失败了」。
 *
 * <p>为什么用请求属性而不是 MDC：MDC 会跟随 traceId 一起被异步线程继承，
 * 但操作标题只在本次请求有效，放在 request 上作用域更准确，也不污染日志 pattern。
 *
 * <p>非 Web 线程（定时任务、Kafka 消费）没有请求上下文，这里全部静默返回 null。
 */
public final class OperationContext {

    private static final String TITLE_ATTRIBUTE = OperationContext.class.getName() + ".title";

    private static final String OPERATOR_ATTRIBUTE = OperationContext.class.getName() + ".operator";

    private OperationContext() {
    }

    /** 由切面在方法执行前写入；没有请求上下文时什么都不做 */
    public static void putTitle(String title) {
        putTitle(currentRequest(), title);
    }

    /** 显式指定请求写入（无 Web 上下文场景与单测使用） */
    public static void putTitle(HttpServletRequest request, String title) {
        if (request != null && title != null && !title.isBlank()) {
            request.setAttribute(TITLE_ATTRIBUTE, title);
        }
    }

    /** 全局异常处理器读取操作标题；没有则返回 null */
    public static String title(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object value = request.getAttribute(TITLE_ATTRIBUTE);
        return value instanceof String title ? title : null;
    }

    /**
     * 匿名接口写入操作人账号（学号/工号）。
     *
     * <p>为什么需要：切面默认从 SecurityContext 取操作人，登录态请求能一次拿到
     * userId 与账号；但账号激活这类接口本来就发生在登录之前，没有安全上下文，
     * 只能由业务方在识别出账号后显式写入，否则审计记录里「谁操作的」就是空的。
     *
     * <p>登录态接口无需调用：切面会直接用 {@code LoginUser} 里的 userId 与 username。
     */
    public static void putOperator(String account) {
        HttpServletRequest request = currentRequest();
        if (request != null && account != null && !account.isBlank()) {
            request.setAttribute(OPERATOR_ATTRIBUTE, account.trim());
        }
    }

    /** 切面读取业务方写入的操作人账号；未写入返回 null */
    public static String operator() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        Object value = request.getAttribute(OPERATOR_ATTRIBUTE);
        return value instanceof String account ? account : null;
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}
