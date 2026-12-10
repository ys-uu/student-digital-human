package com.edu.aitutor.module.course;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Embedding 客户端协议测试。
 *
 * <p>不用 MockRestServiceServer：CourseEmbeddingClient 构造时会用自己的
 * JdkClientHttpRequestFactory 覆盖 builder，mock 拦截器会被绕过，
 * 测试实际打到了 localhost:8081 的真实服务，是否通过取决于本机环境。
 * 这里改用进程内 HttpServer，测试自带服务端，结果稳定且不依赖 Docker。
 */
class CourseEmbeddingClientTest {

    private HttpServer server;
    private String endpoint;
    private final AtomicReference<String> lastBody = new AtomicReference<>("");

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** 启动一个只响应 /embeddings 的服务，返回固定 JSON */
    private void respondWith(String json) {
        server.createContext("/embeddings", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private CourseEmbeddingClient client(int dimensions) {
        return new CourseEmbeddingClient(RestClient.builder(), endpoint,
                "BAAI/bge-small-zh-v1.5", dimensions, new ObjectMapper());
    }

    @Test
    void callsOpenAiCompatibleEmbeddingsEndpointAndValidatesConfiguredDimensions() {
        respondWith("""
                {"model":"BAAI/bge-small-zh-v1.5","data":[
                  {"embedding":[0.1,0.2],"index":0},
                  {"embedding":[0.3,0.4],"index":1}
                ]}
                """);

        List<List<Double>> vectors = client(2).embed(List.of("机器学习", "人工智能"));

        assertEquals(List.of(List.of(0.1, 0.2), List.of(0.3, 0.4)), vectors);
        // 协议要求：model 与 input 原样发给 OpenAI 兼容接口
        assertTrue(lastBody.get().contains("\"model\":\"BAAI/bge-small-zh-v1.5\""));
        assertTrue(lastBody.get().contains("机器学习"));
    }

    @Test
    void rejectsVectorDimensionMismatch() {
        respondWith("""
                {"data":[{"embedding":[0.1]}]}
                """);

        assertThrows(org.springframework.web.client.RestClientException.class,
                () -> client(2).embed(List.of("机器学习")));
    }

    @Test
    void reportsMissingEmbeddingEndpointInsteadOfSilentlyFallingBack() {
        CourseEmbeddingClient client = new CourseEmbeddingClient(RestClient.builder(),
                "", "BAAI/bge-small-zh-v1.5", 512, new ObjectMapper());

        assertThrows(org.springframework.web.client.RestClientException.class,
                () -> client.embed(List.of("机器学习")));
    }
}
