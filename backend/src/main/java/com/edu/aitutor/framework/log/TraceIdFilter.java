package com.edu.aitutor.framework.log;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * 请求链路入口：为每个 HTTP 请求确定 traceId，委托 {@link TraceContext} 写入 MDC，
 * 并在响应头 {@code X-Trace-Id} 回传。
 *
 * <p>本过滤器只负责 HTTP 边界的“取值、校验、回写”，MDC 的读写与生成规则统一收敛到
 * {@link TraceContext}，业务代码与其它入口不再直接操作 MDC。执行顺序排在所有业务过滤器
 * 之前（含反爬过滤器），保证被限流拒绝的请求也有 traceId。
 *
 * <p>若调用方通过 {@code X-Trace-Id} 传入合法值则沿用，便于前后端联调时对齐；
 * 传入值只允许字母、数字、下划线和短横线，避免日志注入。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Pattern VALID_TRACE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(TraceContext.HEADER);
        if (traceId == null || !VALID_TRACE_ID.matcher(traceId).matches()) {
            traceId = TraceContext.generate(); // 前端没带就自己造一个
        }

        TraceContext.set(traceId); // 贴到本线程的便签上
        response.setHeader(TraceContext.HEADER, traceId); // 同时告诉前端
        try {
            filterChain.doFilter(request, response);
        } finally {
            // Tomcat 线程是循环使用的，必须清理标签，否则 traceId 会串到下一个请求
            TraceContext.clear();
        }
    }
}
