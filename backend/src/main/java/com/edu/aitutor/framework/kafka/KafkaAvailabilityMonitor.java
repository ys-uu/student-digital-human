package com.edu.aitutor.framework.kafka;

import com.edu.aitutor.framework.log.ErrorAlertAppender;
import jakarta.annotation.PreDestroy;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Kafka 可用性探针：把「broker 连不上」从客户端 WARN 刷屏升级为可告警的项目事件。
 *
 * <p>背景：{@code org.apache.kafka.clients.NetworkClient} 在 broker 不可达时会按 1 秒上限
 * 持续重连，只打 WARN、不带堆栈，也不会触发 {@link ErrorAlertAppender}
 * （它只统计 ERROR），于是 Kafka 挂多久都没人收到告警，属于静默故障。
 *
 * <p>做法：
 * <ul>
 *   <li>每 {@code interval-ms} 用 AdminClient 探测一次集群；</li>
 *   <li>连续失败达到 {@code failure-threshold} 次才判定 DOWN，
 *       避免容器重启几秒这种自愈抖动被误报；</li>
 *   <li>DOWN 时打一条带堆栈的 ERROR（进错误日志，可回溯），
 *       并向 {@code com.edu.aitutor.ERROR_ALERT} 发一条 WARN 走外部告警通道；</li>
 *   <li>持续不可用期间每 {@code alert-interval-ms} 补一次，恢复时打一条 INFO 并记录中断时长。</li>
 * </ul>
 *
 * <p>为什么不用 {@code KafkaAdmin#clusterId()}：它走 admin 的默认超时（几十秒），
 * 一旦 broker 不可达会长时间占住调度线程；这里自建 AdminClient 并把
 * request / default.api 超时压到 {@code timeout-ms}，探测失败可在秒级返回。
 *
 * <p>配置项（均有默认值，不配也能跑）：
 * <pre>
 * aitutor:
 *   kafka:
 *     availability-check:
 *       enabled: true            # 总开关
 *       interval-ms: 30000       # 探测间隔
 *       initial-delay-ms: 15000  # 启动后首次探测延迟，避开启动抖动
 *       timeout-ms: 3000         # 单次探测超时
 *       failure-threshold: 2     # 连续失败几次判定 DOWN
 *       alert-interval-ms: 300000 # DOWN 期间重复告警间隔
 * </pre>
 */
@Component
@ConditionalOnProperty(prefix = "aitutor.kafka.availability-check", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class KafkaAvailabilityMonitor {

    private static final Logger log = LoggerFactory.getLogger(KafkaAvailabilityMonitor.class);

    /** 与 {@link ErrorAlertAppender#ALERT_LOGGER} 一致：外部通知系统订阅这个 logger */
    private static final Logger ALERT = LoggerFactory.getLogger(ErrorAlertAppender.ALERT_LOGGER);

    private final KafkaProperties properties;
    private final int timeoutMs;
    private final int failureThreshold;
    private final long alertIntervalMs;

    private volatile AdminClient adminClient;
    private volatile Throwable lastFailure;

    /** 连续失败次数；成功一次即清零 */
    private int failures;
    /** 本轮连续失败中第一次失败的时刻；用于计算中断时长与恢复日志 */
    private long firstFailureAt;
    /** 是否已判定 DOWN 并告警过 */
    private boolean down;
    private long lastAlertAt;

    public KafkaAvailabilityMonitor(
            KafkaProperties properties,
            @Value("${aitutor.kafka.availability-check.timeout-ms:3000}") int timeoutMs,
            @Value("${aitutor.kafka.availability-check.failure-threshold:2}") int failureThreshold,
            @Value("${aitutor.kafka.availability-check.alert-interval-ms:300000}") long alertIntervalMs) {
        this.properties = properties;
        this.timeoutMs = Math.max(500, timeoutMs);
        this.failureThreshold = Math.max(1, failureThreshold);
        this.alertIntervalMs = Math.max(1000L, alertIntervalMs);
    }

    @Scheduled(
            fixedDelayString = "${aitutor.kafka.availability-check.interval-ms:30000}",
            initialDelayString = "${aitutor.kafka.availability-check.initial-delay-ms:15000}")
    public void check() {
        if (probe()) {
            recover();
            return;
        }
        failures++;
        long now = System.currentTimeMillis();
        if (failures == 1) {
            firstFailureAt = now;
        }
        if (!down && failures >= failureThreshold) {
            down = true;
            alertDown();
        } else if (down && now - lastAlertAt >= alertIntervalMs) {
            alertDown();
        }
    }

    /** 探测失败不会抛异常给调度器，只记录原因留给告警日志 */
    protected boolean probe() {
        try {
            admin().describeCluster().clusterId().get(timeoutMs, TimeUnit.MILLISECONDS);
            return true;
        } catch (Exception e) {
            lastFailure = e;
            return false;
        }
    }

    private void recover() {
        failures = 0;
        if (!down) {
            firstFailureAt = 0;
            return;
        }
        long now = System.currentTimeMillis();
        long seconds = firstFailureAt > 0 ? Math.max(1, (now - firstFailureAt) / 1000) : 1;
        log.info("Kafka 连接已恢复：bootstrap-servers={}，本次中断约 {} 秒", servers(), seconds);
        down = false;
        firstFailureAt = 0;
        lastFailure = null;
    }

    private void alertDown() {
        long now = System.currentTimeMillis();
        lastAlertAt = now;
        long downSeconds = firstFailureAt > 0 ? Math.max(0, (now - firstFailureAt) / 1000) : 0;
        String message = "Kafka 不可达：bootstrap-servers=" + servers()
                + "，连续 " + failures + " 次探测失败，大屏实时链路已中断"
                + "（页面仍可读 Redis 快照，但不会秒级刷新）";
        Throwable cause = lastFailure;
        if (cause != null) {
            log.error(message, cause);
        } else {
            log.error(message);
        }
        // 直接走告警 logger：持续型单点故障不会在 60 秒内凑够 10 条 ERROR，
        // 等 ErrorAlertAppender 的阈值触发就会一直静默。
        String duration = downSeconds > 0 ? "已持续 " + downSeconds + " 秒" : "刚刚判定不可用";
        ALERT.warn("Kafka 不可达：bootstrap-servers={} {}，大屏实时刷新中断，"
                + "请检查 aitutor-kafka 容器状态与 9092 端口", servers(), duration);
    }

    private AdminClient admin() {
        AdminClient current = adminClient;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (adminClient == null) {
                Map<String, Object> config = new HashMap<>(properties.buildAdminProperties());
                config.put(AdminClientConfig.CLIENT_ID_CONFIG, "aitutor-kafka-availability");
                config.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, timeoutMs);
                config.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, timeoutMs);
                adminClient = AdminClient.create(config);
            }
            return adminClient;
        }
    }

    private String servers() {
        List<String> servers = properties.getBootstrapServers();
        return servers == null || servers.isEmpty() ? "未配置" : String.join(",", servers);
    }

    @PreDestroy
    void close() {
        AdminClient current = adminClient;
        if (current == null) {
            return;
        }
        try {
            current.close(Duration.ofSeconds(1));
        } catch (Exception e) {
            log.warn("关闭 Kafka 可用性探测客户端失败", e);
        }
    }

    /** 测试用：当前是否已判定不可用 */
    boolean isDown() {
        return down;
    }

    /** 测试用：当前连续失败次数 */
    int currentFailures() {
        return failures;
    }
}
