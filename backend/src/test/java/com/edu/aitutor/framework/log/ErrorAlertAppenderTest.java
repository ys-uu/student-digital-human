package com.edu.aitutor.framework.log;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ERROR 阈值告警 appender 的窗口、阈值与冷却逻辑测试。
 */
class ErrorAlertAppenderTest {

    private ErrorAlertAppender appender;
    private ListAppender<ILoggingEvent> alertSink;
    private Logger alertLogger;

    @BeforeEach
    void setUp() {
        appender = new ErrorAlertAppender();
        appender.setWindowSeconds(60);
        appender.setThreshold(10);
        appender.setCooldownSeconds(300);
        appender.start();

        alertLogger = (Logger) LoggerFactory.getLogger(ErrorAlertAppender.ALERT_LOGGER);
        alertSink = new ListAppender<>();
        alertSink.start();
        alertLogger.addAppender(alertSink);
    }

    @AfterEach
    void tearDown() {
        appender.stop();
        alertLogger.detachAppender(alertSink);
    }

    /** 固定基准时间，避免 currentTimeMillis 毫秒精度导致跨用例时间戳重叠 */
    private static final long BASE = 1_700_000_000_000L;

    private void fireErrors(long base, int count, String message) {
        for (int i = 0; i < count; i++) {
            LoggingEvent event = new LoggingEvent();
            event.setLevel(Level.ERROR);
            event.setMessage(message);
            event.setTimeStamp(base + i);
            appender.doAppend(event);
        }
    }

    @Test
    void belowThreshold_noAlert() {
        fireErrors(BASE, 9, "boom");

        assertEquals(0, alertSink.list.size());
        assertEquals(9, appender.currentCount());
    }

    @Test
    void reachThreshold_firesOneWarnAlert() {
        fireErrors(BASE, 10, "boom");

        assertEquals(1, alertSink.list.size());
        ILoggingEvent alert = alertSink.list.get(0);
        assertEquals(Level.WARN, alert.getLevel());
        assertTrue(alert.getFormattedMessage().contains("ERROR 告警"));
        assertTrue(alert.getFormattedMessage().contains("boom"));
    }

    @Test
    void withinCooldown_secondBurstSuppressed() {
        fireErrors(BASE, 10, "boom");
        fireErrors(BASE + 1000, 10, "boom-again");

        assertEquals(1, alertSink.list.size());
    }

    @Test
    void afterCooldown_alertFiresAgain() {
        fireErrors(BASE, 10, "first");
        // 第二批落在 60 秒窗口之外，旧计数被清空；冷却设为 60 秒，120 秒后允许再次告警
        appender.setCooldownSeconds(60);
        fireErrors(BASE + 120_000, 10, "second");

        assertEquals(2, alertSink.list.size());
        assertTrue(alertSink.list.get(1).getFormattedMessage().contains("second"));
    }

    @Test
    void warnEvents_areNotCounted() {
        for (int i = 0; i < 20; i++) {
            LoggingEvent event = new LoggingEvent();
            event.setLevel(Level.WARN);
            event.setMessage("not-an-error");
            event.setTimeStamp(BASE + i);
            appender.doAppend(event);
        }

        assertEquals(0, alertSink.list.size());
        assertEquals(0, appender.currentCount());
    }

    @Test
    void expiredWindow_resetsCount() {
        for (int i = 0; i < 9; i++) {
            LoggingEvent event = new LoggingEvent();
            event.setLevel(Level.ERROR);
            event.setMessage("old");
            event.setTimeStamp(BASE + i);
            appender.doAppend(event);
        }
        // 新事件落在窗口外，旧计数应被清掉，不触发告警
        fireErrors(BASE + 120_000, 5, "new");

        assertEquals(0, alertSink.list.size());
        assertEquals(5, appender.currentCount());
    }
}
