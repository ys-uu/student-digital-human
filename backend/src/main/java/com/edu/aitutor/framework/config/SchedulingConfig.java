package com.edu.aitutor.framework.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.edu.aitutor.framework.log.MdcTaskDecorator;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 定时任务调度基础设施。
 *
 * <p>职责边界：
 * <ul>
 *   <li>开启 {@code @Scheduled}（启动类不再承担该职责）；</li>
 *   <li>注册自定义 {@link ThreadPoolTaskScheduler}，替换 Spring 默认的单线程调度器；
 *       默认单线程时一个阻塞任务会拖慢其它所有任务，属于规范中明确要求避免的坑点；</li>
 *   <li>由 {@code aitutor.scheduling.enabled} 控制总开关。</li>
 * </ul>
 *
 * <p>为什么用 {@code ThreadPoolTaskScheduler} 而不是 {@code ScheduledExecutorService}：
 * 前者是 Spring 生态内的 TaskScheduler 实现，能直接被 {@code @Scheduled} 使用，
 * 且自带线程命名、关闭等待策略等工程化参数；后者需要额外桥接。
 *
 * <p>多实例部署说明：本类只保证「单实例内」的线程隔离，
 * 不处理多实例重复执行问题——本轮私信清理任务清理的是本机内存中的连接，
 * 每个实例本就应该各自执行，无需分布式锁。
 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(SchedulingProperties.class)
@ConditionalOnProperty(
        prefix = "aitutor.scheduling",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class SchedulingConfig {

    private static final Logger log = LoggerFactory.getLogger(SchedulingConfig.class);

    /**
     * 调度线程池。
     *
     * <p>参数全部来自 {@code aitutor.scheduling.*}：
     * <ul>
     *   <li>{@code pool-size}：并发执行的调度任务数；</li>
     *   <li>{@code thread-name-prefix}：线程名，日志中可一眼看出是调度线程；</li>
     *   <li>{@code await-termination-seconds}：停机时等待在跑任务结束，避免任务被硬切。</li>
     * </ul>
     */
    @Bean
    public ThreadPoolTaskScheduler taskScheduler(SchedulingProperties properties) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(Math.max(1, properties.getPoolSize()));
        scheduler.setThreadNamePrefix(properties.getThreadNamePrefix());
        scheduler.setDaemon(false);
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(Math.max(0, properties.getAwaitTerminationSeconds()));
        // 定时任务没有 HTTP 入口：装饰器在每次执行时 getOrGenerate，结束后 finally 清理。
        // 不能在注册时复制一次空 MDC 反复复用，否则每次执行 traceId 都为空或串号。
        scheduler.setTaskDecorator(new MdcTaskDecorator());
        // 异常兜底：任务自身已 try-catch，这里再兜一层并记录 error 日志。
        // 不能静默吞掉——规范 9.1 / PPT P17 要求异常必须「留痕、可告警」，
        // 否则任务里漏掉的异常会彻底消失，事后无法排查。
        scheduler.setErrorHandler(throwable ->
                log.error("调度任务执行出现未捕获异常：{}", throwable.getMessage(), throwable));
        return scheduler;
    }
}