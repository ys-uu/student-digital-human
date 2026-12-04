package com.edu.aitutor.module.course;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CourseEmbeddingClientTest {
    @Test
    void callsOpenAiCompatibleEmbeddingsEndpointAndValidatesConfiguredDimensions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://localhost:8081/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().json("""
                        {"model":"BAAI/bge-small-zh-v1.5","input":["机器学习","人工智能"]}
                        """))
                .andRespond(withSuccess("""
                        {"model":"BAAI/bge-small-zh-v1.5","data":[
                          {"embedding":[0.1,0.2],"index":0},
                          {"embedding":[0.3,0.4],"index":1}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        CourseEmbeddingClient client = new CourseEmbeddingClient(builder,
                "http://localhost:8081", "BAAI/bge-small-zh-v1.5", 2, new ObjectMapper());

        assertEquals(List.of(List.of(0.1, 0.2), List.of(0.3, 0.4)),
                client.embed(List.of("机器学习", "人工智能")));
        server.verify();
    }

    @Test
    void rejectsVectorDimensionMismatch() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://localhost:8081/embeddings"))
                .andRespond(withSuccess("""
                        {"data":[{"embedding":[0.1]}]}
                        """, MediaType.APPLICATION_JSON));
        CourseEmbeddingClient client = new CourseEmbeddingClient(builder,
                "http://localhost:8081", "BAAI/bge-small-zh-v1.5", 2, new ObjectMapper());

        assertThrows(org.springframework.web.client.RestClientException.class,
                () -> client.embed(List.of("机器学习")));
        server.verify();
    }

    @Test
    void reportsMissingEmbeddingEndpointInsteadOfSilentlyFallingBack() {
        CourseEmbeddingClient client = new CourseEmbeddingClient(RestClient.builder(),
                "", "BAAI/bge-small-zh-v1.5", 512, new ObjectMapper());

        assertThrows(org.springframework.web.client.RestClientException.class,
                () -> client.embed(List.of("机器学习")));
    }
}
