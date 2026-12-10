package com.edu.aitutor.framework.log;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * ERROR 阈值告警 appender：滑动窗口内 ERROR 达到阈值时，输出一条去重后的 WARN 告警。
 *
 * <p>为什么是 WARN 而不是再打 ERROR：告警本身不是新故障，用 WARN 不会再次触发本 appender，
 * 也不会让 ERROR 文件里混入告警自身的记录。
 *
 * <p>三个可配置参数（logback 里以 setter 注入）：
 * <ul>
 *   <li>{@code windowSeconds}：统计窗口，默认 60 秒；</li>
 *   <li>{@code threshold}：窗口内多少条 ERROR 触发告警，默认 10；</li>
 *   <li>{@code cooldownSeconds}：两次告警的最小间隔，默认 300 秒，避免持续故障刷屏。</li>
 * </ul>
 *
 * <p>只在日志线程内做轻量队列操作，不做 IO、不发外部通知；
 * 外部通知（邮件/IM/ webhook）应订阅告警 logger，而不是在 appender 里直连。
 */
public class ErrorAlertAppender extends AppenderBase<ILoggingEvent> {

    /** 告警专用 logger，外部系统可按该名字订阅 */
    public static final String ALERT_LOGGER = "com.edu.aitutor.ERROR_ALERT";

    private int windowSeconds = 60;
    private int threshold = 10;
    private int cooldownSeconds = 300;
    private int maxMessageSamples = 3;

    /** 窗口内 ERROR 的时间戳，按时间升序 */
    private final Deque<Long> timestamps = new ArrayDeque<>();

    /** 窗口内不同的消息样例，去重且限量，避免告警正文过长 */
    private final Deque<String> samples = new ArrayDeque<>();

    private long lastAlertAt = 0L;

    @Override
    protected void append(ILoggingEvent event) {
        if (event.getLevel() == null || !event.getLevel().isGreaterOrEqual(Level.ERROR)) {
            return;
        }
        long now = event.getTimeStamp();
        synchronized (this) {
            evictExpired(now);
            timestamps.addLast(now);

            String message = event.getFormattedMessage();
            if (message != null && !samples.contains(message)) {
                samples.addLast(message);
                while (samples.size() > maxMessageSamples) {
                    samples.removeFirst();
                }
            }

            long cooldownMillis = cooldownSeconds * 1000L;
            if (timestamps.size() >= threshold && now - lastAlertAt >= cooldownMillis) {
                lastAlertAt = now;
                fireAlert();
            }
        }
    }

    private void evictExpired(long now) {
        long boundary = now - windowSeconds * 1000L;
        while (!timestamps.isEmpty() && timestamps.peekFirst() < boundary) {
            timestamps.removeFirst();
        }
    }

    private void fireAlert() {
        String sampleText = samples.isEmpty() ? "无样例" : String.join(" | ", samples);
        String alert = String.format(
                "ERROR 告警：最近 %d 秒内出现 %d 条 ERROR（阈值 %d，冷却 %d 秒）。样例：%s",
                windowSeconds, timestamps.size(), threshold, cooldownSeconds, sampleText);
        LoggerFactory.getLogger(ALERT_LOGGER).warn(alert);
    }

    /* -------- logback setter -------- */

    public void setWindowSeconds(int windowSeconds) {
        this.windowSeconds = Math.max(1, windowSeconds);
    }

    public void setThreshold(int threshold) {
        this.threshold = Math.max(1, threshold);
    }

    public void setCooldownSeconds(int cooldownSeconds) {
        this.cooldownSeconds = Math.max(0, cooldownSeconds);
    }

    public void setMaxMessageSamples(int maxMessageSamples) {
        this.maxMessageSamples = Math.max(1, maxMessageSamples);
    }

    /** 测试用：窗口内当前计数 */
    public synchronized int currentCount() {
        return timestamps.size();
    }

    /** 测试用：重置内部状态 */
    public synchronized void resetState() {
        timestamps.clear();
        samples.clear();
        lastAlertAt = 0L;
    }
}
