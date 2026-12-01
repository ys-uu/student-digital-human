package com.edu.aitutor.framework.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 定时任务调度基建。
 *
 * <p>Spring 默认的调度线程池只有 1 个线程，多个 Job 会互相阻塞（例如画像 Job 跑 5 分钟，
 * 提醒扫描 Job 只能干等）。这里显式声明一个名为 taskScheduler 的线程池，
 * @Scheduled 会自动绑定到该 Bean 上。</p>
 *
 * <p>线程池大小通过 job.scheduler.pool-size 外置，便于压测与演示调整。</p>
 */
@Slf4j
@Configuration
public class ScheduleConfig {

    @Value("${job.scheduler.pool-size:8}")
    private int poolSize;

    @Bean(name = "taskScheduler")
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(poolSize);
        scheduler.setThreadNamePrefix("sched-");
        // 取消的任务从队列移除，避免长期累积
        scheduler.setRemoveOnCancelPolicy(true);
        // 关闭时等待已触发的任务执行完，避免数据写一半被中断
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.setDaemon(true);
        // 任一任务抛异常只记录日志，不影响线程池后续调度
        scheduler.setErrorHandler(t -> log.error("[定时任务] 执行异常: {}", t.getMessage(), t));
        log.info("[定时任务] 调度线程池初始化完成，poolSize={}", poolSize);
        return scheduler;
    }
}
