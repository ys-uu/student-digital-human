package com.edu.aitutor.framework.schedule;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 定时任务退避：连续失败按 2 的幂拉长间隔、成功立即恢复、日志只在退避边界打一行。
 */
class ScheduledTaskGuardTest {

    private static final String TASK = "course-feature-refresh";

    private MutableClock clock;
    private ScheduledTaskGuard guard;
    private ListAppender<ILoggingEvent> appender;
    private Logger guardLogger;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(1_700_000_000_000L);
        // 基数 1s、上限 4s，断言好读
        guard = new ScheduledTaskGuard(clock, 1000, 4000);
        guardLogger = (Logger) LoggerFactory.getLogger(ScheduledTaskGuard.class);
        appender = new ListAppender<>();
        appender.start();
        guardLogger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        guardLogger.detachAppender(appender);
    }

    @Test
    void normalRunIsAlwaysAllowed() {
        assertThat(guard.allow(TASK)).isTrue();
        assertThat(guard.allow(TASK)).isTrue();
        assertThat(guard.consecutiveFailures(TASK)).isZero();
    }

    @Test
    void firstFailureCooldownEqualsBase() {
        guard.recordFailure(TASK, "刷新失败", error());

        assertThat(guard.allow(TASK)).isFalse();
        clock.advance(999);
        assertThat(guard.allow(TASK)).isFalse();
        clock.advance(1);
        assertThat(guard.allow(TASK)).isTrue();
    }

    @Test
    void consecutiveFailuresBackOffExponentially() {
        guard.recordFailure(TASK, "刷新失败", error());
        clock.advance(1000);
        assertThat(guard.allow(TASK)).isTrue();

        // 第二次失败：2s
        guard.recordFailure(TASK, "刷新失败", error());
        clock.advance(1999);
        assertThat(guard.allow(TASK)).isFalse();
        clock.advance(1);
        assertThat(guard.allow(TASK)).isTrue();

        // 第三次失败：4s（已是上限）
        guard.recordFailure(TASK, "刷新失败", error());
        clock.advance(3999);
        assertThat(guard.allow(TASK)).isFalse();
        clock.advance(1);
        assertThat(guard.allow(TASK)).isTrue();

        // 第四次失败仍是 4s，不会无限增长
        guard.recordFailure(TASK, "刷新失败", error());
        clock.advance(4000);
        assertThat(guard.allow(TASK)).isTrue();
        assertThat(guard.consecutiveFailures(TASK)).isEqualTo(4);
    }

    @Test
    void successResetsBackoffImmediately() {
        guard.recordFailure(TASK, "刷新失败", error());
        guard.recordFailure(TASK, "刷新失败", error());

        guard.recordSuccess(TASK);

        assertThat(guard.consecutiveFailures(TASK)).isZero();
        assertThat(guard.allow(TASK)).isTrue();
        // 恢复后再次失败，从基数重新开始
        guard.recordFailure(TASK, "刷新失败", error());
        clock.advance(1000);
        assertThat(guard.allow(TASK)).isTrue();
    }

    @Test
    void firstFailureLogsStackAndLaterOnesDoNot() {
        guard.recordFailure(TASK, "刷新课程实时特征失败", error());
        guard.recordFailure(TASK, "刷新课程实时特征失败", error());

        assertThat(appender.list).hasSize(2);
        ILoggingEvent first = appender.list.get(0);
        assertThat(first.getLevel()).isEqualTo(Level.WARN);
        assertThat(first.getThrowableProxy()).isNotNull();
        assertThat(first.getFormattedMessage()).contains(TASK, "rootCause", "sqlState", "Communications link failure");

        ILoggingEvent second = appender.list.get(1);
        assertThat(second.getLevel()).isEqualTo(Level.WARN);
        // 第二次只留摘要，不再重复整段堆栈
        assertThat(second.getThrowableProxy()).isNull();
        assertThat(second.getFormattedMessage()).contains("连续失败 2 次");
    }

    @Test
    void skippedRoundsAreSilentAtWarnLevel() {
        guard.recordFailure(TASK, "刷新失败", error());
        appender.list.clear();

        assertThat(guard.allow(TASK)).isFalse();
        assertThat(guard.allow(TASK)).isFalse();

        assertThat(appender.list).noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.WARN));
    }

    @Test
    void successAfterFailureLogsRecovery() {
        guard.recordFailure(TASK, "刷新失败", error());
        clock.advance(1000);
        appender.list.clear();

        guard.recordSuccess(TASK);

        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.INFO);
        assertThat(event.getFormattedMessage()).contains("恢复", "连续失败 1 次");
    }

    @Test
    void tasksAreIsolated() {
        guard.recordFailure(TASK, "刷新失败", error());

        assertThat(guard.allow("other-task")).isTrue();
        assertThat(guard.consecutiveFailures("other-task")).isZero();
    }

    /** 模拟 MyBatis 包装过的连接故障：根因要落到底层，而不是 MyBatisSystemException */
    private static RuntimeException error() {
        return new DataAccessResourceFailureException("Failed to obtain JDBC Connection",
                new java.sql.SQLException("Communications link failure", "08S01"));
    }

    /** 可推进的时钟，避免测试里 sleep */
    private static final class MutableClock extends Clock {
        private long millis;

        private MutableClock(long millis) {
            this.millis = millis;
        }

        private void advance(long delta) {
            millis += delta;
        }

        @Override
        public long millis() {
            return millis;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
