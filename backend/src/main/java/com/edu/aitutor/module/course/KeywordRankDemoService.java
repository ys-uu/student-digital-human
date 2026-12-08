package com.edu.aitutor.module.course;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class KeywordRankDemoService {
    public static final String DEMO_KEYWORD = "fulltext search";
    public static final int DEFAULT_PAGE_SIZE = 10;
    private static final Logger log = LoggerFactory.getLogger(KeywordRankDemoService.class);
    private static final String EXPECTED_SORT = "ordinal asc, id asc";

    private final RestClient elasticsearch;
    private final String snapshotIndex;

    @Autowired
    public KeywordRankDemoService(
            @Value("${aitutor.course-search.endpoint:http://localhost:9200}") String endpoint,
            @Value("${aitutor.keyword-rank-demo.snapshot-index:keyword-rank-demo-v1-snapshot}") String snapshotIndex,
            @Value("${ES_USERNAME:}") String username,
            @Value("${ES_PASSWORD:}") String password) {
        this(RestClient.builder(), endpoint, snapshotIndex, username, password);
    }

    KeywordRankDemoService(RestClient.Builder builder, String endpoint, String snapshotIndex) {
        this(builder, endpoint, snapshotIndex, "", "");
    }

    KeywordRankDemoService(RestClient.Builder builder, String endpoint, String snapshotIndex,
                           String username, String password) {
        if (snapshotIndex == null || snapshotIndex.length() > 255
                || !snapshotIndex.matches("keyword-rank-demo-[a-z0-9]+(?:[.-][a-z0-9]+)*")) {
            throw new IllegalArgumentException("snapshot index must use the keyword-rank-demo- prefix");
        }
        if ((username == null || username.isBlank()) != (password == null || password.isBlank())) {
            throw new IllegalArgumentException("Set both ES_USERNAME and ES_PASSWORD, or neither.");
        }
        if (username != null && !username.isBlank()) {
            builder.defaultHeaders(headers -> headers.setBasicAuth(username, password));
        }
        this.elasticsearch = builder.baseUrl(endpoint).build();
        this.snapshotIndex = snapshotIndex;
    }

    public DemoPage search(String keyword, long page, int size) {
        if (keyword == null || !DEMO_KEYWORD.equals(keyword.trim())) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    "此演示仅支持固定关键词 “fulltext search”，不支持任意关键词排名跳转");
        }
        if (page < 1 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "页码必须大于 0，每页条数必须在 1 到 100 之间");
        }

        try {
            JsonNode manifest = readManifest();
            long total = manifest.path("total").asLong(-1);
            if (total < 0 || manifest.path("schemaVersion").asInt(-1) != 1
                    || manifest.path("pageSize").asInt(-1) != DEFAULT_PAGE_SIZE
                    || !DEMO_KEYWORD.equals(manifest.path("keyword").asString())
                    || !EXPECTED_SORT.equals(manifest.path("sort").asString())) {
                throw snapshotUnavailable();
            }
            long totalPages = pageCount(total, size);
            if (total > 0 && page > totalPages) {
                throw new BusinessException(ErrorCode.PARAM_ERROR,
                        "页码超出范围，当前共有 " + totalPages + " 页");
            }
            if (total == 0) {
                if (page != 1) {
                    throw new BusinessException(ErrorCode.PARAM_ERROR, "空结果集只能查看第 1 页");
                }
                return new DemoPage(DEMO_KEYWORD, EXPECTED_SORT, total, totalPages, page, size, List.of());
            }

            long firstRank = Math.addExact(Math.multiplyExact(page - 1, (long) size), 1);
            long lastRank = Math.min(total, Math.addExact(firstRank, size - 1L));
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("size", Math.toIntExact(lastRank - firstRank + 1));
            body.put("track_total_hits", false);
            body.put("query", Map.of("range", Map.of("rank", Map.of("gte", firstRank, "lte", lastRank))));
            body.put("sort", List.of(Map.of("rank", Map.of("order", "asc"))));
            body.put("_source", List.of("rank", "sourceId", "ordinal", "content"));

            JsonNode response = elasticsearch.post().uri("/{index}/_search", snapshotIndex)
                    .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
            if (response == null) throw new RestClientException("Empty keyword rank snapshot response");
            List<DemoRecord> records = new ArrayList<>();
            long expectedRank = firstRank;
            for (JsonNode hit : response.path("hits").path("hits")) {
                JsonNode source = hit.path("_source");
                long rank = source.path("rank").asLong(-1);
                String sourceId = source.path("sourceId").asString("");
                long ordinal = source.path("ordinal").asLong(-1);
                if (rank != expectedRank || ordinal != rank || !sourceId.equals(String.format("%08d", rank))) {
                    throw snapshotUnavailable();
                }
                records.add(new DemoRecord(rank, sourceId, ordinal, source.path("content").asString("")));
                expectedRank++;
            }
            if (expectedRank != Math.addExact(lastRank, 1)) throw snapshotUnavailable();
            return new DemoPage(DEMO_KEYWORD, EXPECTED_SORT, total, totalPages, page, size, records);
        } catch (BusinessException error) {
            throw error;
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == 404) throw snapshotUnavailable();
            log.error("关键词排名演示快照读取失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "演示快照暂不可用，请稍后重试");
        } catch (RestClientException | ArithmeticException error) {
            log.error("关键词排名演示快照读取失败", error);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "演示快照暂不可用或排名数据不完整");
        }
    }

    public static long pageCount(long total, int size) {
        if (total < 0 || size < 1) throw new IllegalArgumentException("total and size must be valid");
        return total == 0 ? 0 : 1 + (total - 1) / size;
    }

    private JsonNode readManifest() {
        JsonNode response = elasticsearch.get().uri("/{index}/_doc/manifest", snapshotIndex)
                .retrieve().body(JsonNode.class);
        if (response == null || !response.path("found").asBoolean()) throw snapshotUnavailable();
        return response.path("_source");
    }

    private BusinessException snapshotUnavailable() {
        return new BusinessException(ErrorCode.SYSTEM_ERROR,
                "独立关键词排名演示快照尚未准备好或校验失败，请先运行演示数据准备脚本");
    }

    public record DemoRecord(long rank, String sourceId, long ordinal, String content) {
    }

    public record DemoPage(String keyword, String sort, long total, long totalPages, long page, int size,
                           List<DemoRecord> records) {
    }
}
