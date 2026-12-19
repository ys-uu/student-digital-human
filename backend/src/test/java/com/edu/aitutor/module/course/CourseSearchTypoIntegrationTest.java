package com.edu.aitutor.module.course;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfSystemProperty(named = "course-search.es-endpoint", matches = ".+")
class CourseSearchTypoIntegrationTest {
    private static final String TARGET_ID = "42";
    private static final String TARGET_TITLE = "机器学习导论";
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void realChineseSamplesRecallTargetWithoutReturningNearTitleDistractors() {
        String endpoint = System.getProperty("course-search.es-endpoint");
        String index = "course-search-typo-test-" + UUID.randomUUID().toString().replace("-", "");
        RestClient client = RestClient.builder().baseUrl(endpoint).build();
        createIndex(client, index);
        try {
            indexSamples(client, index);
            List<String> samples = List.of(
                    TARGET_TITLE,
                    "机器学夕导论",
                    "机学习导论",
                    "机器学习基础导论",
                    "机器学系导论",
                    "机器 学习 导论");
            for (String sample : samples) {
                Map<String, Object> query = CourseSearchService.typoQueryBody(sample, 1, 10);
                assertEquals(List.of(TARGET_ID), ids(client, index, query), sample + " query=" + query);
            }

            assertEquals(List.of(TARGET_ID), ids(client, index,
                    CourseSearchService.suggestionBody("机器学系", 1)));
            assertEquals(List.of(TARGET_ID), ids(client, index, exactTitleQuery()));
        } finally {
            client.delete().uri("/{index}", index).retrieve().toBodilessEntity();
        }
    }

    private void createIndex(RestClient client, String index) {
        Map<String, Object> textField = Map.of(
                "type", "text", "analyzer", "course_index", "search_analyzer", "course_search");
        Map<String, Object> definition = Map.of(
                "settings", Map.of(
                        "index.max_ngram_diff", 2,
                        "analysis", Map.of(
                                "analyzer", Map.of(
                                        "course_index", Map.of("type", "custom", "tokenizer", "ik_max_word"),
                                        "course_search", Map.of("type", "custom", "tokenizer", "ik_smart"),
                                        "course_chars", Map.of("type", "custom", "tokenizer", "course_char_grams")),
                                "tokenizer", Map.of("course_char_grams", Map.of(
                                        "type", "ngram", "min_gram", 1, "max_gram", 3,
                                        "token_chars", List.of("letter", "digit"))))),
                "mappings", Map.of("properties", Map.of(
                        "id", Map.of("type", "keyword"),
                        "subjectType", Map.of("type", "integer"),
                        "courseName", Map.of("type", "text", "analyzer", "course_index",
                                "search_analyzer", "course_search", "fields", Map.of(
                                        "keyword", Map.of("type", "keyword"),
                                        "chars", Map.of("type", "text", "analyzer", "course_chars",
                                                "search_analyzer", "course_chars"))),
                        "college", textField,
                        "intro", textField,
                        "teacherName", textField)));
        client.put().uri("/{index}", index).contentType(MediaType.APPLICATION_JSON)
                .body(definition).retrieve().toBodilessEntity();
    }

    private void indexSamples(RestClient client, String index) {
        StringBuilder payload = new StringBuilder();
        appendDocument(payload, "42", TARGET_TITLE, 1);
        appendDocument(payload, "43", "机器视觉导论", 1);
        appendDocument(payload, "44", "机械工程导论", 1);
        JsonNode response = client.post().uri("/{index}/_bulk?refresh=true", index)
                .contentType(MediaType.parseMediaType("application/x-ndjson; charset=UTF-8"))
                .body(payload.toString().getBytes(StandardCharsets.UTF_8)).retrieve().body(JsonNode.class);
        if (response == null || response.path("errors").asBoolean()) {
            throw new IllegalStateException("Elasticsearch rejected the Chinese typo integration fixtures");
        }
        JsonNode count = client.post().uri("/{index}/_search", index)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("size", 10, "query", Map.of("match_all", Map.of())))
                .retrieve().body(JsonNode.class);
        if (count == null || count.path("hits").path("hits").size() != 3) {
            throw new IllegalStateException("Elasticsearch indexed an unexpected number of typo fixtures: " + count);
        }
        if (!TARGET_TITLE.equals(count.path("hits").path("hits").get(0).path("_source")
                .path("courseName").asString())) {
            throw new IllegalStateException("Unexpected Chinese fixture source: " + count);
        }
    }

    private void appendDocument(StringBuilder payload, String id, String title, int subjectType) {
        payload.append(writeJson(Map.of("index", Map.of("_id", id)))).append('\n');
        payload.append(writeJson(Map.of(
                "id", id,
                "courseName", title,
                "subjectType", subjectType,
                "college", "计算机学院",
                "intro", "机器学习与人工智能课程",
                "teacherName", "王老师"))).append('\n');
    }

    private List<String> ids(RestClient client, String index, Map<String, Object> query) {
        JsonNode response = client.post().uri("/{index}/_search", index)
                .contentType(MediaType.APPLICATION_JSON).body(query).retrieve().body(JsonNode.class);
        if (response == null) throw new IllegalStateException("Elasticsearch returned an empty response");
        if (response.path("hits").path("hits").isEmpty()) {
            throw new IllegalStateException("No typo integration hits for " + query + ": " + response);
        }
        List<String> ids = new ArrayList<>();
        for (JsonNode hit : response.path("hits").path("hits")) ids.add(hit.path("_id").asString());
        return ids;
    }

    private Map<String, Object> exactTitleQuery() {
        return CourseSearchService.queryBody(TARGET_TITLE, 1, 10);
    }

    private String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (tools.jackson.core.JacksonException error) {
            throw new IllegalStateException("Unable to encode integration fixture", error);
        }
    }
}
