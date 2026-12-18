package com.edu.aitutor.module.studystat.config;

import com.edu.aitutor.framework.log.MdcTaskDecorator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 报告生成专用线程池。
 *
 * <p>为什么不复用 logExecutor（LogAsyncConfig）：操作日志线程池语义是「审计落库」，
 * 报告生成是「业务计算」，混用会互相拖累——日志队列被报告计算占满时审计写入会失败。
 * 队列满直接拒绝并抛异常，由生成任务捕获后把任务标记为失败，前端可感知，不静默丢任务。</p>
 */
@Configuration
public class ReportAsyncConfig {

    @Bean("reportExecutor")
    public ThreadPoolTaskExecutor reportExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("report-gen-");
        // 拒绝即异常：任务标记失败并落 error_msg，前端轮询可见；禁止静默丢弃
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        // traceId 跟随任务进入异步线程，全链路日志不断线
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
