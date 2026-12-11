package com.edu.aitutor.framework.kafka;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.edu.aitutor.framework.log.ErrorAlertAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.ArrayDeque;
import java.util.Deque;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kafka 可用性探针的状态机：抖动不告警、连续失败只告警一次、恢复留痕。
 * 探测结果由子类编排，单测不连真实 Kafka。
 */
class KafkaAvailabilityMonitorTest {

    private ListAppender<ILoggingEvent> monitorSink;
    private ListAppender<ILoggingEvent> alertSink;
    private Logger monitorLogger;
    private Logger alertLogger;

    @BeforeEach
    void attachAppenders() {
        monitorLogger = (Logger) LoggerFactory.getLogger(KafkaAvailabilityMonitor.class);
        monitorSink = new ListAppender<>();
        monitorSink.start();
        monitorLogger.addAppender(monitorSink);

        alertLogger = (Logger) LoggerFactory.getLogger(ErrorAlertAppender.ALERT_LOGGER);
        alertSink = new ListAppender<>();
        alertSink.start();
        alertLogger.addAppender(alertSink);
    }

    @AfterEach
    void detachAppenders() {
        monitorLogger.detachAppender(monitorSink);
        alertLogger.detachAppender(alertSink);
    }

    @Test
    void transientFailureDoesNotAlert() {
        StubMonitor monitor = new StubMonitor(2, 300_000L);
        monitor.failNext();
        monitor.check();   // 第 1 次失败，未达阈值
        monitor.succeedNext();
        monitor.check();   // 恢复：计数清零

        assertThat(monitor.isDown()).isFalse();
        assertThat(monitor.currentFailures()).isZero();
        assertThat(monitorSink.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(alertSink.list).isEmpty();
    }

    @Test
    void consecutiveFailuresAlertOnce() {
        StubMonitor monitor = new StubMonitor(2, 300_000L);
        monitor.failNext();
        monitor.failNext();
        monitor.check();
        monitor.check();

        assertThat(monitor.isDown()).isTrue();
        assertThat(monitorSink.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("Kafka 不可达"));
        assertThat(alertSink.list).hasSize(1);
        assertThat(alertSink.list.get(0).getFormattedMessage()).contains("Kafka 不可达");
    }

    @Test
    void repeatedFailureWithinAlertIntervalDoesNotRepeatAlert() {
        StubMonitor monitor = new StubMonitor(1, 300_000L);
        monitor.failNext();
        monitor.check();   // 达到阈值，告警
        monitor.failNext();
        monitor.check();   // 仍在冷却窗口
        monitor.failNext();
        monitor.check();

        assertThat(alertSink.list).hasSize(1);
        assertThat(monitorSink.list.stream().filter(event -> event.getLevel() == Level.ERROR)).hasSize(1);
    }

    @Test
    void recoveryLogsInterruption() {
        StubMonitor monitor = new StubMonitor(1, 300_000L);
        monitor.failNext();
        monitor.check();
        monitor.succeedNext();
        monitor.check();

        assertThat(monitor.isDown()).isFalse();
        assertThat(monitorSink.list).anyMatch(event -> event.getLevel() == Level.INFO
                && event.getFormattedMessage().contains("已恢复"));
    }

    @Test
    void contextCreatesMonitorWithDefaults() {
        new ApplicationContextRunner()
                .withBean(KafkaProperties.class)
                .withUserConfiguration(KafkaAvailabilityMonitor.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context).hasSingleBean(KafkaAvailabilityMonitor.class);
                });
    }

    /** probe 结果可编排，避免单测真的去连 Kafka */
    private static class StubMonitor extends KafkaAvailabilityMonitor {

        private final Deque<Boolean> results = new ArrayDeque<>();

        StubMonitor(int failureThreshold, long alertIntervalMs) {
            super(new KafkaProperties(), 1000, failureThreshold, alertIntervalMs);
        }

        void failNext() {
            results.addLast(false);
        }

        void succeedNext() {
            results.addLast(true);
        }

        @Override
        protected boolean probe() {
            return results.isEmpty() || results.removeFirst();
        }
    }
}
