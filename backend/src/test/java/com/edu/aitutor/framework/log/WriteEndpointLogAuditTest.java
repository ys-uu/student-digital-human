package com.edu.aitutor.framework.log;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 启动审计输出：按 Controller 汇总，一个 Controller 一行，避免整行日志过长。
 */
class WriteEndpointLogAuditTest {

    @Test
    void printsOneLinePerController() throws Exception {
        RequestMappingHandlerMapping mapping = mock(RequestMappingHandlerMapping.class);
        HandlerMethod create = new HandlerMethod(new DemoController(),
                DemoController.class.getDeclaredMethod("create"));
        HandlerMethod remove = new HandlerMethod(new DemoController(),
                DemoController.class.getDeclaredMethod("remove"));
        RequestMappingInfo createInfo = RequestMappingInfo.paths("/api/v1/demo")
                .methods(RequestMethod.POST).build();
        RequestMappingInfo removeInfo = RequestMappingInfo.paths("/api/v1/demo/{id}")
                .methods(RequestMethod.DELETE).build();
        when(mapping.getHandlerMethods()).thenReturn(Map.of(createInfo, create, removeInfo, remove));

        Logger logger = (Logger) LoggerFactory.getLogger(WriteEndpointLogAudit.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            new WriteEndpointLogAudit(mapping).run(null);
        } finally {
            logger.detachAppender(appender);
        }

        assertEquals(2, appender.list.size());
        assertEquals("ERROR", appender.list.get(0).getLevel().toString());
        assertTrue(appender.list.get(1).getFormattedMessage()
                .contains("DemoController（2）：DELETE /api/v1/demo/{id} -> remove；POST /api/v1/demo -> create"));
    }

    static class DemoController {
        public void create() {
        }

        public void remove() {
        }
    }
}
