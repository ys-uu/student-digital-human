package com.edu.aitutor.framework.log;

/**
 * 业务日志计数：记录当前请求线程内已输出的业务日志条数。
 *
 * <p>由 {@link BizLogCounterFilter} 在日志事件产生时自增，写接口切面在方法成功返回前读取；
 * 计数为 0 说明该接口虽然落库了操作审计，但一条业务日志都没打，按规范判为不合规。</p>
 */
public final class BizLogGuard {

    private static final ThreadLocal<Integer> COUNT = ThreadLocal.withInitial(() -> 0);

    private BizLogGuard() {
    }

    /** 请求进入前清零，避免线程复用导致上一请求的计数残留 */
    public static void reset() {
        COUNT.set(0);
    }

    /** 业务日志输出时自增 */
    public static void mark() {
        COUNT.set(COUNT.get() + 1);
    }

    public static int count() {
        return COUNT.get();
    }

    /** 请求结束后清理，避免线程池泄漏 */
    public static void clear() {
        COUNT.remove();
    }
}
