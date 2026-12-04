package com.edu.aitutor.module.course;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.course.CourseData.CourseHighlight;
import com.edu.aitutor.module.course.CourseData.CourseHighlightSegment;
import com.edu.aitutor.module.course.CourseData.CourseIndexDocument;
import com.edu.aitutor.module.course.CourseData.CourseSearchPage;
import com.edu.aitutor.module.course.CourseData.CourseSearchResult;
import com.edu.aitutor.module.course.CourseData.PublishedCourse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CourseSearchService {
    private static final Logger log = LoggerFactory.getLogger(CourseSearchService.class);
    private static final int BULK_BATCH_SIZE = 500;
    private static final int SUGGESTION_LIMIT = 8;
    private static final String HIGHLIGHT_START = "\uE000";
    private static final String HIGHLIGHT_END = "\uE001";

    private final CourseMapper courses;
    private final RestClient elasticsearch;
    private final ObjectMapper json;
    private final String index;
    private final boolean canalMode;
    private final Object initializationLock = new Object();
    private volatile boolean initialized;

    @Autowired
    public CourseSearchService(CourseMapper courses, ObjectMapper json,
                               @Value("${aitutor.course-search.endpoint:http://localhost:9200}") String endpoint,
                               @Value("${aitutor.course-search.index:teacher-custom-course-v1}") String index,
                               @Value("${aitutor.course-search.sync-mode:direct}") String syncMode) {
        this(courses, RestClient.builder(), json, endpoint, index, syncMode);
    }

    CourseSearchService(CourseMapper courses, RestClient.Builder restClientBuilder, ObjectMapper json,
                        String endpoint, String index) {
        this(courses, restClientBuilder, json, endpoint, index, "direct");
    }

    CourseSearchService(CourseMapper courses, RestClient.Builder restClientBuilder, ObjectMapper json,
                        String endpoint, String index, String syncMode) {
        this.courses = courses;
        this.elasticsearch = restClientBuilder.baseUrl(endpoint).build();
        this.json = json;
        this.index = index;
        if (!"direct".equals(syncMode) && !"canal".equals(syncMode)) {
            throw new IllegalArgumentException("aitutor.course-search.sync-mode must be direct or canal");
        }
        this.canalMode = "canal".equals(syncMode);
    }

    public CourseSearchPage search(long studentId, String keyword, Integer subjectType, int page, int size) {
        try {
            ensureInitialized();
            SearchResponse response = findHits(keyword.trim(), subjectType, page, size);
            List<SearchHit> hits = response.hits();
            if (hits.isEmpty()) return new CourseSearchPage(List.of(), page, size, response.total());

            List<String> ids = hits.stream().map(SearchHit::id).toList();
            Map<String, PublishedCourse> current = new LinkedHashMap<>();
            courses.searchResults(studentId, ids).forEach(course -> current.put(course.id(), course));
            List<CourseSearchResult> results = hits.stream()
                    .filter(hit -> current.containsKey(hit.id()))
                    .map(hit -> new CourseSearchResult(current.get(hit.id()), hit.score(), hit.highlights()))
                    .toList();
            return new CourseSearchPage(results, page, size, response.total());
        } catch (RestClientException error) {
            log.error("课程 ES 搜索失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "课程搜索服务暂不可用，请稍后重试");
        }
    }

    public List<String> suggest(long studentId, String keyword, Integer subjectType) {
        try {
            ensureInitialized();
            JsonNode response = elasticsearch.post().uri("/{index}/_search", index)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(suggestionBody(keyword.trim(), subjectType))
                    .retrieve().body(JsonNode.class);
            if (response == null) throw new IllegalStateException("Elasticsearch returned an empty suggestion response");

            List<String> ids = new ArrayList<>();
            for (JsonNode hit : response.path("hits").path("hits")) {
                String id = hit.path("_id").asString("");
                if (!id.isEmpty()) ids.add(id);
            }
            if (ids.isEmpty()) return List.of();

            Map<String, PublishedCourse> published = new LinkedHashMap<>();
            courses.searchResults(studentId, ids).forEach(course -> published.put(course.id(), course));
            return ids.stream().map(published::get).filter(course -> course != null)
                    .map(PublishedCourse::courseName).distinct().limit(SUGGESTION_LIMIT).toList();
        } catch (RestClientException error) {
            log.error("课程 ES 搜索联想失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "课程搜索服务暂不可用，请稍后重试");
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeOnStartup() {
        try {
            ensureInitialized();
        } catch (RestClientException error) {
            log.error("课程 ES 启动回灌失败，首次搜索时将重试", error);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void synchronizePublication(CoursePublicationChanged event) {
        if (canalMode) return;
        try {
            ensureInitialized();
            CourseIndexDocument document = courses.publishedCourseForIndex(event.courseId());
            if (document == null) {
                elasticsearch.delete().uri("/{index}/_doc/{id}", index, event.courseId())
                        .exchange((request, response) -> {
                            int status = response.getStatusCode().value();
                            if (!response.getStatusCode().is2xxSuccessful() && status != 404) {
                                throw new IllegalStateException("Elasticsearch delete failed with status " + status);
                            }
                            return null;
                        });
            } else {
                indexDocument(document);
            }
        } catch (RestClientException error) {
            initialized = false;
            log.error("课程发布状态已提交，但 ES 同步失败；后续搜索将重试回灌，courseId={}",
                    event.courseId(), error);
        }
    }

    public void prepareCanalConsumer() {
        if (!canalMode) throw new IllegalStateException("Canal synchronization is not enabled");
        ensureInitialized();
    }

    public void synchronizeFromMysql(long courseId) {
        if (!canalMode) throw new IllegalStateException("Canal synchronization is not enabled");
        ensureInitialized();
        CourseIndexDocument document = courses.publishedCourseForIndex(courseId);
        if (document == null) {
            elasticsearch.delete().uri("/{index}/_doc/{id}", index, courseId)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (!response.getStatusCode().is2xxSuccessful() && status != 404) {
                            throw new IllegalStateException("Elasticsearch delete failed with status " + status);
                        }
                        return null;
                    });
        } else {
            indexDocument(document);
        }
    }

    private SearchResponse findHits(String keyword, Integer subjectType, int page, int size) {
        Map<String, Object> body = queryBody(keyword, subjectType, page, size);
        JsonNode response = elasticsearch.post().uri("/{index}/_search", index)
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        if (response == null) throw new IllegalStateException("Elasticsearch returned an empty search response");
        List<SearchHit> results = new ArrayList<>();
        for (JsonNode hit : response.path("hits").path("hits")) {
            String id = hit.path("_id").asString("");
            if (!id.isEmpty()) {
                results.add(new SearchHit(id, hit.path("_score").asDouble(), parseHighlights(hit.path("highlight"))));
            }
        }
        JsonNode total = response.path("hits").path("total");
        long totalHits = total.isNumber() ? total.asLong() : total.path("value").asLong();
        return new SearchResponse(results, totalHits);
    }

    private Map<String, Object> queryBody(String keyword, Integer subjectType, int page, int size) {
        Map<String, Object> exactMatch = Map.of("multi_match", Map.of(
                "query", keyword,
                "type", "best_fields",
                "fields", List.of("courseName^4", "college^2", "teacherName^2", "intro"),
                "boost", 2));
        Map<String, Object> fuzzyMatch = Map.of("multi_match", Map.of(
                "query", keyword,
                "type", "best_fields",
                "fields", List.of("courseName^4", "college^2", "teacherName^2", "intro"),
                "fuzziness", "AUTO:1,3",
                "prefix_length", 0,
                "max_expansions", 25,
                "fuzzy_transpositions", true,
                "operator", "and"));
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", List.of(Map.of("bool", Map.of(
                "should", List.of(exactMatch, fuzzyMatch),
                "minimum_should_match", 1))));
        if (subjectType != null) {
            bool.put("filter", List.of(Map.of("term", Map.of("subjectType", subjectType))));
        }
        return Map.of(
                "from", page * size,
                "size", size,
                "track_total_hits", true,
                "query", Map.of("bool", bool),
                "highlight", Map.of(
                        "pre_tags", List.of(HIGHLIGHT_START),
                        "post_tags", List.of(HIGHLIGHT_END),
                        "fields", Map.of(
                                "courseName", Map.of("number_of_fragments", 0),
                                "intro", Map.of("fragment_size", 140, "number_of_fragments", 2))));
    }

    private Map<String, Object> suggestionBody(String keyword, Integer subjectType) {
        List<Map<String, Object>> should = List.of(
                Map.of("match_phrase_prefix", Map.of("courseName", Map.of(
                                "query", keyword, "max_expansions", 25, "boost", 3))),
                Map.of("match", Map.of("courseName", Map.of(
                                "query", keyword,
                                "fuzziness", "AUTO:1,3",
                                "prefix_length", 0,
                                "max_expansions", 25,
                                "fuzzy_transpositions", true,
                                "operator", "and"))));
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("should", should);
        bool.put("minimum_should_match", 1);
        if (subjectType != null) {
            bool.put("filter", List.of(Map.of("term", Map.of("subjectType", subjectType))));
        }
        return Map.of(
                "size", SUGGESTION_LIMIT,
                "_source", List.of("courseName"),
                "track_total_hits", false,
                "query", Map.of("bool", bool),
                "sort", List.of(Map.of("_score", Map.of("order", "desc")),
                                Map.of("courseName.keyword", Map.of("order", "asc"))));
    }

    private List<CourseHighlight> parseHighlights(JsonNode fields) {
        List<CourseHighlight> highlights = new ArrayList<>();
        for (String field : List.of("courseName", "intro")) {
            JsonNode fragments = fields.path(field);
            if (!fragments.isArray()) continue;
            List<CourseHighlightSegment> segments = new ArrayList<>();
            for (JsonNode fragment : fragments) segments.addAll(parseSegments(fragment.asString("")));
            if (!segments.isEmpty()) highlights.add(new CourseHighlight(field, segments));
        }
        return highlights;
    }

    private List<CourseHighlightSegment> parseSegments(String fragment) {
        List<CourseHighlightSegment> segments = new ArrayList<>();
        int cursor = 0;
        while (cursor < fragment.length()) {
            int start = fragment.indexOf(HIGHLIGHT_START, cursor);
            if (start < 0) {
                segments.add(new CourseHighlightSegment(fragment.substring(cursor), false));
                break;
            }
            if (start > cursor) segments.add(new CourseHighlightSegment(fragment.substring(cursor, start), false));
            int contentStart = start + HIGHLIGHT_START.length();
            int end = fragment.indexOf(HIGHLIGHT_END, contentStart);
            if (end < 0) {
                segments.add(new CourseHighlightSegment(fragment.substring(contentStart), true));
                break;
            }
            segments.add(new CourseHighlightSegment(fragment.substring(contentStart, end), true));
            cursor = end + HIGHLIGHT_END.length();
        }
        return segments;
    }

    private void ensureInitialized() {
        if (initialized) return;
        synchronized (initializationLock) {
            if (initialized) return;
            ensureIndexExists();
            List<CourseIndexDocument> documents = courses.publishedCoursesForIndex();
            for (int start = 0; start < documents.size(); start += BULK_BATCH_SIZE) {
                bulkIndex(documents.subList(start, Math.min(start + BULK_BATCH_SIZE, documents.size())));
            }
            initialized = true;
            log.info("课程 ES 索引回灌完成，publishedCourses={}", documents.size());
        }
    }

    private void ensureIndexExists() {
        boolean exists = elasticsearch.get().uri("/{index}", index)
                .exchange((request, response) -> response.getStatusCode().is2xxSuccessful());
        if (exists) return;

        try {
            elasticsearch.put().uri("/{index}", index)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(indexDefinition())
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() != 400
                    || !error.getResponseBodyAsString().contains("resource_already_exists_exception")) {
                throw error;
            }
        }
    }

    private Map<String, Object> indexDefinition() {
        Map<String, Object> textField = Map.of(
                "type", "text",
                "analyzer", "course_index",
                "search_analyzer", "course_search");
        return Map.of(
                "settings", Map.of("analysis", Map.of("analyzer", Map.of(
                        "course_index", Map.of("type", "custom", "tokenizer", "ik_max_word"),
                        "course_search", Map.of("type", "custom", "tokenizer", "ik_smart")))),
                "mappings", Map.of("properties", Map.of(
                        "id", Map.of("type", "keyword"),
                        "courseName", Map.of("type", "text", "analyzer", "course_index",
                                "search_analyzer", "course_search", "fields", Map.of("keyword", Map.of("type", "keyword"))),
                        "subjectType", Map.of("type", "integer"),
                        "college", textField,
                        "intro", textField,
                        "teacherName", textField)));
    }

    private void bulkIndex(List<CourseIndexDocument> documents) {
        if (documents.isEmpty()) return;
        StringBuilder payload = new StringBuilder();
        for (CourseIndexDocument document : documents) {
            payload.append(writeJson(Map.of("index", Map.of("_id", document.id())))).append('\n');
            payload.append(writeJson(document)).append('\n');
        }
        JsonNode response = elasticsearch.post().uri("/{index}/_bulk", index)
                .contentType(MediaType.parseMediaType("application/x-ndjson; charset=UTF-8"))
                .body(payload.toString().getBytes(StandardCharsets.UTF_8)).retrieve().body(JsonNode.class);
        if (response == null) {
            throw new RestClientException("Elasticsearch returned an empty bulk indexing response");
        }
        if (response.path("errors").asBoolean()) {
            throw new RestClientException(bulkIndexErrorSummary(response));
        }
    }

    private String bulkIndexErrorSummary(JsonNode response) {
        List<String> failures = new ArrayList<>();
        int failureCount = 0;
        for (JsonNode item : response.path("items")) {
            JsonNode result = item.path("index");
            JsonNode error = result.path("error");
            if (error.isMissingNode()) continue;
            failureCount++;
            if (failures.size() < 5) {
                failures.add("id=" + result.path("_id").asString("unknown")
                        + ", status=" + result.path("status").asInt()
                        + ", error=" + error);
            }
        }
        if (failures.isEmpty()) return "Elasticsearch bulk indexing reported item errors";
        String omitted = failureCount > failures.size() ? "; ..." : "";
        return "Elasticsearch bulk indexing failed for " + failureCount + " item(s): "
                + String.join("; ", failures) + omitted;
    }

    private void indexDocument(CourseIndexDocument document) {
        elasticsearch.put().uri("/{index}/_doc/{id}", index, document.id())
                .contentType(MediaType.APPLICATION_JSON).body(document).retrieve().toBodilessEntity();
    }

    private String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JacksonException error) {
            throw new IllegalStateException("Unable to encode course search document", error);
        }
    }

    private record SearchHit(String id, double score, List<CourseHighlight> highlights) {}

    private record SearchResponse(List<SearchHit> hits, long total) {}
}
