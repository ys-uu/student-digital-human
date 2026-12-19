package com.edu.aitutor.module.homework.controller;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.edu.aitutor.framework.log.TraceContext;
import com.edu.aitutor.framework.log.TraceIdFilter;
import com.edu.aitutor.module.homework.service.StudentHomeworkService;
import com.edu.aitutor.module.homework.service.StudentHomeworkWorkService;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HomeworkRequestAdviceTest {
    @Test
    void malformedWriteLogsOneSafeWarningWithTheResponseTrace() throws Exception {
        var controller = new StudentHomeworkController(mock(StudentHomeworkService.class),
                mock(StudentHomeworkWorkService.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new HomeworkRequestAdvice())
                .addFilters(new TraceIdFilter())
                .build();
        var logger = (Logger) LoggerFactory.getLogger(HomeworkRequestAdvice.class);
        var appender = new ListAppender<ILoggingEvent>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();
                super.append(event);
            }
        };
        appender.start();
        logger.addAppender(appender);
        try {
            mvc.perform(post("/api/v1/homeworks/submissions/42/answers")
                            .header(TraceContext.HEADER, "homework-input-test")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"question_id":"synthetic-private-answer","user_answer":"synthetic-private-answer"}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(1001))
                    .andExpect(header().string(TraceContext.HEADER, "homework-input-test"));

            mvc.perform(get("/api/v1/homeworks/invalid-id"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(1001));

            assertEquals(1, appender.list.size());
            var event = appender.list.get(0);
            assertEquals(Level.WARN, event.getLevel());
            assertEquals("homework-input-test", event.getMDCPropertyMap().get(TraceContext.KEY));
            assertEquals("作业参数校验失败 route=/api/v1/homeworks/submissions/{submissionId}/answers method=POST code=1001 field=- reason=请求体格式或字段类型错误",
                    event.getFormattedMessage());
            assertFalse(event.getFormattedMessage().contains("synthetic-private-answer"));
            assertNull(event.getThrowableProxy());

            mvc.perform(post("/api/v1/homeworks/synthetic-private-value/start"))
                    .andExpect(jsonPath("$.code").value(1001));
            mvc.perform(post("/api/v1/homeworks/0/start"))
                    .andExpect(jsonPath("$.code").value(1001));
            assertEquals(3, appender.list.size());
            String prefix = "作业参数校验失败 route=/api/v1/homeworks/{homeworkId}/start method=POST code=1001 field=homeworkId reason=";
            assertEquals(prefix + "参数类型错误", appender.list.get(1).getFormattedMessage());
            assertEquals(prefix + "参数约束校验失败", appender.list.get(2).getFormattedMessage());
            for (var warning : appender.list) {
                assertEquals(Level.WARN, warning.getLevel());
                assertNull(warning.getThrowableProxy());
            }
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
