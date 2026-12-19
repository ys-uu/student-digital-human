package com.edu.aitutor.module.privatechat.job;

import com.edu.aitutor.framework.config.SchedulingProperties;
import com.edu.aitutor.framework.schedule.ScheduledTaskGuard;
import com.edu.aitutor.module.privatechat.service.OnlineUserService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link PrivateChatScheduleJob} 的开关、退避与异常隔离测试。
 *
 * <p>不启动 Spring 容器，直接构造 Job，用内存 Fake 替代
 * {@link OnlineUserService}，验证：
 * <ul>
 *   <li>单任务开关关闭时业务方法不被调用；</li>
 *   <li>处于退避冷却期时业务方法不被调用；</li>
 *   <li>Service 抛异常时 Job 不向上抛（异常隔离）。</li>
 * </ul>
 */
class PrivateChatScheduleJobTest {

    /** 与生产一致的退避参数：15s 起、60s 封顶 */
    private static ScheduledTaskGuard newGuard() {
        return new ScheduledTaskGuard(15_000, 60_000);
    }

    @Test
    void doesNotRunWhenTaskDisabled() {
        RecordingOnlineUserService service = new RecordingOnlineUserService();
        SchedulingProperties properties = new SchedulingProperties();
        properties.getPrivateChat().getStaleSessionCleanup().setEnabled(false);

        PrivateChatScheduleJob job = new PrivateChatScheduleJob(service, properties, newGuard());
        job.evictStaleLocalSessions();

        assertFalse(service.invoked, "任务关闭时不应调用清理方法");
    }

    @Test
    void runsWhenTaskEnabled() {
        RecordingOnlineUserService service = new RecordingOnlineUserService();
        SchedulingProperties properties = new SchedulingProperties();
        properties.getPrivateChat().getStaleSessionCleanup().setEnabled(true);

        PrivateChatScheduleJob job = new PrivateChatScheduleJob(service, properties, newGuard());
        job.evictStaleLocalSessions();

        assertTrue(service.invoked, "任务开启时应调用清理方法");
    }

    @Test
    void skipsWhileBackingOff() {
        RecordingOnlineUserService service = new RecordingOnlineUserService();
        SchedulingProperties properties = new SchedulingProperties();
        ScheduledTaskGuard guard = newGuard();
        // 先制造一次失败：下一次尝试被推到 15s 之后，此刻必然处于冷却期
        guard.recordFailure(PrivateChatScheduleJob.CLEANUP_TASK, "模拟 Redis 不可用",
                new IllegalStateException("connection refused"));

        PrivateChatScheduleJob job = new PrivateChatScheduleJob(service, properties, guard);
        job.evictStaleLocalSessions();

        assertFalse(service.invoked, "退避期内应跳过执行，不再白跑");
    }

    @Test
    void swallowsServiceException() {
        ThrowingOnlineUserService service = new ThrowingOnlineUserService();
        SchedulingProperties properties = new SchedulingProperties();

        PrivateChatScheduleJob job = new PrivateChatScheduleJob(service, properties, newGuard());

        // 异常不得抛到调度线程，否则后续任务不再触发
        assertDoesNotThrow(job::evictStaleLocalSessions);
    }

    // ==================== 测试替身 ====================

    /** 记录是否被调用的 Fake。 */
    private static final class RecordingOnlineUserService extends OnlineUserService {

        private boolean invoked = false;

        RecordingOnlineUserService() {
            super(null);
        }

        @Override
        public StaleSessionCleanupResult evictStaleLocalSessions() {
            invoked = true;
            return new StaleSessionCleanupResult(true, 0, 0, 0L, null);
        }
    }

    /** 总是抛异常的 Fake。 */
    private static final class ThrowingOnlineUserService extends OnlineUserService {

        ThrowingOnlineUserService() {
            super(null);
        }

        @Override
        public StaleSessionCleanupResult evictStaleLocalSessions() {
            throw new IllegalStateException("模拟 Redis 不可用");
        }
    }
}