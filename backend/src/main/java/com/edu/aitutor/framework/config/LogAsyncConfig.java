package com.edu.aitutor.framework.config;

import com.edu.aitutor.framework.log.MdcTaskDecorator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 日志专用异步基础设施：注册操作日志线程池，并在本类开启 {@code @EnableAsync}（全局异步开关）。
 * 其它用途的线程池请另建配置类，不要往这里堆，避免本类变成“什么异步都管”的大杂烩。
 *
 * <p>操作日志与业务接口隔离：日志写入走独立线程池，绝不占用或阻塞业务线程。
 * 队列满时使用 AbortPolicy 抛出拒绝异常，由切面捕获后写兜底文件——
 * 不用 DiscardOldestPolicy，是因为静默丢弃最老的审计记录等于审计缺口。
 *
 * <p>traceId 传递统一通过 {@link MdcTaskDecorator}，不在本类内联 MDC 复制逻辑。
 */
@Configuration
@EnableAsync
public class LogAsyncConfig {

    @Bean("logExecutor")
    public ThreadPoolTaskExecutor logExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("op-log-");
        // 拒绝即抛异常，由 OperationLogAspect 捕获并写兜底文件；禁止静默丢弃审计记录
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        // 把提交任务的 traceId 带到异步线程，否则操作日志写入时 traceId 为空，链路断掉
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }
}
