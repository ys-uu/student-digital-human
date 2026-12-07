package com.edu.aitutor.framework.log;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 调度器与 traceId 集成测试：验证周期性任务每次执行都有非空且互不相同的 traceId，
 * 且单线程复用时任务之间不串号。不启动 Spring 容器，直接手动装配
 * {@link ThreadPoolTaskScheduler}。
 */
class SchedulingTraceTest {

    @Test
    void scheduledTask_getsFreshTraceIdEachRun() throws Exception {
        ThreadPoolTaskScheduler scheduler = newScheduler(1, "test-sched-");

        try {
            CountDownLatch latch = new CountDownLatch(2);
            CopyOnWriteArrayList<String> traceIds = new CopyOnWriteArrayList<>();

            scheduler.scheduleAtFixedRate(() -> {
                traceIds.add(TraceContext.get());
                latch.countDown();
            }, 100);

            assertTrue(latch.await(5, TimeUnit.SECONDS), "定时任务两次执行未在预期时间内完成");
            // 等待期间任务可能已执行超过两次，只校验前两次非空且不同
            assertTrue(traceIds.size() >= 2);
            assertNotNull(traceIds.get(0));
            assertNotNull(traceIds.get(1));
            assertNotEquals(traceIds.get(0), traceIds.get(1));
        } finally {
            scheduler.shutdown();
        }
    }

    @Test
    void reusedThread_doesNotLeakPreviousTraceId() throws Exception {
        ThreadPoolTaskScheduler scheduler = newScheduler(1, "test-sched-reuse-");

        try {
            CountDownLatch allDone = new CountDownLatch(2);
            CopyOnWriteArrayList<String> ids = new CopyOnWriteArrayList<>();
            Runnable task = () -> {
                ids.add(TraceContext.get());
                allDone.countDown();
            };

            // 单线程池：两个任务先后在同一线程执行，应各自生成不同 traceId，不串号
            scheduler.submit(task);
            scheduler.submit(task);

            assertTrue(allDone.await(5, TimeUnit.SECONDS));
            assertEquals(2, ids.size());
            assertNotNull(ids.get(0));
            assertNotNull(ids.get(1));
            assertNotEquals(ids.get(0), ids.get(1));
        } finally {
            scheduler.shutdown();
        }
    }

    private ThreadPoolTaskScheduler newScheduler(int poolSize, String prefix) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(poolSize);
        scheduler.setThreadNamePrefix(prefix);
        scheduler.setTaskDecorator(new MdcTaskDecorator());
        scheduler.initialize();
        return scheduler;
    }
}
