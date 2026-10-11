package com.example.smartmall.embedding.infrastructure;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** OpenAI-compatible embedding adapter. Secrets and response bodies are never logged. */
@Component
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {

    private final EmbeddingProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public OpenAiCompatibleEmbeddingClient(EmbeddingProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build());
    }

    public OpenAiCompatibleEmbeddingClient(EmbeddingProperties properties, ObjectMapper objectMapper,
            HttpClient httpClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public List<EmbeddingVector> embed(List<String> texts) {
        validateInput(texts);
        if (!properties.configured()) {
            throw new IllegalStateException(
                    "Embedding provider is not configured; set base URL, API key and dimensions.");
        }
        List<EmbeddingVector> result = requestWithRetry(texts);
        if (result.size() != texts.size()) {
            throw new IllegalStateException("Embedding provider returned an unexpected item count.");
        }
        result.forEach(vector -> {
            if (vector.values().size() != properties.dimensions()) {
                throw new EmbeddingDimensionMismatchException(
                        "Embedding provider returned a vector with an unexpected dimension.");
            }
        });
        return result;
    }

    private List<EmbeddingVector> requestWithRetry(List<String> texts) {
        RuntimeException lastFailure = null;
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                return request(texts);
            } catch (RetryableEmbeddingException exception) {
                lastFailure = exception;
                if (attempt < properties.maxRetries()) {
                    sleep(attempt);
                }
            }
        }
        throw lastFailure == null
                ? new IllegalStateException("Embedding request failed.") : lastFailure;
    }

    private List<EmbeddingVector> request(List<String> texts) {
        try {
            String payload = objectMapper.createObjectNode()
                    .put("model", properties.modelName())
                    .set("input", objectMapper.valueToTree(texts)).toString();
            HttpRequest request = HttpRequest.newBuilder(endpoint())
                    .timeout(properties.requestTimeout())
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 429 || response.statusCode() >= 500) {
                throw new RetryableEmbeddingException("Embedding provider is temporarily unavailable.");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Embedding provider rejected the request.");
            }
            return parseResponse(response.body());
        } catch (IOException exception) {
            throw new RetryableEmbeddingException("Embedding provider request failed.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding request was interrupted.", exception);
        }
    }

    private List<EmbeddingVector> parseResponse(String body) throws IOException {
        JsonNode data = objectMapper.readTree(body).path("data");
        if (!data.isArray()) {
            throw new IllegalStateException("Embedding provider response has no data array.");
        }
        List<EmbeddingVector> vectors = new ArrayList<>();
        for (JsonNode item : data) {
            int index = item.path("index").asInt(-1);
            JsonNode values = item.path("embedding");
            if (index < 0 || !values.isArray()) {
                throw new IllegalStateException("Embedding provider response item is invalid.");
            }
            List<Double> numbers = new ArrayList<>(values.size());
            for (JsonNode value : values) {
                if (!value.isNumber()) {
                    throw new IllegalStateException("Embedding provider returned a non-numeric value.");
                }
                numbers.add(value.doubleValue());
            }
            vectors.add(new EmbeddingVector(index, numbers));
        }
        vectors.sort(Comparator.comparingInt(EmbeddingVector::index));
        return List.copyOf(vectors);
    }

    private URI endpoint() {
        String base = properties.baseUrl().replaceAll("/+$", "");
        return URI.create(base.endsWith("/v1") ? base + "/embeddings" : base + "/v1/embeddings");
    }

    private void validateInput(List<String> texts) {
        if (texts == null || texts.isEmpty() || texts.size() > properties.maxBatchSize()
                || texts.stream().anyMatch(text -> text == null || text.isBlank())) {
            throw new IllegalArgumentException("texts must contain 1 to maxBatchSize non-blank values.");
        }
    }

    private void sleep(int attempt) {
        try {
            Thread.sleep(Math.min(1000L, 100L << attempt));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding retry was interrupted.", exception);
        }
    }

    private static final class RetryableEmbeddingException extends RuntimeException {
        private RetryableEmbeddingException(String message) { super(message); }
        private RetryableEmbeddingException(String message, Throwable cause) { super(message, cause); }
    }
}
