package com.edu.aitutor.framework.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 内部接口令牌校验（接口文档 17.6）：仅作用于 {@code /internal/**}。
 *
 * <p>Token 通过环境变量注入（{@code aitutor.internal.token}），缺失或与请求头
 * {@code X-Internal-Token} 不一致一律以 HTTP 401 + 业务码 1002 拒绝；
 * 使用常量时间比较，避免时序侧信道。</p>
 *
 * <p>该过滤器只负责令牌，不负责用户身份；{@code /internal/**} 在 SecurityConfig 中
 * 不做 JWT 校验，外部访问由 Nginx 返回 404。</p>
 */
@Slf4j
@Component
public class InternalTokenFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Token";
    private static final String INTERNAL_PREFIX = "/internal/";

    @Value("${aitutor.internal.token:}")
    private String expectedToken;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith(INTERNAL_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String expected = expectedToken == null ? "" : expectedToken.trim();
        String actual = request.getHeader(HEADER);
        if (expected.isEmpty() || !matches(expected, actual)) {
            log.warn("内部接口令牌校验失败 uri={} tokenPresent={}",
                    request.getRequestURI(), actual != null && !actual.isBlank());
            writeUnauthorized(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean matches(String expected, String actual) {
        if (actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":1002,\"msg\":\"内部令牌缺失或无效\",\"data\":null}");
    }
}
