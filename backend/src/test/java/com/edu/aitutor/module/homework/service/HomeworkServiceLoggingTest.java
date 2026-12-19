package com.edu.aitutor.module.homework.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Import;
import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.mapper.HomeworkQuestionMapper;
import com.edu.aitutor.module.homework.mapper.SharedQuestionMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class HomeworkServiceLoggingTest {
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void batchSummarizesAcceptedAndRejectedRows(int failureCount) {
        var logger = (Logger) LoggerFactory.getLogger(HomeworkQuestionService.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try (var validation = Validation.buildDefaultValidatorFactory()) {
            var json = JsonMapper.builder().build();
            var service = new HomeworkQuestionService(mock(HomeworkQuestionMapper.class),
                    mock(HomeworkAccess.class), new HomeworkViewAssembler(json), json,
                    validation.getValidator(), mock(SharedQuestionMapper.class));
            var questions = IntStream.range(0, 2).mapToObj(index -> new QuestionForm(1, 2,
                    "synthetic-private-question", Map.of("A", "选项甲", "B", "选项乙"),
                    index < failureCount ? "synthetic-private-answer" : "A", null, null)).toList();

            var result = service.batch(7L, new Import(8L, false, questions));

            assertEquals(2 - failureCount, result.successCount());
            assertEquals(failureCount, result.failCount());
            var summaries = appender.list.stream()
                    .filter(event -> event.getFormattedMessage().startsWith("批量导入题目完成")).toList();
            assertEquals(1, summaries.size());
            var summary = summaries.get(0);
            assertEquals(Level.INFO, summary.getLevel());
            assertTrue(summary.getFormattedMessage().contains(
                    "totalCount=2 successCount=" + (2 - failureCount) + " failureCount=" + failureCount + " costMs="));
            var warnings = appender.list.stream().filter(event -> event.getLevel() == Level.WARN).toList();
            assertEquals(failureCount == 0 ? 0 : 1, warnings.size());
            if (!warnings.isEmpty()) {
                List<Integer> rows = IntStream.rangeClosed(1, failureCount).boxed().toList();
                assertTrue(warnings.get(0).getFormattedMessage().contains("rejectedRows=" + rows));
                assertNull(warnings.get(0).getThrowableProxy());
            }
            assertTrue(appender.list.stream()
                    .noneMatch(event -> event.getFormattedMessage().contains("synthetic-private-")));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void malformedOptionsRetainSafeStackAndFallback() {
        var logger = (Logger) LoggerFactory.getLogger(HomeworkViewAssembler.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var views = new HomeworkViewAssembler(JsonMapper.builder().build());

            assertNull(views.options(41L, "{\"A\":synthetic_private_option}"));

            assertEquals(1, appender.list.size());
            var event = appender.list.get(0);
            assertEquals(Level.WARN, event.getLevel());
            assertTrue(event.getFormattedMessage().contains("questionId=41"));
            var throwable = event.getThrowableProxy();
            assertNotNull(throwable);
            assertNull(throwable.getCause());
            assertTrue(throwable.getStackTraceElementProxyArray().length > 0);
            assertFalse(throwable.getMessage().contains("synthetic_private_option"));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
