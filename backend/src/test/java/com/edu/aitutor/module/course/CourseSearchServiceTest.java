package com.edu.aitutor.module.course;

import com.edu.aitutor.module.course.CourseData.CourseHighlight;
import com.edu.aitutor.module.course.CourseData.CourseHighlightSegment;
import com.edu.aitutor.module.course.CourseData.CourseIndexDocument;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyList;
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
    private static final String BASE_URL = "http://localhost:9200";
    private static final String INDEX = "teacher-custom-course-v2";

    @Test
    void exactCodePreservesLeadingZeroAndRespectsSubjectAndPage() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedByCode(9L, "012345")).thenReturn(publishedCourse("42"));
        var service = new CourseSearchService(mapper, embeddings, RestClient.builder(), new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        var page = service.search(9L, " 012345 ", 1, 0, 10);
        assertEquals(1, page.total());
        var result = page.results().get(0);
        assertEquals("012345", result.course().courseCode());
        assertEquals("courseCode", result.highlights().get(0).field());
        assertTrue(result.highlights().get(0).segments().get(0).matched());
        assertEquals(0, service.search(9L, "012345", 2, 0, 10).total());
        assertEquals(0, service.search(9L, "000000", null, 0, 10).total());
        assertTrue(service.search(9L, "012345", null, 1, 10).results().isEmpty());
        verifyNoInteractions(embeddings);
    }

    @Test
    void cursorSearchUsesPitAndStableSearchAfterWithoutRepeatingTiedScores() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.searchResults(9L, List.of("a", "b")))
                .thenReturn(List.of(publishedCourse("a"), publishedCourse("b")));
        when(mapper.searchResults(9L, List.of("c"))).thenReturn(List.of(publishedCourse("c")));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCursorInitialization(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_pit?keep_alive=2m"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"pit-initial\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"id\":\"pit-initial\"")))
                .andExpect(content().string(containsString("\"keep_alive\":\"2m\"")))
                .andExpect(content().string(containsString("\"sort\":[{\"_score\":{\"order\":\"desc\"}},{\"id\":{\"order\":\"asc\"}}]")))
                .andRespond(withSuccess("""
                        {"pit_id":"pit-middle","hits":{"total":{"value":3,"relation":"eq"},"hits":[
                          {"_id":"a","_score":1.0,"sort":[1.0,"a",0]},
                          {"_id":"b","_score":1.0,"sort":[1.0,"b",1]}
                        ]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"id\":\"pit-middle\"")))
                .andExpect(content().string(containsString("\"search_after\":[1.0,\"b\",1]")))
                .andRespond(withSuccess("""
                        {"pit_id":"pit-final","hits":{"total":{"value":3,"relation":"eq"},"hits":[
                          {"_id":"c","_score":1.0,"sort":[1.0,"c",2]}
                        ]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_pit"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(content().string(containsString("\"id\":\"pit-final\"")))
                .andRespond(withSuccess("{\"succeeded\":true}", MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        var first = service.searchAfter(9L, "课程", null, 2, null);
        assertEquals(List.of("a", "b"), first.results().stream()
                .map(result -> result.course().id()).toList());
        assertEquals(3, first.total());
        assertTrue(first.hasMore());
        assertNotNull(first.cursor());
        assertEquals(ErrorCode.PARAM_ERROR, assertThrows(BusinessException.class,
                () -> service.searchAfter(10L, "课程", null, 2, first.cursor())).getCode());
        assertEquals(ErrorCode.PARAM_ERROR, assertThrows(BusinessException.class,
                () -> service.searchAfter(9L, "其他", null, 2, first.cursor())).getCode());

        var last = service.searchAfter(9L, "课程", null, 2, first.cursor());
        assertEquals(List.of("c"), last.results().stream()
                .map(result -> result.course().id()).toList());
        assertEquals(3, last.total());
        assertFalse(last.hasMore());
        assertNull(last.cursor());
        server.verify();
    }

    @Test
    void invalidCursorIsRejectedBeforeCallingElasticsearch() {
        CourseSearchService service = new CourseSearchService(mock(CourseMapper.class), mockEmbeddings(),
                RestClient.builder(), new ObjectMapper(), BASE_URL, INDEX, "direct");

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.searchAfter(9L, "课程", null, 10, "tampered.cursor"));

        assertEquals(ErrorCode.PARAM_ERROR, error.getCode());
    }

    @Test
    void expiredPitCursorReturnsParameterErrorAndClosesThePit() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.searchResults(9L, List.of("a"))).thenReturn(List.of(publishedCourse("a")));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCursorInitialization(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_pit?keep_alive=2m"))
                .andRespond(withSuccess("{\"id\":\"pit-start\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_search"))
                .andRespond(withSuccess("""
                        {"pit_id":"pit-expired","hits":{"total":{"value":2},"hits":[
                          {"_id":"a","_score":1.0,"sort":[1.0,"a",0]}
                        ]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_search"))
                .andRespond(withStatus(NOT_FOUND).body("{\"error\":{\"type\":\"search_context_missing_exception\"}}"));
        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        var first = service.searchAfter(9L, "课程", null, 1, null);
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.searchAfter(9L, "课程", null, 1, first.cursor()));

        assertEquals(ErrorCode.PARAM_ERROR, error.getCode());
        server.verify();
    }

    @Test
    void explicitCursorCloseClosesItsPit() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.searchResults(9L, List.of("a"))).thenReturn(List.of(publishedCourse("a")));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCursorInitialization(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_pit?keep_alive=2m"))
                .andRespond(withSuccess("{\"id\":\"pit-close\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_search"))
                .andRespond(withSuccess("""
                        {"hits":{"total":{"value":2},"hits":[
                          {"_id":"a","_score":1.0,"sort":[1.0,"a",0]}
                        ]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_pit"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(content().string(containsString("\"id\":\"pit-close\"")))
                .andRespond(withSuccess("{\"succeeded\":true}", MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        var first = service.searchAfter(9L, "课程", null, 1, null);
        service.closeCursor(9L, first.cursor());

        server.verify();
    }

    @Test
    void shortCursorPageTerminatesAndClosesPit() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.searchResults(9L, List.of("a"))).thenReturn(List.of(publishedCourse("a")));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCursorInitialization(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_pit?keep_alive=2m"))
                .andRespond(withSuccess("{\"id\":\"pit-short\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_search"))
                .andRespond(withSuccess("""
                        {"hits":{"total":{"value":1},"hits":[
                          {"_id":"a","_score":1.0,"sort":[1.0,"a",0]}
                        ]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/_pit"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess("{\"succeeded\":true}", MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        var result = service.searchAfter(9L, "课程", null, 10, null);

        assertEquals(1, result.results().size());
        assertEquals(1, result.total());
        assertFalse(result.hasMore());
        assertNull(result.cursor());
        server.verify();
    }

    @Test
    void canalModeDisablesTheApplicationDirectWriteListener() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        CourseSearchService service = new CourseSearchService(mapper, embeddings, RestClient.builder(), new ObjectMapper(),
                BASE_URL, INDEX, "canal");

        service.synchronizePublication(new CoursePublicationChanged(42L));

        verifyNoInteractions(mapper);
        verifyNoInteractions(embeddings);
    }

    @Test
    void startupContinuesAfterBulkItemFailureAndRetriesOnSearch() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex())
                .thenReturn(List.of(indexDocument()));
        when(mapper.searchResults(9L, List.of("42"))).thenReturn(List.of(publishedCourse()));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        expectIndexCleanup(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"errors":true,"items":[{"index":{"_id":"42","status":400,
                        "error":{"type":"mapper_parsing_exception","reason":"failed to parse field"}}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        expectIndexCleanup(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"errors\":false,\"items\":[{\"index\":{\"status\":201}}]}",
                        MediaType.APPLICATION_JSON));
        expectSearches(server,
                """
                {"hits":{"total":{"value":1},"hits":[{"_id":"42","_score":2.0}]}}
                """,
                """
                {"hits":{"total":{"value":0},"hits":[]}}
                """,
                """
                {"hits":{"hits":[{"_id":"42","_score":0.8}]}}
                """);

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        service.initializeOnStartup();
        var result = service.search(9L, "机器学习", 1, 0, 20);

        assertEquals(1, result.total());
        assertEquals("42", result.results().get(0).course().id());
        server.verify();
    }

    @Test
    void createsVectorAndCharacterMappingsAndFusesKeywordAndSemanticHits() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of(indexDocument()));
        when(mapper.searchResults(9L, List.of("42"))).thenReturn(List.of(publishedCourse()));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(NOT_FOUND));
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("\"type\":\"dense_vector\"")))
                .andExpect(content().string(containsString("\"dims\":2")))
                .andExpect(content().string(containsString("course_char_grams")))
                .andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));
        expectIndexCleanup(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"embedding\":[0.1,0.2]")))
                .andRespond(withSuccess("{\"errors\":false,\"items\":[]}", MediaType.APPLICATION_JSON));
        expectSearches(server,
                """
                {"hits":{"total":{"value":1},"hits":[{"_id":"42","_score":3.25,
                  "highlight":{"courseName":["机器学习"]}}]}}
                """,
                """
                {"hits":{"total":{"value":0},"hits":[]}}
                """,
                """
                {"hits":{"hits":[{"_id":"42","_score":0.8}]}}
                """);

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");
        var result = service.search(9L, "机器学习", 1, 0, 20);

        assertEquals(1, result.total());
        assertEquals(1, result.results().size());
        assertEquals("42", result.results().get(0).course().id());
        assertTrue(result.results().get(0).score() > 0);
        assertTrue(result.results().get(0).highlights().get(0).segments().get(0).matched());
        server.verify();
    }

    @Test
    void resultFusionKeepsExactBm25AheadOfSemanticOnlyAndPreservesHighlights() {
        List<CourseHighlight> highlights = List.of(new CourseHighlight("courseName",
                List.of(new CourseHighlightSegment("机器学习", true))));
        List<CourseSearchService.SearchHit> fused = CourseSearchService.fuseHits(
                List.of(new CourseSearchService.SearchHit("exact", 3.0, highlights)),
                List.of(new CourseSearchService.SearchHit("typo", 1.0, List.of())),
                List.of(new CourseSearchService.SearchHit("semantic", 0.9, List.of()),
                        new CourseSearchService.SearchHit("typo", 0.8, List.of())));

        assertEquals(List.of("exact", "typo", "semantic"), fused.stream()
                .map(CourseSearchService.SearchHit::id).toList());
        assertEquals(highlights, fused.get(0).highlights());
        assertTrue(fused.get(1).score() > fused.get(2).score());
    }

    @Test
    void typoSamplesUseCharacterNgramsForRecallButShortQueriesAvoidBroadMatches() {
        List<String> typoSamples = List.of(
                "机器学习导论",
                "机器学夕导论",
                "机学习导论",
                "机器学习基础导论",
                "机器学系导论",
                "机器 学习 导论");
        for (String sample : typoSamples) {
            Map<String, Object> search = CourseSearchService.typoQueryBody(sample, 1, 20);
            Map<String, Object> suggestion = CourseSearchService.suggestionBody(sample, 1);
            assertTrue(search.toString().contains("courseName.chars"), sample);
            assertTrue(suggestion.toString().contains("courseName.chars"), sample);
            assertTrue(search.toString().contains("subjectType"), sample);
        }

        assertFalse(CourseSearchService.typoQueryBody("机器", null, 20).toString()
                .contains("courseName.chars"));
    }

    @Test
    void suggestionsKeepPrefixFuzzyAndCharacterFallbackAndRecheckMysql() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of(indexDocument()));
        when(mapper.searchResults(9L, List.of("42", "43"))).thenReturn(List.of(publishedCourse()));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        expectIndexCleanup(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"errors\":false,\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"match_phrase_prefix\"")))
                .andExpect(content().string(containsString("\"fuzziness\":\"AUTO:1,3\"")))
                .andExpect(content().string(containsString("courseName.chars")))
                .andRespond(withSuccess("""
                        {"hits":{"hits":[
                          {"_id":"42","_source":{"courseName":"机器学习导论"}},
                          {"_id":"43","_source":{"courseName":"已下架课程"}}
                        ]}}
                        """, MediaType.APPLICATION_JSON));

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "direct");

        assertEquals(List.of("机器学习导论"), service.suggest(9L, "机器学系", 1));
        server.verify();
    }

    @Test
    void canalReplaysUpdatesAndDeletesUsingCurrentMysqlPublicationState() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.publishedCourseForIndex(42L)).thenReturn(indexDocument(), null, null);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        expectIndexCleanup(server);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_doc/42"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("\"embedding\":[0.1,0.2]")))
                .andRespond(withSuccess("{\"result\":\"updated\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_doc/42"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(NOT_FOUND));
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_doc/42"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(NOT_FOUND));

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "canal");
        service.synchronizeFromMysql(42L);
        service.synchronizeFromMysql(42L);
        service.synchronizeFromMysql(42L);

        server.verify();
    }

    @Test
    void canalDoesNotHideEmbeddingOrElasticsearchWriteFailures() {
        CourseMapper mapper = mock(CourseMapper.class);
        CourseEmbeddingClient embeddings = mockEmbeddings();
        when(mapper.publishedCoursesForIndex()).thenReturn(List.of());
        when(mapper.publishedCourseForIndex(42L)).thenReturn(indexDocument());
        when(embeddings.embed(anyList())).thenThrow(new RestClientResponseException(
                "embedding unavailable", 503, "Service Unavailable", null, null, null));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        expectIndexCleanup(server);

        CourseSearchService service = new CourseSearchService(mapper, embeddings, builder, new ObjectMapper(),
                BASE_URL, INDEX, "canal");

        assertThrows(RestClientResponseException.class, () -> service.synchronizeFromMysql(42L));
        server.verify();
    }

    private static CourseEmbeddingClient mockEmbeddings() {
        CourseEmbeddingClient embeddings = mock(CourseEmbeddingClient.class);
        when(embeddings.dimensions()).thenReturn(2);
        when(embeddings.embed(anyList())).thenAnswer(invocation -> {
            List<?> inputs = invocation.getArgument(0);
            return inputs.stream().map(ignored -> List.of(0.1, 0.2)).toList();
        });
        return embeddings;
    }

    private static CourseIndexDocument indexDocument() {
        return new CourseIndexDocument("42", "机器学习导论", 1, "计算机学院", "机器学习入门", "王老师");
    }

    private static PublishedCourse publishedCourse() {
        return new PublishedCourse("42", "012345", "机器学习导论", 1, "计算机学院", new BigDecimal("3.0"),
                "机器学习入门", "王老师", 0, 7, false, false, false);
    }

    private static PublishedCourse publishedCourse(String id) {
        return new PublishedCourse(id, "012345", "测试课程", 1, "计算机学院", new BigDecimal("3.0"),
                "测试简介", "王老师", 0, 7, false, false, false);
    }

    private static void expectCursorInitialization(MockRestServiceServer server) {
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
        expectIndexCleanup(server);
    }

    private static void expectIndexCleanup(MockRestServiceServer server) {
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_delete_by_query?refresh=true"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"query\":{\"match_all\":{}}")))
                .andRespond(withSuccess("{\"deleted\":0,\"failures\":[]}", MediaType.APPLICATION_JSON));
    }

    private static void expectSearches(MockRestServiceServer server, String exact, String typo, String semantic) {
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(exact, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(typo, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"field\":\"embedding\"")))
                .andExpect(content().string(containsString("\"subjectType\":1")))
                .andRespond(withSuccess(semantic, MediaType.APPLICATION_JSON));
    }
}
