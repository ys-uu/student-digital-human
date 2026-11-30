package com.edu.aitutor.module.privatechat.job;

import com.edu.aitutor.framework.config.SchedulingProperties;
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

    private final OnlineUserService onlineUserService;
    private final SchedulingProperties schedulingProperties;

    public PrivateChatScheduleJob(OnlineUserService onlineUserService,
                                  SchedulingProperties schedulingProperties) {
        this.onlineUserService = onlineUserService;
        this.schedulingProperties = schedulingProperties;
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
     *   <li>执行失败：{@code warn}，带失败原因。</li>
     * </ul>
     */
    @Scheduled(
            fixedDelayString = "${aitutor.scheduling.private-chat.stale-session-cleanup.fixed-delay:15000}",
            initialDelayString = "${aitutor.scheduling.private-chat.stale-session-cleanup.initial-delay:5000}")
    public void evictStaleLocalSessions() {
        if (!isEnabled()) {
            return;
        }

        StaleSessionCleanupResult result;
        try {
            result = onlineUserService.evictStaleLocalSessions();
        } catch (Exception e) {
            // 兜底：Service 内部已捕获大部分异常，这里保证异常不会抛到调度线程
            log.warn("私信半开连接清理任务执行失败：{}", e.getMessage(), e);
            return;
        }

        if (result == null) {
            return;
        }
        if (!result.success()) {
            log.warn("私信半开连接清理任务执行失败：{}, 耗时 {} ms", result.errorMessage(), result.elapsedMs());
        } else if (result.removedSessions() > 0) {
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