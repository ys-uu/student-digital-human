package com.edu.aitutor.framework.log;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.concurrent.Callable;

/**
 * 全链路 traceId 的唯一读写入口。
 *
 * <p>所有模块（Filter、线程池、定时任务、Kafka 收发、操作日志）都只通过本类访问
 * traceId，业务代码禁止直接调用 {@link MDC#put} 或自行编号，避免同一操作出现多个 ID。
 *
 * <p>底层仍基于 SLF4J 的 {@link MDC}，日志 pattern 用 {@code %X{traceId}} 输出；
 * 本类在其之上统一了生成规则与跨线程传递方式。
 *
 * <p>线程池与调度线程的线程会被复用，因此 {@link #wrap} 包装的任务在执行结束后必须
 * 在 {@code finally} 中 {@link #clear()}，否则上一个任务的 traceId 会串到下一个任务。
 */
public final class TraceContext {

    /** MDC 中的键名，日志 pattern 通过 %X{traceId} 引用 */
    public static final String KEY = "traceId";

    /** HTTP 请求头与 Kafka 消息头名称 */
    public static final String HEADER = "X-Trace-Id";

    /** 服务端生成 traceId 的固定长度 */
    private static final int GENERATED_LENGTH = 16;

    private TraceContext() {
    }

    /** 读取当前线程的 traceId；未设置时返回 {@code null} */
    public static String get() {
        return MDC.get(KEY);
    }

    /**
     * 读取当前 traceId；为空则生成一个新值并写入 MDC。
     * 适用于没有 HTTP 入口的场景（定时任务、独立调度线程）。
     */
    public static String getOrGenerate() { // 没有就造一个
        String traceId = MDC.get(KEY);
        if (traceId == null || traceId.isBlank()) {
            traceId = generate();
            MDC.put(KEY, traceId);
        }
        return traceId;
    }

    /** 显式设置当前线程的 traceId；传入 {@code null} 等价于清除 */
    public static void set(String traceId) {
        if (traceId == null) {
            MDC.remove(KEY);
        } else {
            MDC.put(KEY, traceId);
        }
    }

    /** 清除当前线程的 traceId */
    public static void clear() {
        MDC.remove(KEY);
    }

    /** 生成 16 位 traceId：UUID 去横线后取前 16 位（十六进制字符） */
    public static String generate() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, GENERATED_LENGTH);
    }

    /**
     * 包装异步任务：捕获提交时刻的 traceId，在任务执行线程上恢复。
     *
     * <p>提交时存在 traceId（如 HTTP 请求触发的异步落库）则原样传递；
     * 若提交时为空（如独立的定时任务）则在执行时生成新值。无论任务成功与否，结束后都清理 MDC。
     */
    public static Runnable wrap(Runnable task) {
        String captured = MDC.get(KEY);
        return () -> runWrapped(captured, task);
    }

    /** 包装带返回值的异步任务，语义与 {@link #wrap(Runnable)} 一致 */
    public static <T> Callable<T> wrap(Callable<T> task) {
        String captured = MDC.get(KEY);
        return () -> callWrapped(captured, task);
    }

    private static void runWrapped(String captured, Runnable task) {
        apply(captured);
        try {
            task.run();
        } finally {
            clear();
        }
    }

    private static <T> T callWrapped(String captured, Callable<T> task) throws Exception {
        apply(captured);
        try {
            return task.call();
        } finally {
            clear();
        }
    }

    private static void apply(String captured) {
        if (captured == null || captured.isBlank()) {
            getOrGenerate();
        } else {
            set(captured);
        }
    }
}
