package com.edu.aitutor.framework.log;

import org.springframework.core.task.TaskDecorator;

/**
 * 公共 MDC 任务装饰器：把提交任务时刻的 traceId 传递到执行线程。
 *
 * <p>所有线程池 / 调度器统一装配本装饰器，不再各自内联 MDC 复制逻辑。具体的捕获、
 * 恢复、缺失时生成与 {@code finally} 清理全部委托 {@link TraceContext#wrap(Runnable)}：
 * <ul>
 *   <li>由 HTTP 请求触发的异步任务：沿用请求的 traceId；</li>
 *   <li>无 HTTP 入口的定时任务：执行时生成新 traceId，结束后清理。</li>
 * </ul>
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        return TraceContext.wrap(runnable);
    }
}
