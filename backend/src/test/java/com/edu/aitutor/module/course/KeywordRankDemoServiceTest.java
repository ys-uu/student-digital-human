package com.edu.aitutor.module.course;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeywordRankDemoServiceTest {
    private static final String BASE_URL = "http://localhost:9200";
    private static final String INDEX = "keyword-rank-demo-test-snapshot";

    @Test
    void jumpsDirectlyToTheRequestedRankRangeAndReportsSnapshotTotals() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectManifest(server, 10_000_000);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_search"))
                .andExpect(content().string(containsString("\"gte\":4100001")))
                .andExpect(content().string(containsString("\"lte\":4100010")))
                .andExpect(content().string(containsString("\"sort\":[{\"rank\":{\"order\":\"asc\"}}]")))
                .andRespond(withSuccess("""
                        {"hits":{"hits":[
                          {"_source":{"rank":4100001,"sourceId":"04100001","ordinal":4100001,"content":"fulltext search document 04100001"}},
                          {"_source":{"rank":4100002,"sourceId":"04100002","ordinal":4100002,"content":"fulltext search document 04100002"}},
                          {"_source":{"rank":4100003,"sourceId":"04100003","ordinal":4100003,"content":"fulltext search document 04100003"}},
                          {"_source":{"rank":4100004,"sourceId":"04100004","ordinal":4100004,"content":"fulltext search document 04100004"}},
                          {"_source":{"rank":4100005,"sourceId":"04100005","ordinal":4100005,"content":"fulltext search document 04100005"}},
                          {"_source":{"rank":4100006,"sourceId":"04100006","ordinal":4100006,"content":"fulltext search document 04100006"}},
                          {"_source":{"rank":4100007,"sourceId":"04100007","ordinal":4100007,"content":"fulltext search document 04100007"}},
                          {"_source":{"rank":4100008,"sourceId":"04100008","ordinal":4100008,"content":"fulltext search document 04100008"}},
                          {"_source":{"rank":4100009,"sourceId":"04100009","ordinal":4100009,"content":"fulltext search document 04100009"}},
                          {"_source":{"rank":4100010,"sourceId":"04100010","ordinal":4100010,"content":"fulltext search document 04100010"}}
                        ]}}
                        """, MediaType.APPLICATION_JSON));

        var result = new KeywordRankDemoService(builder, BASE_URL, INDEX).search("fulltext search", 410_001, 10);

        assertEquals(10_000_000, result.total());
        assertEquals(1_000_000, result.totalPages());
        assertEquals(410_001, result.page());
        assertEquals(4_100_001, result.records().get(0).rank());
        assertEquals(4_100_010, result.records().get(result.records().size() - 1).rank());
        assertEquals("ordinal asc, id asc", result.sort());
        server.verify();
    }

    @Test
    void readsTheFinalPartialPageByRankRange() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectManifest(server, 12);
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_search"))
                .andExpect(content().string(containsString("\"gte\":11")))
                .andExpect(content().string(containsString("\"lte\":12")))
                .andRespond(withSuccess("""
                        {"hits":{"hits":[
                          {"_source":{"rank":11,"sourceId":"00000011","ordinal":11,"content":"fulltext search"}},
                          {"_source":{"rank":12,"sourceId":"00000012","ordinal":12,"content":"fulltext search"}}
                        ]}}
                        """, MediaType.APPLICATION_JSON));

        var result = new KeywordRankDemoService(builder, BASE_URL, INDEX).search("fulltext search", 2, 10);

        assertEquals(2, result.totalPages());
        assertEquals(2, result.records().size());
        assertEquals(12, result.records().get(result.records().size() - 1).rank());
        server.verify();
    }

    @Test
    void emptySnapshotHasZeroPagesAndAnEmptyFirstPage() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectManifest(server, 0);

        var result = new KeywordRankDemoService(builder, BASE_URL, INDEX).search("fulltext search", 1, 10);

        assertEquals(0, result.total());
        assertEquals(0, result.totalPages());
        assertEquals(0, result.records().size());
        server.verify();
    }

    @Test
    void rejectsUnsupportedKeywordAndInvalidOrOutOfRangePages() {
        KeywordRankDemoService service = new KeywordRankDemoService(RestClient.builder(), BASE_URL, INDEX);
        assertEquals(ErrorCode.PARAM_ERROR, assertThrows(BusinessException.class,
                () -> service.search("another keyword", 1, 10)).getCode());
        assertEquals(ErrorCode.PARAM_ERROR, assertThrows(BusinessException.class,
                () -> service.search("fulltext search", 0, 10)).getCode());

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectManifest(server, 12);
        BusinessException error = assertThrows(BusinessException.class,
                () -> new KeywordRankDemoService(builder, BASE_URL, INDEX).search("fulltext search", 3, 10));
        assertEquals(ErrorCode.PARAM_ERROR, error.getCode());
        server.verify();
    }

    @Test
    void pageCountRoundsUpAndReportsNoPagesForEmptySnapshots() {
        assertEquals(0, KeywordRankDemoService.pageCount(0, 10));
        assertEquals(1, KeywordRankDemoService.pageCount(1, 10));
        assertEquals(2, KeywordRankDemoService.pageCount(11, 10));
        assertEquals(1_000_000, KeywordRankDemoService.pageCount(10_000_000, 10));
    }

    private static void expectManifest(MockRestServiceServer server, long total) {
        server.expect(requestTo(BASE_URL + "/" + INDEX + "/_doc/manifest"))
                .andRespond(withSuccess("""
                        {"found":true,"_source":{"schemaVersion":1,"pageSize":10,
                          "keyword":"fulltext search","sort":"ordinal asc, id asc","total":%d}}
                        """.formatted(total), MediaType.APPLICATION_JSON));
    }
}
