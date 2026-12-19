package com.edu.aitutor.module.audit.dto;

import java.time.LocalDateTime;

/**
 * 操作日志查询条件。
 *
 * <p>审计场景的高频诉求是「某天、某人、某结果」，只按标题和 traceId 查远远不够，
 * 因此把操作人、结果、IP、时间范围一并纳入。所有字段为空表示不限制。
 *
 * <p>操作人支持两种入口：{@code userId} 走程序关联（点「某用户的操作记录」），
 * {@code operatorAccount} 走人工排查（只知道学号/工号，或该用户已被删除时）。
 */
public record OperationLogQuery(
        String title,
        Integer businessType,
        String traceId,
        Long userId,
        String operatorAccount,
        Integer status,
        String ip,
        LocalDateTime from,
        LocalDateTime to,
        int page,
        int size) {

    public int safePage() {
        return Math.max(1, page);
    }

    public int safeSize() {
        return Math.min(Math.max(1, size), 100);
    }
}
