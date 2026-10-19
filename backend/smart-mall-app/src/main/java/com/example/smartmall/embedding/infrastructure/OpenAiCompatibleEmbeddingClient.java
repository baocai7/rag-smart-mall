package com.example.smartmall.embedding.infrastructure;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.shared.model.ModelCallBudget;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
    private final ModelCallBudget budget;

    @Autowired
    public OpenAiCompatibleEmbeddingClient(EmbeddingProperties properties, ObjectMapper objectMapper,
            ModelCallBudget budget) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build(), budget);
    }

    public OpenAiCompatibleEmbeddingClient(EmbeddingProperties properties, ObjectMapper objectMapper,
            HttpClient httpClient, ModelCallBudget budget) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.budget = java.util.Objects.requireNonNull(budget, "budget");
    }

    @Override
    public int maxBatchSize() {
        return properties.maxBatchSize();
    }

    @Override
    public List<EmbeddingVector> embed(List<String> texts) {
        validateInput(texts);
        if (!properties.configured()) {
            throw new IllegalStateException(
                    "Embedding provider is not configured; set base URL, API key and dimensions.");
        }
        return requestWithRetry(List.copyOf(texts));
    }

    private List<EmbeddingVector> requestWithRetry(List<String> texts) {
        URI endpoint = endpoint();
        RuntimeException lastFailure = null;
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                return request(texts, endpoint);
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

    private List<EmbeddingVector> request(List<String> texts, URI endpoint) {
        String payload = objectMapper.createObjectNode()
                .put("model", properties.modelName())
                .put("dimensions", properties.dimensions())
                .set("input", objectMapper.valueToTree(texts)).toString();
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(properties.requestTimeout())
                .header("Authorization", "Bearer " + properties.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();
        HttpResponse<String> response;
        budget.consume(ModelCallBudget.Kind.EMBEDDING);
        try {
            response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString());
        } catch (IOException exception) {
            // Transport diagnostics may contain credentials or provider content.
            throw new RetryableEmbeddingException("Embedding provider request failed.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding request was interrupted.");
        }
        if (response.statusCode() >= 400 && response.statusCode() < 500
                && isQuotaExhausted(response.body())) {
            throw new EmbeddingQuotaExhaustedException();
        }
        if (response.statusCode() == 429
                || (response.statusCode() >= 500 && response.statusCode() <= 599)) {
            throw new RetryableEmbeddingException("Embedding provider is temporarily unavailable.");
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Embedding provider rejected the request.");
        }
        return parseResponse(response.body(), texts.size());
    }

    private boolean isQuotaExhausted(String body) {
        try {
            JsonNode root = body == null ? null : objectMapper.readTree(body);
            if (root == null) { return false; }
            return quotaCode(root.path("error").path("code")) || quotaCode(root.path("code"));
        } catch (IOException exception) {
            return false;
        }
    }

    private boolean quotaCode(JsonNode code) {
        return code.isTextual() && ("AllocationQuota.FreeTierOnly".equals(code.textValue())
                || "insufficient_quota".equals(code.textValue()));
    }

    private List<EmbeddingVector> parseResponse(String body, int expectedCount) {
        JsonNode root;
        try {
            root = body == null ? null : objectMapper.readTree(body);
        } catch (IOException exception) {
            // Invalid JSON is a protocol failure, not a retryable network failure.
            throw new IllegalStateException("Embedding provider response is invalid JSON.");
        }
        JsonNode data = root == null ? null : root.get("data");
        if (data == null || !data.isArray() || data.size() != expectedCount) {
            throw new IllegalStateException("Embedding provider returned an unexpected data array.");
        }
        List<EmbeddingVector> vectors = new ArrayList<>();
        boolean[] seen = new boolean[expectedCount];
        for (JsonNode item : data) {
            JsonNode indexNode = item.path("index");
            if (!indexNode.isIntegralNumber() || !indexNode.canConvertToInt()) {
                throw new IllegalStateException("Embedding provider response index is invalid.");
            }
            int index = indexNode.intValue();
            JsonNode values = item.path("embedding");
            if (index < 0 || index >= expectedCount || seen[index] || !values.isArray()) {
                throw new IllegalStateException("Embedding provider response item is invalid.");
            }
            seen[index] = true;
            if (values.size() != properties.dimensions()) {
                throw new EmbeddingDimensionMismatchException(
                        "Embedding provider returned a vector with an unexpected dimension.");
            }
            List<Double> numbers = new ArrayList<>(values.size());
            for (JsonNode value : values) {
                if (!value.isNumber() || !Double.isFinite(value.doubleValue())) {
                    throw new IllegalStateException("Embedding provider returned an invalid numeric value.");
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
        URI uri;
        try {
            uri = URI.create(base);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Embedding provider base URL is invalid.");
        }
        String host = uri.getHost();
        boolean localHttp = "http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                    || "[::1]".equals(host));
        if (host == null || uri.getUserInfo() != null || uri.getQuery() != null
                || uri.getFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme()) || localHttp)) {
            throw new IllegalStateException(
                    "Embedding provider requires HTTPS or loopback HTTP without URL credentials.");
        }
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
    }
}
