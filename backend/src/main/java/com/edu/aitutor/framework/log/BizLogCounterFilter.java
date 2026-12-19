package com.edu.aitutor.framework.log;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import org.slf4j.Marker;

/**
 * 统计业务日志条数的 Logback 过滤器。
 *
 * <p>只统计 {@code com.edu.aitutor.module.*} 下 INFO 及以上的日志——即各业务模块自己打的
 * 成功/关键动作日志；框架、安全、全局异常处理器等基础组件的日志不计入，避免“随便打了行
 * 框架日志就算合规”的误判。</p>
 *
 * <p>注册在 logback-spring.xml 中，先于级别过滤执行，开销是一次字符串前缀比较。</p>
 */
public class BizLogCounterFilter extends TurboFilter {

    private static final String BIZ_PACKAGE_PREFIX = "com.edu.aitutor.module.";

    @Override
    public FilterReply decide(Marker marker, Logger logger, Level level, String format,
                              Object[] params, Throwable throwable) {
        if (level != null && level.isGreaterOrEqual(Level.INFO)
                && logger.getName().startsWith(BIZ_PACKAGE_PREFIX)) {
            BizLogGuard.mark();
        }
        return FilterReply.NEUTRAL;
    }
}
