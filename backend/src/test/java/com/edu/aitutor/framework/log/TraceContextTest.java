package com.edu.aitutor.framework.log;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TraceContext} 单元测试：生成规则、读写清理，以及 Runnable/Callable 跨线程包装。
 */
class TraceContextTest {

    @AfterEach
    void tearDown() {
        TraceContext.clear();
    }

    @Test
    void generate_returns16CharHexAndUnique() {
        String first = TraceContext.generate();
        String second = TraceContext.generate();

        assertEquals(16, first.length());
        assertTrue(first.matches("[0-9a-f]{16}"));
        assertNotEquals(first, second);
    }

    @Test
    void set_get_clear_roundTrip() {
        assertNull(TraceContext.get());

        TraceContext.set("trace-1");
        assertEquals("trace-1", TraceContext.get());

        TraceContext.clear();
        assertNull(TraceContext.get());
    }

    @Test
    void set_nullClearsValue() {
        TraceContext.set("trace-2");
        TraceContext.set(null);
        assertNull(TraceContext.get());
    }

    @Test
    void getOrGenerate_generatesWhenAbsentAndReusesWhenPresent() {
        String generated = TraceContext.getOrGenerate();
        assertEquals(16, generated.length());
        assertEquals(generated, TraceContext.get());

        // 已存在时沿用，不重新生成
        assertEquals(generated, TraceContext.getOrGenerate());
    }

    @Test
    void wrapRunnable_propagatesTraceIdToWorkerThread() throws Throwable {
        TraceContext.set("captured-id");
        AtomicReference<String> seen = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable wrapped = TraceContext.wrap(() -> {
            seen.set(TraceContext.get());
            assertEquals("captured-id", TraceContext.get());
        });
        Thread worker = new Thread(() -> {
            try {
                wrapped.run();
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        worker.start();
        worker.join();

        if (failure.get() != null) {
            throw failure.get();
        }
        assertEquals("captured-id", seen.get());
        // 调用线程的上下文不受影响
        assertEquals("captured-id", TraceContext.get());
    }

    @Test
    void wrapRunnable_generatesWhenNoContextAndClearsAfter() throws Throwable {
        AtomicReference<String> seen = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable wrapped = TraceContext.wrap(() -> {
            seen.set(TraceContext.getOrGenerate());
        });
        Thread worker = new Thread(wrapped);
        worker.setUncaughtExceptionHandler((t, ex) -> failure.set(ex));
        worker.start();
        worker.join();

        if (failure.get() != null) {
            throw failure.get();
        }
        assertEquals(16, seen.get().length());
        // 工作线程结束后 MDC 已清理：再跑一个空任务时应拿到新值
        AtomicReference<String> second = new AtomicReference<>();
        Runnable nextTask = TraceContext.wrap(() -> {
            second.set(TraceContext.get());
        });
        Thread reused = new Thread(nextTask);
        reused.start();
        reused.join();
        assertNotEquals(seen.get(), second.get());
    }

    @Test
    void wrapRunnable_clearsEvenWhenTaskThrows() {
        Runnable wrapped = TraceContext.wrap((Runnable) () -> {
            throw new IllegalStateException("boom");
        });
        // 在当前线程执行，便于验证 finally 清理
        assertThrows(IllegalStateException.class, wrapped::run);
        assertNull(TraceContext.get());
    }

    @Test
    void wrapCallable_returnsValueAndPropagatesTraceId() throws Exception {
        TraceContext.set("callable-id");
        Callable<String> callable = TraceContext.wrap(() -> {
            assertEquals("callable-id", TraceContext.get());
            return "result";
        });

        assertEquals("result", callable.call());
        assertNull(TraceContext.get());
    }

    @Test
    void wrapCallable_generatesWhenAbsentAndClearsOnError() {
        Callable<String> callable = TraceContext.wrap((Callable<String>) () -> {
            String traceId = TraceContext.get();
            assertEquals(16, traceId.length());
            throw new IllegalArgumentException("bad");
        });

        assertThrows(IllegalArgumentException.class, callable::call);
        assertNull(TraceContext.get());
    }
}
