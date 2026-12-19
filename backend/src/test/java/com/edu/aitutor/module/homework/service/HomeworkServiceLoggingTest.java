package com.edu.aitutor.module.homework.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Import;
import com.edu.aitutor.module.homework.dto.HomeworkForms.QuestionForm;
import com.edu.aitutor.module.homework.mapper.HomeworkQuestionMapper;
import com.edu.aitutor.module.homework.mapper.SharedQuestionMapper;
import com.edu.aitutor.module.homework.dto.HomeworkForms.Answer;
import com.edu.aitutor.module.homework.dto.HomeworkForms.SharedCopy;
import com.edu.aitutor.module.homework.mapper.HomeworkMapper;
import com.edu.aitutor.module.homework.mapper.HomeworkSubmissionMapper;
import com.edu.aitutor.module.homework.mapper.HomeworkWrongMapper;
import com.edu.aitutor.module.homework.model.HomeworkData;
import com.edu.aitutor.module.homework.model.QuestionBankScope;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

class HomeworkServiceLoggingTest {
    private List<String> captureInfo(Class<?> type, Runnable action) {
        var logger = (Logger) LoggerFactory.getLogger(type);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
            assertTrue(appender.list.stream().noneMatch(e -> e.getFormattedMessage().contains("synthetic-private")));
            return appender.list.stream().filter(e -> e.getLevel() == Level.INFO)
                    .map(ILoggingEvent::getFormattedMessage).toList();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void copyLogsStartAndSummaryIncludingDuplicates() {
        var shared = mock(SharedQuestionMapper.class);
        when(shared.available(List.of(9L))).thenReturn(1L);
        when(shared.copy(QuestionBankScope.of(8L, false), 9L)).thenReturn(1);
        var json = JsonMapper.builder().build();
        var service = new HomeworkQuestionService(mock(HomeworkQuestionMapper.class), mock(HomeworkAccess.class),
                new HomeworkViewAssembler(json), json, mock(jakarta.validation.Validator.class), shared);
        var logs = captureInfo(HomeworkQuestionService.class,
                () -> service.copyShared(7L, new SharedCopy(8L, false, List.of(9L, 9L))));
        assertEquals(2, logs.size());
        assertEquals("开始全科题库选题 courseId=8 customCourse=false teacherId=7 requestedCount=2", logs.get(0));
        assertTrue(logs.get(1).startsWith("全科题库选题完成 courseId=8 customCourse=false teacherId=7 requestedCount=2 copied=1 skipped=1 costMs="));
    }

    @Test
    void practiceLogsOriginAndTargetWithoutAnswer() {
        var mapper = mock(HomeworkWrongMapper.class);
        when(mapper.source(7L, 8L)).thenReturn(mock(HomeworkData.WrongItem.class));
        when(mapper.practice(7L, 8L, true, 20)).thenReturn(List.of(new HomeworkData.Question(
                9L, 1L, null, 1, 1, "synthetic-private-question", null, "synthetic-private-answer", null)));
        var service = new HomeworkWrongService(mapper, mock(HomeworkViewAssembler.class));
        var logs = captureInfo(HomeworkWrongService.class,
                () -> service.submitPractice(7L, 8L, 9L, "synthetic-private-answer"));
        assertEquals(List.of("错题练习完成 studentId=7 originQuestionId=8 questionId=9 correct=true"), logs);
    }

    @Test
    void answerAndSubmitLogOnlyJudgementsAndWholePaperCounts() {
        var homework = mock(HomeworkMapper.class);
        var submissions = mock(HomeworkSubmissionMapper.class);
        var access = mock(HomeworkAccess.class);
        var service = new StudentHomeworkWorkService(homework, submissions, mock(HomeworkWrongMapper.class),
                access, mock(HomeworkViewAssembler.class));
        when(submissions.submission(42L)).thenReturn(new HomeworkData.Submission(
                42L, 8L, 7L, null, 1, null, null, null, null, null, 0, null));
        when(access.student(eq(8L), eq(7L), any())).thenReturn(new HomeworkData.Assignment(
                8L, 1L, null, 2L, null, null, null, 1, null, LocalDateTime.MAX, null, 0, 1));
        when(homework.items(8L)).thenReturn(IntStream.rangeClosed(1, 4).mapToObj(i -> new HomeworkData.Item(
                i, null, i == 3 ? 5 : 1, 1, "synthetic-private-question", null, "A", null, BigDecimal.TEN, i, 0)).toList());
        var draft = new HomeworkData.Response(11L, 1L, "synthetic-private-answer", null, null);
        when(submissions.answers(42L)).thenReturn(List.of(draft));
        var logs = captureInfo(StudentHomeworkWorkService.class, () -> {
            service.answer(7L, 42L, new Answer(1L, draft.userAnswer(), null, null, 0));
            service.answer(7L, 42L, new Answer(1L, draft.userAnswer(), null, null, 1));
            when(submissions.answers(42L)).thenReturn(List.of(
                    new HomeworkData.Response(11L, 1L, draft.userAnswer(), 0, BigDecimal.ZERO),
                    new HomeworkData.Response(12L, 2L, "A", null, null),
                    new HomeworkData.Response(13L, 3L, "synthetic-private-essay", null, null),
                    new HomeworkData.Response(14L, 4L, " ", null, null)));
            service.submit(7L, 42L, List.of());
        });
        assertEquals(List.of(
                "记录作答成功 submissionId=42 questionId=1 studentId=7 isFinal=0 correct=null",
                "记录作答成功 submissionId=42 questionId=1 studentId=7 isFinal=1 correct=0",
                "提交作业成功 homeworkId=8 submissionId=42 studentId=7 objectiveScore=10 wrongCount=1 pendingCount=1"), logs);
    }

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
