package com.edu.aitutor.module.knowledge.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Java → Python AI 服务的内部调用客户端（X-Internal-Token，环境变量注入）。
 *
 * <p>调用接口：
 * <ul>
 *   <li>17.6.4 {@code POST /internal/ingest} 触发文档入库（异步，立即返回）</li>
 *   <li>{@code DELETE /internal/documents/{id}/vectors} 文档移除时按 document_id 清理 Qdrant 向量</li>
 * </ul>
 * 地址与 Token 均来自配置/环境变量，不写死在代码中。</p>
 */
@Component
public class KnowledgeIngestClient {

    private static final String TOKEN_HEADER = "X-Internal-Token";
    private static final String USER_AGENT = "aitutor-knowledge-service/1.0";

    @Value("${aitutor.knowledge.ai-service-base-url:http://localhost:8010}")
    private String aiServiceBaseUrl;

    @Value("${aitutor.internal.token:}")
    private String internalToken;

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    public KnowledgeIngestClient(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    /**
     * 触发入库；HTTP 非 2xx 或网络异常时抛出 IllegalStateException。
     */
    public void triggerIngest(Long documentId, Long kbId, String bucketName, String objectKey,
                              String fileType, String taskNo) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("documentId", documentId);
        body.put("kbId", kbId);
        body.put("bucketName", bucketName);
        body.put("objectKey", objectKey);
        body.put("fileType", fileType);
        body.put("taskNo", taskNo);
        String json;
        try {
            json = jsonMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException("序列化入库请求失败", e);
        }
        HttpRequest request = HttpRequest.newBuilder(uri("/internal/ingest"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header(TOKEN_HEADER, safeToken())
                .header("User-Agent", USER_AGENT)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        send(request, "触发入库");
    }

    /**
     * 通知 AI 服务按 document_id 清理 Qdrant 向量。失败仅返回 false，不抛出异常，
     * 由调用方记录告警，避免 Python 暂不可用时阻塞文档移除。
     */
    public boolean deleteDocumentVectors(Long documentId) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri("/internal/documents/" + documentId + "/vectors"))
                    .timeout(Duration.ofSeconds(5))
                    .header(TOKEN_HEADER, safeToken())
                    .header("User-Agent", USER_AGENT)
                    .DELETE()
                    .build();
            send(request, "清理文档向量");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void send(HttpRequest request, String action) {
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(action + "失败：AI 服务返回 HTTP " + response.statusCode()
                        + " " + abbreviate(response.body(), 160));
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(action + "被中断", e);
        } catch (Exception e) {
            throw new IllegalStateException(action + "失败：" + abbreviate(e.getMessage(), 160), e);
        }
    }

    private URI uri(String path) {
        String base = aiServiceBaseUrl == null || aiServiceBaseUrl.isBlank()
                ? "http://localhost:8010" : aiServiceBaseUrl.trim();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return URI.create(base + path);
    }

    private String safeToken() {
        return internalToken == null ? "" : internalToken;
    }

    private static String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
