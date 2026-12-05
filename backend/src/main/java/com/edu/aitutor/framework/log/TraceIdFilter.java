package com.edu.aitutor.framework.log;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 请求链路标识：为每个请求生成 traceId，写入 MDC，并在响应头回传。
 *
 * <p>日志格式通过 {@code %X{traceId}} 输出该值，一次请求产生的所有日志即可按同一
 * 编号串联。执行顺序排在所有业务过滤器之前（含反爬过滤器），保证被限流拒绝的请求
 * 也有 traceId。
 *
 * <p>若调用方通过 {@code X-Trace-Id} 传入合法值则沿用，便于前后端联调时对齐；
 * 传入值只允许字母、数字、下划线和短横线，避免日志注入。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    /** MDC 中的键名，日志格式里用 %X{traceId} 引用 */
    public static final String MDC_KEY = "traceId";

    /** 响应头与请求头名称 */
    public static final String HEADER = "X-Trace-Id";

    private static final Pattern VALID_TRACE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = request.getHeader(HEADER);
        if (traceId == null || !VALID_TRACE_ID.matcher(traceId).matches()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }

        MDC.put(MDC_KEY, traceId);
        response.setHeader(HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 线程池复用，必须清理，否则 traceId 会串到下一个请求
            MDC.remove(MDC_KEY);
        }
    }
}
