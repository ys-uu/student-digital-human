package com.edu.aitutor.module.course;

import com.edu.aitutor.module.course.CourseData.CourseIndexDocument;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;

class CourseSearchServiceTest {
    @Test
    void canalModeDisablesTheApplicationDirectWriteListener() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseSearchService service = new CourseSearchService(mapper, RestClient.builder(),
                new ObjectMapper(), "http://localhost:9200", "teacher-custom-course-v1", "canal");

        service.synchronizePublication(new CoursePublicationChanged(42L));

        verifyNoInteractions(mapper);
    }

    @Test
    void startupContinuesAfterBulkItemFailureAndRetriesOnSearch() {
        String baseUrl = "http://localhost:9200";
        String index = "teacher-custom-course-v1";
        CourseMapper mapper = mock(CourseMapper.class);
        when(mapper.publishedCoursesForIndex())
                .thenReturn(List.of(new CourseIndexDocument("42", "机器学习", 1, "计算机学院", "机器学习入门", "王老师")));
        PublishedCourse course = new PublishedCourse("42", "机器学习", 1, "计算机学院", new BigDecimal("3.0"),
                "机器学习入门", "王老师", 0, 7, false, false, false);
        when(mapper.searchResults(9L, List.of("42"))).thenReturn(List.of(course));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        server.expect(requestTo(baseUrl + "/" + index + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("机器学习")))
                .andRespond(withSuccess("""
                        {"errors":true,"items":[{"index":{"_id":"42","status":400,
                        "error":{"type":"mapper_parsing_exception","reason":"failed to parse field"}}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        server.expect(requestTo(baseUrl + "/" + index + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"errors\":false,\"items\":[{\"index\":{\"status\":201}}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(baseUrl + "/" + index + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"hits":{"total":{"value":1},"hits":[{"_id":"42","_score":1.0}]}}
                        """, MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, builder, new ObjectMapper(), baseUrl, index);
        service.initializeOnStartup();
        var result = service.search(9L, "机器学习", 1, 0, 20);

        assertEquals(1, result.total());
        assertEquals("42", result.results().get(0).course().id());
        server.verify();
    }

    @Test
    void createsIndexBackfillsAndReturnsMysqlCourseInEsRankOrder() {
        String baseUrl = "http://localhost:9200";
        String index = "teacher-custom-course-v1";
        CourseMapper mapper = mock(CourseMapper.class);
        when(mapper.publishedCoursesForIndex())
                .thenReturn(List.of(new CourseIndexDocument("42", "机器学习", 1, "计算机学院", "机器学习入门", "王老师")));
        PublishedCourse course = new PublishedCourse("42", "机器学习", 1, "计算机学院", new BigDecimal("3.0"),
                "机器学习入门", "王老师", 0, 7, false, false, false);
        when(mapper.searchResults(9L, List.of("42"))).thenReturn(List.of(course));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(NOT_FOUND));
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(baseUrl + "/" + index + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"errors\":false,\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(baseUrl + "/" + index + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"fuzziness\":\"AUTO:1,3\"")))
                .andRespond(withSuccess("{\"hits\":{\"total\":{\"value\":1,\"relation\":\"eq\"},\"hits\":["
                        + "{\"_id\":\"42\",\"_score\":3.25,\"highlight\":{\"courseName\":[\""
                        + (char) 0xE000 + "机器学习" + (char) 0xE001 + "\"]}}]}}", MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, builder, new ObjectMapper(), baseUrl, index);
        var result = service.search(9L, "机器学习", 1, 0, 20);

        assertEquals(1, result.total());
        assertEquals(1, result.results().size());
        assertEquals("42", result.results().get(0).course().id());
        assertEquals(3.25, result.results().get(0).score());
        assertTrue(result.results().get(0).highlights().get(0).segments().get(0).matched());
        server.verify();
    }

    @Test
    void suggestionsUsePrefixAndFuzzyQueriesAndOnlyReturnPublishedMysqlCourses() {
        String baseUrl = "http://localhost:9200";
        String index = "teacher-custom-course-v1";
        CourseMapper mapper = mock(CourseMapper.class);
        when(mapper.publishedCoursesForIndex())
                .thenReturn(List.of(new CourseIndexDocument("42", "机器学习导论", 1, "计算机学院", null, "王老师")));
        when(mapper.searchResults(9L, List.of("42", "43"))).thenReturn(List.of(new PublishedCourse(
                "42", "机器学习导论", 1, "计算机学院", new BigDecimal("3.0"), null, "王老师",
                0, 0, false, false, false)));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        server.expect(requestTo(baseUrl + "/" + index + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"errors\":false,\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(baseUrl + "/" + index + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"match_phrase_prefix\"")))
                .andExpect(content().string(containsString("\"fuzziness\":\"AUTO:1,3\"")))
                .andRespond(withSuccess("""
                        {"hits":{"hits":[
                          {"_id":"42","_source":{"courseName":"机器学习导论"}},
                          {"_id":"43","_source":{"courseName":"已下架课程"}}
                        ]}}
                        """, MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, builder, new ObjectMapper(), baseUrl, index);

        assertEquals(List.of("机器学习导论"), service.suggest(9L, "机器学", 1));
        server.verify();
    }

    @Test
    void canalReplaysUpdatesAndDeletesUsingCurrentMysqlPublicationState() {
        String baseUrl = "http://localhost:9200";
        String index = "teacher-custom-course-v1";
        CourseMapper mapper = mock(CourseMapper.class);
        CourseIndexDocument current = new CourseIndexDocument("42", "机器学习", 1,
                "计算机学院", "机器学习入门", "王老师");
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.publishedCourseForIndex(42L)).thenReturn(current, null, null);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        server.expect(requestTo(baseUrl + "/" + index + "/_doc/42"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("机器学习")))
                .andRespond(withSuccess("{\"result\":\"updated\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(baseUrl + "/" + index + "/_doc/42"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(NOT_FOUND));
        server.expect(requestTo(baseUrl + "/" + index + "/_doc/42"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(NOT_FOUND));

        CourseSearchService service = new CourseSearchService(mapper, builder, new ObjectMapper(),
                baseUrl, index, "canal");

        service.synchronizeFromMysql(42L);
        service.synchronizeFromMysql(42L);
        service.synchronizeFromMysql(42L);

        server.verify();
    }

    @Test
    void canalDoesNotHideElasticsearchWriteFailures() {
        String baseUrl = "http://localhost:9200";
        String index = "teacher-custom-course-v1";
        CourseMapper mapper = mock(CourseMapper.class);
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.publishedCourseForIndex(42L)).thenReturn(new CourseIndexDocument(
                "42", "机器学习", 1, "计算机学院", "机器学习入门", "王老师"));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(baseUrl + "/" + index))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        server.expect(requestTo(baseUrl + "/" + index + "/_doc/42"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(INTERNAL_SERVER_ERROR));

        CourseSearchService service = new CourseSearchService(mapper, builder, new ObjectMapper(),
                baseUrl, index, "canal");

        assertThrows(RestClientResponseException.class, () -> service.synchronizeFromMysql(42L));
        server.verify();
    }
}
