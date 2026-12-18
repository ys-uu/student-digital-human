package com.edu.aitutor.framework.internal;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.framework.log.TraceContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 内部接口鉴权拦截器（接口文档 17.6 / 17.7）。
 *
 * <p>{@code /internal/**} 不走用户 JWT，改用 {@code X-Internal-Token} 长随机串鉴权。
 * 该接口在 Nginx 侧对外一律返回 404，只有容器内网可达；此拦截器是第二道防线，
 * 防止有人绕过 Nginx 直连 Java 端口。</p>
 */
@Slf4j
@Component
public class InternalTokenInterceptor implements HandlerInterceptor {

    private static final String HEADER = "X-Internal-Token";

    @Value("${internal.token:}")
    private String expectedToken;

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request,
                             @NonNull HttpServletResponse response,
                             @NonNull Object handler) {
        String provided = request.getHeader(HEADER);

        // 服务端未配置 token 时直接拒绝：宁可不可用，也不能变成无鉴权的开放接口
        if (!StringUtils.hasText(expectedToken)) {
            log.error("[内部接口] 服务端未配置 internal.token，已拒绝请求 path={}", request.getRequestURI());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "内部接口未启用");
        }

        if (!StringUtils.hasText(provided) || !constantTimeEquals(provided, expectedToken)) {
            // 只记录路径与 traceId，绝不记录 token 本身（日志规范：禁止输出密钥）
            log.warn("[内部接口] 鉴权失败 path={} traceId={} 是否携带凭证={}",
                    request.getRequestURI(), TraceContext.get(), StringUtils.hasText(provided));
            throw new BusinessException(ErrorCode.NO_PERMISSION, "内部接口鉴权失败");
        }

        return true;
    }

    /**
     * 恒定时间比较，避免通过响应时间差逐字节猜解 token。
     */
    private boolean constantTimeEquals(String a, String b) {
        byte[] left = a.getBytes(StandardCharsets.UTF_8);
        byte[] right = b.getBytes(StandardCharsets.UTF_8);
        // 长度不同直接返回 false（长度本身不是秘密）
        if (left.length != right.length) {
            return false;
        }
        return MessageDigest.isEqual(left, right);
    }
}