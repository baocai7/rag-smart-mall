package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** OpenAI-compatible Chat adapter. It never logs or retains provider payloads. */
@Component
public class OpenAiCompatibleChatClient implements ChatClient {

    private final ChatProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build());
    }

    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            HttpClient httpClient) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
    }

    @Override
    public ChatCompletion complete(ChatRequest request) {
        validateRequest(request);
        ensureConfigured();
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                HttpResponse<String> response = sendCompletion(request, false);
                if (retryable(response.statusCode())) {
                    if (attempt < properties.maxRetries()) {
                        sleep(attempt);
                        continue;
                    }
                    throw new ChatProviderUnavailableException();
                }
                handleRejected(response.statusCode(), response.body());
                return parseCompletion(response.body());
            } catch (RetryableTransportException exception) {
                if (attempt >= properties.maxRetries()) {
                    throw new ChatProviderUnavailableException();
                }
                sleep(attempt);
            }
        }
        throw new ChatProviderUnavailableException();
    }

    @Override
    public void stream(ChatRequest request, Consumer<ChatDelta> sink) {
        validateRequest(request);
        Objects.requireNonNull(sink, "sink");
        ensureConfigured();
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                HttpResponse<Stream<String>> response = sendStream(request);
                if (retryable(response.statusCode())) {
                    close(response.body());
                    if (attempt < properties.maxRetries()) {
                        sleep(attempt);
                        continue;
                    }
                    throw new ChatProviderUnavailableException();
                }
                handleRejected(response.statusCode(), null);
                consumeStream(response.body(), sink);
                return;
            } catch (RetryableTransportException exception) {
                if (attempt >= properties.maxRetries()) {
                    throw new ChatProviderUnavailableException();
                }
                sleep(attempt);
            }
        }
        throw new ChatProviderUnavailableException();
    }

    private HttpResponse<String> sendCompletion(ChatRequest request, boolean stream) {
        try {
            return httpClient.send(buildRequest(request, stream), HttpResponse.BodyHandlers.ofString());
        } catch (IOException exception) {
            throw new RetryableTransportException();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ChatProviderUnavailableException("CHAT_PROVIDER_INTERRUPTED: Chat request was interrupted.");
        }
    }

    private HttpResponse<Stream<String>> sendStream(ChatRequest request) {
        try {
            return httpClient.send(buildRequest(request, true), HttpResponse.BodyHandlers.ofLines());
        } catch (IOException exception) {
            throw new RetryableTransportException();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ChatProviderUnavailableException("CHAT_PROVIDER_INTERRUPTED: Chat request was interrupted.");
        }
    }

    private HttpRequest buildRequest(ChatRequest request, boolean stream) {
        String payload = objectMapper.createObjectNode()
                .put("model", properties.modelName())
                .put("stream", stream)
                .put("temperature", request.temperature())
                .put("max_tokens", request.maxTokens())
                .set("messages", objectMapper.valueToTree(request.messages().stream()
                        .map(message -> java.util.Map.of("role", message.role(), "content", message.content()))
                        .toList()))
                .toString();
        return HttpRequest.newBuilder(endpoint())
                .timeout(properties.requestTimeout())
                .header("Authorization", "Bearer " + properties.apiKey())
                .header("Content-Type", "application/json")
                .header("Accept", stream ? "text/event-stream" : "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();
    }

    private ChatCompletion parseCompletion(String body) {
        JsonNode root = readJson(body, "Chat provider response is invalid JSON.");
        JsonNode choice = firstChoice(root);
        String text = choice.path("message").path("content").isTextual()
                ? choice.path("message").path("content").textValue() : "";
        String finish = choice.path("finish_reason").isTextual()
                ? choice.path("finish_reason").textValue() : "";
        if (text == null || text.length() > 50_000) {
            throw new IllegalStateException("Chat provider returned an invalid completion.");
        }
        return new ChatCompletion(text, finish, usage(root.path("usage")));
    }

    private void consumeStream(Stream<String> lines, Consumer<ChatDelta> sink) {
        Objects.requireNonNull(lines, "lines");
        try (lines) {
            boolean done = false;
            for (String line : (Iterable<String>) lines::iterator) {
                if (line == null || !line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if (data.isEmpty()) {
                    continue;
                }
                if ("[DONE]".equals(data)) {
                    sink.accept(new ChatDelta("", true, "", ChatClient.Usage.empty()));
                    done = true;
                    break;
                }
                JsonNode root = readJson(data, "Chat provider stream event is invalid.");
                JsonNode choice = firstChoice(root);
                String text = choice.path("delta").path("content").isTextual()
                        ? choice.path("delta").path("content").textValue() : "";
                String finish = choice.path("finish_reason").isTextual()
                        ? choice.path("finish_reason").textValue() : "";
                sink.accept(new ChatDelta(text, false, finish, usage(root.path("usage"))));
            }
            if (!done) {
                throw new ChatProviderUnavailableException("CHAT_PROVIDER_UNAVAILABLE: Chat stream ended without completion.");
            }
        } catch (ChatProviderUnavailableException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new ChatProviderUnavailableException();
        }
    }

    private JsonNode firstChoice(JsonNode root) {
        JsonNode choices = root == null ? null : root.get("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty() || !choices.get(0).isObject()) {
            throw new IllegalStateException("Chat provider response has no valid choice.");
        }
        return choices.get(0);
    }

    private ChatClient.Usage usage(JsonNode usage) {
        if (usage == null || !usage.isObject()) {
            return ChatClient.Usage.empty();
        }
        return new ChatClient.Usage(nonNegativeInt(usage, "prompt_tokens"),
                nonNegativeInt(usage, "completion_tokens"), nonNegativeInt(usage, "total_tokens"));
    }

    private int nonNegativeInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isIntegralNumber() && value.canConvertToInt()
                && value.intValue() >= 0 ? value.intValue() : 0;
    }

    private JsonNode readJson(String body, String message) {
        try {
            JsonNode root = body == null ? null : objectMapper.readTree(body);
            if (root == null || !root.isObject()) {
                throw new IllegalStateException(message);
            }
            return root;
        } catch (IOException exception) {
            throw new IllegalStateException(message);
        }
    }

    private void handleRejected(int status, String body) {
        if (status >= 200 && status < 300) {
            return;
        }
        if (isQuota(status, body)) {
            throw new ChatProviderQuotaExhaustedException();
        }
        throw new IllegalStateException("Chat provider rejected the request.");
    }

    private boolean isQuota(int status, String body) {
        if (status < 400 || status >= 500 || body == null) {
            return false;
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            return quotaCode(root == null ? null : root.path("error").path("code"))
                    || quotaCode(root == null ? null : root.path("code"));
        } catch (IOException exception) {
            return false;
        }
    }

    private boolean quotaCode(JsonNode code) {
        return code != null && code.isTextual()
                && ("AllocationQuota.FreeTierOnly".equals(code.textValue())
                || "insufficient_quota".equals(code.textValue()));
    }

    private boolean retryable(int status) {
        return status == 429 || status >= 500 && status <= 599;
    }

    private void ensureConfigured() {
        if (!properties.configured()) {
            throw new ChatProviderUnavailableException(
                    "CHAT_PROVIDER_UNAVAILABLE: Chat provider is not configured.");
        }
    }

    private void validateRequest(ChatRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Chat request must not be null.");
        }
    }

    private URI endpoint() {
        URI base;
        try {
            base = URI.create(properties.baseUrl().replaceAll("/+$", ""));
        } catch (IllegalArgumentException exception) {
            throw new ChatProviderUnavailableException("CHAT_PROVIDER_UNAVAILABLE: Chat provider URL is invalid.");
        }
        String host = base.getHost();
        boolean localHttp = "http".equalsIgnoreCase(base.getScheme())
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                || "[::1]".equals(host));
        if (host == null || base.getUserInfo() != null || base.getQuery() != null
                || base.getFragment() != null
                || !("https".equalsIgnoreCase(base.getScheme()) || localHttp)) {
            throw new ChatProviderUnavailableException(
                    "CHAT_PROVIDER_UNAVAILABLE: Chat provider requires HTTPS or loopback HTTP.");
        }
        String value = base.toString();
        return URI.create(value.endsWith("/v1") ? value + "/chat/completions"
                : value + "/v1/chat/completions");
    }

    private void sleep(int attempt) {
        try {
            Thread.sleep(Math.min(1_000L, 100L << attempt));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ChatProviderUnavailableException(
                    "CHAT_PROVIDER_INTERRUPTED: Chat retry was interrupted.");
        }
    }

    private void close(Stream<String> lines) {
        if (lines != null) {
            lines.close();
        }
    }

    private static final class RetryableTransportException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
