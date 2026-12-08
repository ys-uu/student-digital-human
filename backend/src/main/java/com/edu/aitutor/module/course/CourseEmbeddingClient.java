package com.edu.aitutor.module.course;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class CourseEmbeddingClient {
    private final RestClient client;
    private final String model;
    private final int dimensions;
    private final ObjectMapper json;

    @Autowired
    public CourseEmbeddingClient(
            @Value("${aitutor.course-search.embedding.endpoint:http://localhost:8081}") String endpoint,
            @Value("${aitutor.course-search.embedding.model:BAAI/bge-small-zh-v1.5}") String model,
            @Value("${aitutor.course-search.embedding.dimensions:512}") int dimensions,
            ObjectMapper json) {
        this(RestClient.builder(), endpoint, model, dimensions, json);
    }

    CourseEmbeddingClient(RestClient.Builder builder, String endpoint, String model, int dimensions,
                          ObjectMapper json) {
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("Course embedding model must be configured");
        }
        if (dimensions < 1) {
            throw new IllegalArgumentException("Course embedding dimensions must be positive");
        }
        this.client = endpoint == null || endpoint.isBlank()
                ? null
                : builder.baseUrl(endpoint)
                .requestFactory(new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                                .version(HttpClient.Version.HTTP_1_1)
                                .build()))
                .build();
        this.model = model;
        this.dimensions = dimensions;
        this.json = json;
    }

    public List<List<Double>> embed(List<String> inputs) {
        if (inputs.isEmpty()) return List.of();
        if (client == null) {
            throw new RestClientException("Course embedding endpoint is not configured");
        }
        JsonNode response = client.post().uri("/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("model", model, "input", inputs))
                .retrieve().body(JsonNode.class);
        if (response == null || !response.path("data").isArray()
                || response.path("data").size() != inputs.size()) {
            throw new RestClientException("Embedding service returned an invalid number of vectors");
        }

        List<List<Double>> vectors = new ArrayList<>(inputs.size());
        for (JsonNode item : response.path("data")) {
            JsonNode vector = item.path("embedding");
            if (!vector.isArray() || vector.size() != dimensions) {
                throw new RestClientException("Embedding vector dimension does not match configured dimension "
                        + dimensions);
            }
            List<Double> values = new ArrayList<>(dimensions);
            for (JsonNode value : vector) {
                if (!value.isNumber()) {
                    throw new RestClientException("Embedding service returned a non-numeric vector value");
                }
                values.add(value.asDouble());
            }
            vectors.add(List.copyOf(values));
        }
        return List.copyOf(vectors);
    }

    public int dimensions() {
        return dimensions;
    }
}
