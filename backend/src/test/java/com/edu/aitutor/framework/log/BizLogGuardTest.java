package com.edu.aitutor.framework.log;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 业务日志计数：只有 module 包下 INFO 及以上才计数，框架日志与 DEBUG 不计。
 */
class BizLogGuardTest {

    private final BizLogCounterFilter filter = new BizLogCounterFilter();

    @AfterEach
    void tearDown() {
        BizLogGuard.clear();
    }

    @Test
    void countsInfoFromBusinessModule() {
        BizLogGuard.reset();
        filter.decide(null, logger("com.edu.aitutor.module.rbac.service.RbacServiceImpl"),
                Level.INFO, "角色创建成功", null, null);

        assertEquals(1, BizLogGuard.count());
    }

    @Test
    void ignoresFrameworkLoggerAndDebugLevel() {
        BizLogGuard.reset();
        filter.decide(null, logger("com.edu.aitutor.framework.web.ClientIpUtil"), Level.INFO, "x", null, null);
        filter.decide(null, logger("com.edu.aitutor.module.rbac.service.RbacServiceImpl"),
                Level.DEBUG, "x", null, null);

        assertEquals(0, BizLogGuard.count());
    }

    @Test
    void clearRemovesThreadLocal() {
        BizLogGuard.reset();
        BizLogGuard.mark();
        BizLogGuard.clear();

        assertEquals(0, BizLogGuard.count());
    }

    private Logger logger(String name) {
        return (Logger) LoggerFactory.getLogger(name);
    }
}
