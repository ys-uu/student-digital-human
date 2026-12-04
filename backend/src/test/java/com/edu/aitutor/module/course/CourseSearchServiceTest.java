package com.edu.aitutor.module.course;

import com.edu.aitutor.module.course.CourseData.CourseHighlight;
import com.edu.aitutor.module.course.CourseData.CourseHighlightSegment;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_bulk"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"errors":true,"items":[{"index":{"_id":"42","status":400,
                        "error":{"type":"mapper_parsing_exception","reason":"failed to parse field"}}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/" + INDEX))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess());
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
        return new PublishedCourse("42", "机器学习导论", 1, "计算机学院", new BigDecimal("3.0"),
                "机器学习入门", "王老师", 0, 7, false, false, false);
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
