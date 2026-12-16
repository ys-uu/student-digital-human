    package com.edu.aitutor.module.privatechat.job;

import com.edu.aitutor.framework.config.SchedulingProperties;
import com.edu.aitutor.framework.schedule.ScheduledTaskGuard;
import com.edu.aitutor.module.privatechat.service.OnlineUserService;
import com.edu.aitutor.module.privatechat.service.OnlineUserService.StaleSessionCleanupResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 私信模块定时任务入口。
 *
 * <p>职责：只负责「什么时候执行」与「执行结果日志」，
 * 真正的清理逻辑在 {@link OnlineUserService#evictStaleLocalSessions()}，
 * 满足规范中「触发规则」与「业务实现」分离的要求。
 *
 * <p>触发方式选择 {@code fixedDelay}：清理类任务应等上一轮结束后再计时，
 * 避免上一轮未结束时下一轮并发修改同一份 {@code localSessions}。
 *
 * <p>间隔与首次延迟均从 {@code aitutor.scheduling.private-chat.stale-session-cleanup.*} 读取，
 * 不在代码中硬编码 15000 / 5000 之类的数字。
 *
 * <p>总开关协同：本类被 {@code aitutor.scheduling.enabled} 控制。
 * 必须与 {@code SchedulingConfig} 使用同一个开关条件——
 * 总开关关闭时 {@code SchedulingConfig} 不注册 {@link SchedulingProperties}，
 * 本类若仍被创建就会因缺少该 Bean 而启动失败。
 */
@Component
@ConditionalOnProperty(
        prefix = "aitutor.scheduling",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class PrivateChatScheduleJob {

    private static final Logger log = LoggerFactory.getLogger(PrivateChatScheduleJob.class);

    /** 退避护栏里的任务名：必须与 allow/recordSuccess/recordFailure 使用同一字符串 */
    public static final String CLEANUP_TASK = "private-chat-stale-cleanup";

    private final OnlineUserService onlineUserService;
    private final SchedulingProperties schedulingProperties;
    private final ScheduledTaskGuard taskGuard;

    public PrivateChatScheduleJob(OnlineUserService onlineUserService,
                                  SchedulingProperties schedulingProperties,
                                  ScheduledTaskGuard taskGuard) {
        this.onlineUserService = onlineUserService;
        this.schedulingProperties = schedulingProperties;
        this.taskGuard = taskGuard;
    }

    /**
     * 清理本实例中已成半开状态的 WebSocket 连接。
     *
     * <p>单任务开关：{@code aitutor.scheduling.private-chat.stale-session-cleanup.enabled}。
     * 说明：Spring 的 {@code @ConditionalOnProperty} 只能作用于 Bean，
     * 对 {@code @Scheduled} 方法无效；因此开关判断放在方法内部，
     * 关闭时直接返回且不打印 info 日志，避免误以为「任务没跑」。
     *
     * <p>日志策略（避免正常情况刷屏）：
     * <ul>
     *   <li>没有清理任何连接：{@code debug}；</li>
     *   <li>清理了连接：{@code info}，带扫描数、清理数与耗时；</li>
     *   <li>执行失败：首次 {@code warn} + 堆栈，之后按退避节奏只打一行摘要；</li>
     *   <li>退避期内跳过：{@code debug}，默认级别不落盘。</li>
     * </ul>
     *
     * <p>退避：失败后 15s→30s→60s 拉长重试间隔（{@link ScheduledTaskGuard}），
     * Redis/数据库恢复后第一次成功即清除状态并打一条恢复日志，无需重启服务。
     */
    @Scheduled(
            fixedDelayString = "${aitutor.scheduling.private-chat.stale-session-cleanup.fixed-delay:15000}",
            initialDelayString = "${aitutor.scheduling.private-chat.stale-session-cleanup.initial-delay:5000}")
    public void evictStaleLocalSessions() {
        if (!isEnabled()) {
            return;
        }
        // 冷却期内直接跳过：依赖不可用时不要每 15 秒白跑一次，也别把日志刷满
        if (!taskGuard.allow(CLEANUP_TASK)) {
            return;
        }

        StaleSessionCleanupResult result;
        try {
            result = onlineUserService.evictStaleLocalSessions();
        } catch (Exception e) {
            // 兜底：Service 内部已捕获大部分异常，这里保证异常不会抛到调度线程
            taskGuard.recordFailure(CLEANUP_TASK, "私信半开连接清理任务执行失败", e);
            return;
        }

        if (result == null) {
            taskGuard.recordSuccess(CLEANUP_TASK);
            return;
        }
        if (!result.success()) {
            taskGuard.recordFailure(CLEANUP_TASK, "私信半开连接清理任务执行失败",
                    new IllegalStateException(result.errorMessage()));
            return;
        }
        // 成功即清退避状态（若此前失败过，这里会打一条恢复日志）
        taskGuard.recordSuccess(CLEANUP_TASK);
        if (result.removedSessions() > 0) {
            log.info("私信半开连接清理完成：扫描 {} 个连接，清理 {} 个，耗时 {} ms",
                    result.scannedSessions(), result.removedSessions(), result.elapsedMs());
        } else {
            log.debug("私信半开连接清理完成：扫描 {} 个连接，无半开连接，耗时 {} ms",
                    result.scannedSessions(), result.elapsedMs());
        }
    }

    /** 读取单任务开关，配置缺失时默认开启。 */
    private boolean isEnabled() {
        if (schedulingProperties.getPrivateChat() == null
                || schedulingProperties.getPrivateChat().getStaleSessionCleanup() == null) {
            return true;
        }
        return schedulingProperties.getPrivateChat().getStaleSessionCleanup().isEnabled();
    }
}