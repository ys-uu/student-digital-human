package com.edu.aitutor.module.course;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CourseSearchCanalConsumerTest {
    @Test
    void duplicateCourseEventsAreAppliedIdempotentlyByMysqlCurrentState() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseSearchService search = mock(CourseSearchService.class);
        CourseSearchCanalConsumer consumer = consumer(mapper, search);

        consumer.onMessage("""
                {"database":"ai_tutor","table":"teacher_custom_course","type":"UPDATE",
                 "data":[{"id":42}]}
                """);
        consumer.onMessage("""
                {"database":"ai_tutor","table":"teacher_custom_course","type":"UPDATE",
                 "data":[{"id":42}]}
                """);

        verify(search, times(2)).synchronizeFromMysql(42L);
    }

    @Test
    void teacherChangesRefreshEveryRelatedCourse() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseSearchService search = mock(CourseSearchService.class);
        when(mapper.courseIdsForTeacher(7L)).thenReturn(List.of(42L, 43L));
        CourseSearchCanalConsumer consumer = consumer(mapper, search);

        consumer.onMessage("""
                {"database":"ai_tutor","table":"sys_user","type":"UPDATE",
                 "data":[{"id":7,"real_name":"新教师姓名","status":1}]}
                """);

        verify(search).synchronizeFromMysql(42L);
        verify(search).synchronizeFromMysql(43L);
    }

    @Test
    void deleteEventsAreNotIgnoredAndWriteFailuresPropagateForRetry() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseSearchService search = mock(CourseSearchService.class);
        doThrow(new RestClientException("Elasticsearch unavailable"))
                .doNothing().when(search).synchronizeFromMysql(42L);
        CourseSearchCanalConsumer consumer = consumer(mapper, search);
        String deleteEvent = """
                {"database":"ai_tutor","table":"teacher_custom_course","type":"DELETE",
                 "data":[{"id":42}]}
                """;

        assertThrows(RestClientException.class, () -> consumer.onMessage(deleteEvent));
        consumer.onMessage(deleteEvent);

        verify(search, times(2)).synchronizeFromMysql(42L);
    }

    @Test
    void malformedRelevantEventsFailInsteadOfBeingAcknowledged() {
        CourseSearchCanalConsumer consumer = consumer(mock(CourseMapper.class), mock(CourseSearchService.class));

        assertThrows(IllegalArgumentException.class, () -> consumer.onMessage("""
                {"database":"ai_tutor","table":"teacher_custom_course","type":"UPDATE","data":[{}]}
                """));
    }

    @Test
    void unrelatedTeacherLoginUpdatesDoNotReindexCourses() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseSearchService search = mock(CourseSearchService.class);
        CourseSearchCanalConsumer consumer = consumer(mapper, search);

        consumer.onMessage("""
                {"database":"ai_tutor","table":"sys_user","type":"UPDATE",
                 "data":[{"id":7,"last_login_at":"2026-01-01"}],
                 "old":[{"last_login_at":"2025-12-31"}]}
                """);

        verify(search, times(0)).synchronizeFromMysql(7L);
    }

    private CourseSearchCanalConsumer consumer(CourseMapper mapper, CourseSearchService search) {
        return new CourseSearchCanalConsumer(mapper, search, new ObjectMapper(),
                mock(KafkaListenerEndpointRegistry.class));
    }
}
