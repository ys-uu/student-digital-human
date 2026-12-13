package com.edu.aitutor.framework.security;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 安全上下文工具：从 SecurityContext 解析当前登录用户。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /**
     * 获取当前登录用户 ID，未登录或身份无法识别时抛业务异常。
     */
    public static Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BusinessException(ErrorCode.TOKEN_INVALID, "未登录或登录已过期，请重新登录");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof LoginUser loginUser) {
            return loginUser.getUserId();
        }
        throw new BusinessException(ErrorCode.TOKEN_INVALID, "无法识别登录身份，请重新登录");
    }

    /**
     * 获取当前登录用户主体，未登录返回 null，不抛异常。
     *
     * <p>给审计日志这类「有就要、没有也能继续」的场景用：切面需要在一次取数里
     * 同时拿到 userId 与账号（{@code LoginUser.username} 即学号/工号），
     * 匿名请求（如账号激活）拿不到就走业务方兜底，不需要靠捕获异常来分支。
     */
    public static LoginUser currentLoginUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof LoginUser loginUser ? loginUser : null;
    }
}
