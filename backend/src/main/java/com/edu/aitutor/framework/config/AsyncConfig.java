package com.edu.aitutor.framework.config;

import com.edu.aitutor.framework.log.MdcTaskDecorator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务基础设施：开启 @EnableAsync，并注册日志专用线程池。
 *
 * <p>操作日志与业务接口隔离：日志写入走独立线程池，队列满时丢弃最老的日志任务，
 * 绝不占用或阻塞业务线程（因此不使用 CallerRunsPolicy）。
 *
 * <p>traceId 传递统一通过 {@link MdcTaskDecorator}，不在本类内联 MDC 复制逻辑。
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean("logExecutor")
    public ThreadPoolTaskExecutor logExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("op-log-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardOldestPolicy());
        // 把提交任务的 traceId 带到异步线程，否则操作日志写入时 traceId 为空，链路断掉
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }
}
