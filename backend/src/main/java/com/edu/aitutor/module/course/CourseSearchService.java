package com.edu.aitutor.module.course;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.framework.log.TraceContext;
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
import org.springframework.http.HttpMethod;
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

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class CourseSearchService {
    private static final Logger log = LoggerFactory.getLogger(CourseSearchService.class);
    private static final int BULK_BATCH_SIZE = 500;
    private static final int EMBEDDING_BATCH_SIZE = 32;
    private static final int SUGGESTION_LIMIT = 8;
    private static final int RRF_CONSTANT = 60;
    private static final String HIGHLIGHT_START = "\uE000";
    private static final String HIGHLIGHT_END = "\uE001";

    private final CourseMapper courses;
    private final RestClient elasticsearch;
    private final CourseEmbeddingClient embeddings;
    private final ObjectMapper json;
    private final String index;
    private final boolean canalMode;
    private final byte[] cursorEncryptionKey = new byte[32];
    private final Object initializationLock = new Object();
    private volatile boolean initialized;

    @Autowired
    public CourseSearchService(CourseMapper courses, CourseEmbeddingClient embeddings, ObjectMapper json,
                               @Value("${aitutor.course-search.endpoint:http://localhost:9200}") String endpoint,
                               @Value("${aitutor.course-search.index:teacher-custom-course-v2}") String index,
                               @Value("${aitutor.course-search.sync-mode:direct}") String syncMode) {
        this(courses, embeddings, RestClient.builder(), json, endpoint, index, syncMode);
    }

    CourseSearchService(CourseMapper courses, CourseEmbeddingClient embeddings,
                        RestClient.Builder restClientBuilder, ObjectMapper json,
                        String endpoint, String index, String syncMode) {
        this.courses = courses;
        this.elasticsearch = restClientBuilder.baseUrl(endpoint).build();
        this.embeddings = embeddings;
        this.json = json;
        this.index = index;
        new SecureRandom().nextBytes(cursorEncryptionKey);
        if (!"direct".equals(syncMode) && !"canal".equals(syncMode)) {
            throw new IllegalArgumentException("aitutor.course-search.sync-mode must be direct or canal");
        }
        this.canalMode = "canal".equals(syncMode);
    }

    private CourseSearchPage searchCode(long studentId, String code, Integer subjectType, int page, int size) {
        PublishedCourse course = courses.publishedByCode(studentId, code);
        if (course == null || (subjectType != null && course.subjectType() != subjectType)) {
            return new CourseSearchPage(List.of(), page, size, 0);
        }
        if (page > 0) return new CourseSearchPage(List.of(), page, size, 1);
        var highlight = new CourseHighlight("courseCode", List.of(new CourseHighlightSegment(code, true)));
        var result = new CourseSearchResult(course, 1.0, List.of(highlight));
        return new CourseSearchPage(List.of(result), page, size, 1);
    }

    public CourseSearchPage search(long studentId, String keyword, Integer subjectType, int page, int size) {
        String term = keyword.trim();
        if (term.matches("[0-9]{6}")) return searchCode(studentId, term, subjectType, page, size);
        try {
            ensureInitialized();
            SearchResponse response = findHits(term, subjectType, page, size);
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

    public CourseData.CourseCursorPage searchAfter(long studentId, String keyword, Integer subjectType,
                                                   int size, String cursor) {
        if (size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "游标搜索 size 必须在 1 到 100 之间");
        }
        String normalizedKeyword = keyword.trim();
        if ((cursor == null || cursor.isBlank()) && normalizedKeyword.matches("[0-9]{6}")) {
            var page = searchCode(studentId, normalizedKeyword, subjectType, 0, size);
            return new CourseData.CourseCursorPage(page.results(), null, page.total(), false);
        }
        String fingerprint = cursorFingerprint(studentId, normalizedKeyword, subjectType, size);
        CursorState state = cursor == null || cursor.isBlank()
                ? null : decodeCursor(cursor, fingerprint);
        boolean openedHere = state == null;
        try {
            ensureInitialized();
            if (openedHere) state = new CursorState(openPit(), List.of(), 0, 0, fingerprint, studentId);

            Map<String, Object> body = new LinkedHashMap<>(typoQueryBody(normalizedKeyword, subjectType, size));
            body.put("sort", List.of(
                    Map.of("_score", Map.of("order", "desc")),
                    Map.of("id", Map.of("order", "asc"))));
            body.put("pit", Map.of("id", state.pitId(), "keep_alive", "2m"));
            if (!state.sortValues().isEmpty()) body.put("search_after", state.sortValues());

            JsonNode response = elasticsearch.post().uri("/_search")
                    .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
            if (response == null) throw new RestClientException("Elasticsearch returned an empty cursor response");

            JsonNode responseHits = response.path("hits").path("hits");
            List<SearchHit> hits = new ArrayList<>();
            List<Object> lastSortValues = state.sortValues();
            for (JsonNode hit : responseHits) {
                JsonNode sort = hit.path("sort");
                if (!sort.isArray() || sort.size() < 2) {
                    throw new RestClientException("Elasticsearch cursor hit is missing its stable sort values");
                }
                lastSortValues = cursorSortValues(sort);
                String id = hit.path("_id").asString("");
                if (!id.isEmpty()) {
                    hits.add(new SearchHit(id, hit.path("_score").asDouble(), parseHighlights(hit.path("highlight"))));
                }
            }
            long total = response.path("hits").path("total").path("value").asLong();
            long consumed = state.consumed() + responseHits.size();
            boolean hasMore = !responseHits.isEmpty() && consumed < total;
            String responsePitId = response.path("pit_id").asString(state.pitId());
            String nextCursor = null;
            if (hasMore) {
                nextCursor = encodeCursor(new CursorState(responsePitId, lastSortValues, total, consumed,
                        fingerprint, studentId));
            } else {
                closePit(responsePitId);
            }

            List<String> ids = hits.stream().map(SearchHit::id).toList();
            Map<String, PublishedCourse> current = new LinkedHashMap<>();
            if (!ids.isEmpty()) {
                courses.searchResults(studentId, ids).forEach(course -> current.put(course.id(), course));
            }
            List<CourseData.CourseSearchResult> results = hits.stream()
                    .filter(hit -> current.containsKey(hit.id()))
                    .map(hit -> new CourseData.CourseSearchResult(current.get(hit.id()), hit.score(), hit.highlights()))
                    .toList();
            return new CourseData.CourseCursorPage(results, nextCursor, total, hasMore);
        } catch (RestClientResponseException error) {
            if (isExpiredPit(error)) {
                throw invalidCursor();
            }
            closePitAfterFailure(state, error);
            log.error("课程 ES 游标搜索失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "课程搜索服务暂不可用，请稍后重试");
        } catch (RestClientException error) {
            closePitAfterFailure(state, error);
            log.error("课程 ES 游标搜索失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "课程搜索服务暂不可用，请稍后重试");
        }
    }

    public void closeCursor(long studentId, String cursor) {
        CursorState state = decodeCursor(cursor, null);
        if (state.studentId() != studentId) throw invalidCursor();
        try {
            closePit(state.pitId());
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() != 404) {
                log.error("关闭课程 ES 游标 PIT 失败", error);
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "关闭课程搜索游标失败");
            }
            log.debug("关闭课程 ES 游标 PIT 不存在，按已关闭处理", error);
        } catch (RestClientException error) {
            log.error("关闭课程 ES 游标 PIT 失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "关闭课程搜索游标失败");
        }
    }

    private String openPit() {
        JsonNode response = elasticsearch.post().uri("/{index}/_pit?keep_alive=2m", index)
                .retrieve().body(JsonNode.class);
        String pitId = response == null ? "" : response.path("id").asString("");
        if (pitId.isBlank()) throw new RestClientException("Elasticsearch did not return a PIT id");
        return pitId;
    }

    private void closePit(String pitId) {
        elasticsearch.method(HttpMethod.DELETE).uri("/_pit").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("id", pitId)).retrieve().toBodilessEntity();
    }

    private void closePitAfterFailure(CursorState state, RuntimeException original) {
        if (state == null) return;
        try {
            closePit(state.pitId());
        } catch (RuntimeException closeError) {
            log.debug("关闭失效课程搜索游标失败，异常已附加到主异常", closeError);
            original.addSuppressed(closeError);
        }
    }

    private String cursorFingerprint(long studentId, String keyword, Integer subjectType, int size) {
        try {
            String input = studentId + "\n" + keyword + "\n" + (subjectType == null ? "" : subjectType) + "\n" + size;
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Unable to fingerprint course search cursor", error);
        }
    }

    private String encodeCursor(CursorState state) {
        try {
            byte[] nonce = new byte[12];
            new SecureRandom().nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cursorEncryptionKey, "AES"),
                    new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(json.writeValueAsBytes(state));
            Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
            return encoder.encodeToString(nonce) + "." + encoder.encodeToString(encrypted);
        } catch (GeneralSecurityException | JacksonException error) {
            throw new IllegalStateException("Unable to encode course search cursor", error);
        }
    }

    private CursorState decodeCursor(String token, String expectedFingerprint) {
        try {
            if (token == null || token.length() > 8192) throw new IllegalArgumentException("Invalid cursor length");
            String[] parts = token.split("\\.", -1);
            if (parts.length != 2) throw new IllegalArgumentException("Invalid cursor format");
            Base64.Decoder decoder = Base64.getUrlDecoder();
            byte[] nonce = decoder.decode(parts[0]);
            if (nonce.length != 12) throw new IllegalArgumentException("Invalid cursor nonce");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cursorEncryptionKey, "AES"),
                    new GCMParameterSpec(128, nonce));
            JsonNode payload = json.readTree(cipher.doFinal(decoder.decode(parts[1])));
            String pitId = payload.path("pitId").asString("");
            String fingerprint = payload.path("fingerprint").asString("");
            JsonNode sortNode = payload.path("sortValues");
            if (pitId.isBlank() || !sortNode.isArray()
                    || expectedFingerprint != null && !expectedFingerprint.equals(fingerprint)) {
                throw new IllegalArgumentException("Cursor does not match this search");
            }
            List<Object> sortValues = sortNode.isEmpty() ? List.of() : cursorSortValues(sortNode);
            long studentId = payload.path("studentId").asLong();
            if (studentId <= 0) throw new IllegalArgumentException("Invalid cursor owner");
            return new CursorState(pitId, sortValues, payload.path("total").asLong(),
                    payload.path("consumed").asLong(), fingerprint, studentId);
        } catch (GeneralSecurityException | JacksonException | IllegalArgumentException error) {
            throw invalidCursor();
        }
    }

    private List<Object> cursorSortValues(JsonNode sort) {
        List<Object> values = new ArrayList<>();
        for (JsonNode value : sort) {
            if (value.isIntegralNumber()) values.add(value.asLong());
            else if (value.isNumber()) values.add(value.asDouble());
            else if (value.isString()) values.add(value.asString());
            else throw new IllegalArgumentException("Invalid cursor sort value");
        }
        if (values.size() < 2) throw new IllegalArgumentException("Invalid cursor sort values");
        return List.copyOf(values);
    }

    private BusinessException invalidCursor() {
        return new BusinessException(ErrorCode.PARAM_ERROR, "游标非法、已过期或与当前搜索条件不匹配，请重新开始搜索");
    }

    private boolean isExpiredPit(RestClientResponseException error) {
        String body = error.getResponseBodyAsString();
        return body.contains("search_context_missing_exception")
                || body.contains("point_in_time_missing_exception");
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
        // 启动回灌发生在 main 线程，没有任何 HTTP 入口为它生成 traceId。
        // 这里主动生成一个，保证「一次启动回灌」的所有批次日志能按同一个 id 串起来；
        // job= 是给后台任务用的检索锚点，日志里按关键字 startup-course-reindex 即可过滤。
        boolean owner = TraceContext.get() == null;
        if (owner) {
            TraceContext.getOrGenerate();
        }
        try {
            log.info("课程 ES 启动回灌开始 job=startup-course-reindex traceId={}", TraceContext.get());
            ensureInitialized();
            log.info("课程 ES 启动回灌结束 job=startup-course-reindex traceId={}", TraceContext.get());
        } catch (RestClientException error) {
            log.error("课程 ES 启动回灌失败 job=startup-course-reindex，首次搜索时将重试", error);
        } finally {
            if (owner) {
                TraceContext.clear();
            }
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
        int candidateLimit = Math.multiplyExact(page + 1, size);
        List<Double> queryVector = embeddings.embed(List.of(keyword)).get(0);
        // 分别召回精确关键词、错字容错和语义候选，再统一融合排序。
        JsonNode exact = searchEs(queryBody(keyword, subjectType, candidateLimit));
        JsonNode typo = searchEs(typoQueryBody(keyword, subjectType, candidateLimit));
        JsonNode semantic = searchEs(vectorQueryBody(queryVector, subjectType, candidateLimit));

        List<SearchHit> exactHits = parseHits(exact, true);
        List<SearchHit> typoHits = parseHits(typo, true);
        List<SearchHit> semanticHits = parseHits(semantic, false);
        List<SearchHit> fused = fuseHits(exactHits, typoHits, semanticHits);
        int start = Math.min(page * size, fused.size());
        int end = Math.min(start + size, fused.size());
        JsonNode total = typo.path("hits").path("total");
        long lexicalTotal = total.isNumber() ? total.asLong() : total.path("value").asLong();
        return new SearchResponse(fused.subList(start, end), Math.max(lexicalTotal, fused.size()));
    }

    private JsonNode searchEs(Map<String, Object> body) {
        JsonNode response = elasticsearch.post().uri("/{index}/_search", index)
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        if (response == null) throw new RestClientException("Elasticsearch returned an empty search response");
        return response;
    }

    private List<SearchHit> parseHits(JsonNode response, boolean withHighlights) {
        List<SearchHit> hits = new ArrayList<>();
        for (JsonNode hit : response.path("hits").path("hits")) {
            String id = hit.path("_id").asString("");
            if (!id.isEmpty()) {
                hits.add(new SearchHit(id, hit.path("_score").asDouble(),
                        withHighlights ? parseHighlights(hit.path("highlight")) : List.of()));
            }
        }
        return hits;
    }

    static List<SearchHit> fuseHits(List<SearchHit> exactHits, List<SearchHit> typoHits,
                                    List<SearchHit> semanticHits) {
        Map<String, RankedHit> ranked = new HashMap<>();
        for (int i = 0; i < exactHits.size(); i++) {
            SearchHit hit = exactHits.get(i);
            RankedHit item = ranked.computeIfAbsent(hit.id(), ignored -> new RankedHit(hit.id()));
            item.exactRank = i + 1;
            item.highlights = hit.highlights();
            item.score += 2.0 / (RRF_CONSTANT + i + 1);
        }
        for (int i = 0; i < typoHits.size(); i++) {
            SearchHit hit = typoHits.get(i);
            RankedHit item = ranked.computeIfAbsent(hit.id(), ignored -> new RankedHit(hit.id()));
            item.typoRank = i + 1;
            if (item.highlights.isEmpty()) item.highlights = hit.highlights();
            item.score += 1.0 / (RRF_CONSTANT + i + 1);
        }
        for (int i = 0; i < semanticHits.size(); i++) {
            SearchHit hit = semanticHits.get(i);
            RankedHit item = ranked.computeIfAbsent(hit.id(), ignored -> new RankedHit(hit.id()));
            item.semanticRank = i + 1;
            item.score += 1.0 / (RRF_CONSTANT + i + 1);
        }
        // 精确 BM25 命中优先，其他候选再按融合分及各路排名稳定排序。
        return ranked.values().stream()
                .sorted(Comparator.comparingInt((RankedHit hit) -> hit.exactRank)
                        .thenComparing(Comparator.comparingDouble((RankedHit hit) -> hit.score).reversed())
                        .thenComparingInt(hit -> hit.typoRank)
                        .thenComparingInt(hit -> hit.semanticRank)
                        .thenComparing(hit -> hit.id))
                .map(hit -> new SearchHit(hit.id, hit.score, hit.highlights))
                .toList();
    }

    static Map<String, Object> queryBody(String keyword, Integer subjectType, int size) {
        Map<String, Object> exactMatch = Map.of("multi_match", Map.of(
                "query", keyword,
                "type", "best_fields",
                "fields", List.of("courseName^4", "college^2", "teacherName^2", "intro"),
                "operator", "and",
                "boost", 4));
        return lexicalBody(List.of(exactMatch), subjectType, size);
    }

    static Map<String, Object> typoQueryBody(String keyword, Integer subjectType, int size) {
        Map<String, Object> exactMatch = Map.of("multi_match", Map.of(
                "query", keyword,
                "type", "best_fields",
                "fields", List.of("courseName^4", "college^2", "teacherName^2", "intro"),
                "operator", "and",
                "boost", 4));
        Map<String, Object> fuzzyMatch = Map.of("multi_match", Map.of(
                "query", keyword,
                "type", "best_fields",
                "fields", List.of("courseName^4", "college^2", "teacherName^2", "intro"),
                "boost", 0.5,
                "fuzziness", "AUTO:1,3",
                "prefix_length", 0,
                "max_expansions", 25,
                "fuzzy_transpositions", true,
                "operator", "and"));
        List<Map<String, Object>> should = new ArrayList<>(List.of(exactMatch, fuzzyMatch));
        // 较长中文查询才启用字符 n-gram，避免短词产生过多误召回。
        if (keyword.codePointCount(0, keyword.length()) >= 4) {
            should.add(Map.of("match", Map.of("courseName.chars", Map.of(
                    "query", compactKeyword(keyword),
                    "boost", 0.25,
                    "minimum_should_match", "60%"))));
        }
        return lexicalBody(should, subjectType, size);
    }

    private static Map<String, Object> lexicalBody(List<Map<String, Object>> should, Integer subjectType, int size) {
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", List.of(Map.of("bool", Map.of(
                "should", should,
                "minimum_should_match", 1))));
        if (subjectType != null) {
            bool.put("filter", List.of(Map.of("term", Map.of("subjectType", subjectType))));
        }
        return Map.of(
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

    static Map<String, Object> vectorQueryBody(List<Double> queryVector, Integer subjectType, int size) {
        Map<String, Object> knn = new LinkedHashMap<>();
        knn.put("field", "embedding");
        knn.put("query_vector", queryVector);
        knn.put("k", size);
        // 随页码扩大候选集，保证融合后仍能取到当前页所需结果。
        knn.put("num_candidates", Math.min(10_000, Math.max(size, size * 2)));
        if (subjectType != null) {
            knn.put("filter", Map.of("term", Map.of("subjectType", subjectType)));
        }
        return Map.of("size", size, "track_total_hits", false, "knn", knn);
    }

    static Map<String, Object> suggestionBody(String keyword, Integer subjectType) {
        List<Map<String, Object>> should = new ArrayList<>(List.of(
                Map.of("match_phrase_prefix", Map.of("courseName", Map.of(
                                "query", keyword, "max_expansions", 25, "boost", 3))),
                Map.of("match", Map.of("courseName", Map.of(
                                "query", keyword,
                                "fuzziness", "AUTO:1,3",
                                "prefix_length", 0,
                                "max_expansions", 25,
                                "fuzzy_transpositions", true,
                                "operator", "and")))));
        if (keyword.codePointCount(0, keyword.length()) >= 4) {
            should.add(Map.of("match", Map.of("courseName.chars", Map.of(
                    "query", compactKeyword(keyword),
                    "boost", 0.5,
                    "minimum_should_match", "60%"))));
        }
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

    private static String compactKeyword(String keyword) {
        return keyword.replaceAll("\\s+", "");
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
            clearIndexDocuments();
            for (int start = 0; start < documents.size(); start += BULK_BATCH_SIZE) {
                bulkIndex(documents.subList(start, Math.min(start + BULK_BATCH_SIZE, documents.size())));
            }
            initialized = true;
            log.info("课程 ES 索引回灌完成，publishedCourses={}", documents.size());
        }
    }

    private void clearIndexDocuments() {
        JsonNode response = elasticsearch.post().uri("/{index}/_delete_by_query?refresh=true", index)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("query", Map.of("match_all", Map.of())))
                .retrieve().body(JsonNode.class);
        if (response == null) {
            throw new RestClientException("Elasticsearch returned an empty index cleanup response");
        }
        JsonNode failures = response.path("failures");
        if (failures.isArray() && !failures.isEmpty()) {
            throw new RestClientException("Elasticsearch index cleanup failed: " + failures);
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
            log.debug("课程搜索索引已存在，忽略重复创建 index={}", index);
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
                        "course_search", Map.of("type", "custom", "tokenizer", "ik_smart"),
                        "course_chars", Map.of("type", "custom", "tokenizer", "course_char_grams")),
                        "tokenizer", Map.of("course_char_grams", Map.of(
                                "type", "ngram", "min_gram", 1, "max_gram", 3,
                                "token_chars", List.of("letter", "digit")))),
                        "index.max_ngram_diff", 2),
                "mappings", Map.of("properties", Map.of(
                        "id", Map.of("type", "keyword"),
                        "courseName", Map.of("type", "text", "analyzer", "course_index",
                                "search_analyzer", "course_search", "fields", Map.of(
                                        "keyword", Map.of("type", "keyword"),
                                        "chars", Map.of("type", "text", "analyzer", "course_chars",
                                                "search_analyzer", "course_chars"))),
                        "subjectType", Map.of("type", "integer"),
                        "college", textField,
                        "intro", textField,
                        "teacherName", textField,
                        "embedding", Map.of("type", "dense_vector",
                                "dims", embeddings.dimensions(),
                                "index", true,
                                "similarity", "cosine"))));
    }

    private void bulkIndex(List<CourseIndexDocument> documents) {
        if (documents.isEmpty()) return;
        // 分批生成向量，限制单次 Embedding 请求的输入规模。
        for (int start = 0; start < documents.size(); start += EMBEDDING_BATCH_SIZE) {
            List<CourseIndexDocument> batch = documents.subList(start,
                    Math.min(start + EMBEDDING_BATCH_SIZE, documents.size()));
            List<List<Double>> vectors = embeddings.embed(batch.stream().map(this::embeddingText).toList());
            StringBuilder payload = new StringBuilder();
            for (int i = 0; i < batch.size(); i++) {
                CourseIndexDocument document = batch.get(i);
                payload.append(writeJson(Map.of("index", Map.of("_id", document.id())))).append('\n');
                payload.append(writeJson(indexSource(document, vectors.get(i)))).append('\n');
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
        List<Double> vector = embeddings.embed(List.of(embeddingText(document))).get(0);
        elasticsearch.put().uri("/{index}/_doc/{id}", index, document.id())
                .contentType(MediaType.APPLICATION_JSON).body(indexSource(document, vector))
                .retrieve().toBodilessEntity();
    }

    private String embeddingText(CourseIndexDocument document) {
        // 用课程相关字段共同生成向量，跳过空值避免无意义分隔符。
        return Stream.of(document.courseName(), document.college(), document.teacherName(), document.intro())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining("。"));
    }

    private Map<String, Object> indexSource(CourseIndexDocument document, List<Double> vector) {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("id", document.id());
        source.put("courseName", document.courseName());
        source.put("subjectType", document.subjectType());
        source.put("college", document.college());
        source.put("intro", document.intro());
        source.put("teacherName", document.teacherName());
        source.put("embedding", vector);
        return source;
    }

    private String writeJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JacksonException error) {
            throw new IllegalStateException("Unable to encode course search document", error);
        }
    }

    record SearchHit(String id, double score, List<CourseHighlight> highlights) {}

    private record CursorState(String pitId, List<Object> sortValues, long total, long consumed,
                               String fingerprint, long studentId) {}

    private record SearchResponse(List<SearchHit> hits, long total) {}

    private static final class RankedHit {
        private final String id;
        private int exactRank = Integer.MAX_VALUE;
        private int typoRank = Integer.MAX_VALUE;
        private int semanticRank = Integer.MAX_VALUE;
        private double score;
        private List<CourseHighlight> highlights = List.of();

        private RankedHit(String id) {
            this.id = id;
        }
    }
}
