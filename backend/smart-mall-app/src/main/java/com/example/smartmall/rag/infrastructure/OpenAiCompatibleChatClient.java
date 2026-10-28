package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
import com.example.smartmall.shared.model.ModelCallBudget;
import com.example.smartmall.shared.model.ChatRequestTimeoutProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.BufferedReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** OpenAI-compatible Chat adapter. It never logs or retains provider payloads. */
@Component
public class OpenAiCompatibleChatClient implements ChatClient {

    private final ChatProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final ModelCallBudget budget;
    private final ChatRequestTimeoutProvider timeouts;

    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper, ModelCallBudget budget) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build(), budget);
    }

    @Autowired
    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            ModelCallBudget budget, ChatRequestTimeoutProvider timeouts) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build(), budget, timeouts);
    }

    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            HttpClient httpClient, ModelCallBudget budget) {
        this(properties, objectMapper, httpClient, budget, properties::requestTimeout);
    }

    public OpenAiCompatibleChatClient(ChatProperties properties, ObjectMapper objectMapper,
            HttpClient httpClient, ModelCallBudget budget, ChatRequestTimeoutProvider timeouts) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        this.budget = Objects.requireNonNull(budget, "budget");
        this.timeouts = Objects.requireNonNull(timeouts, "timeouts");
    }

    @Override
    public ChatCompletion complete(ChatRequest request) {
        validateRequest(request);
        ensureConfigured();
        for (int attempt = 0; attempt <= properties.maxRetries(); attempt++) {
            try {
                HttpResponse<String> response = sendCompletion(request, false);
                if (isQuota(response.statusCode(), response.body())) throw new ChatProviderQuotaExhaustedException();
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
                HttpResponse<InputStream> response = sendStream(request);
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    rejectStreamResponse(response);
                    if (attempt < properties.maxRetries()) {
                        sleep(attempt);
                        continue;
                    }
                    throw new ChatProviderUnavailableException();
                }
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
        HttpRequest httpRequest = buildRequest(request, stream);
        budget.consume(ModelCallBudget.Kind.CHAT);
        try {
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        } catch (IOException exception) {
            throw new RetryableTransportException();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Chat request was cancelled.");
        }
    }

    private HttpResponse<InputStream> sendStream(ChatRequest request) {
        HttpRequest httpRequest = buildRequest(request, true);
        budget.consume(ModelCallBudget.Kind.CHAT);
        try {
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException exception) {
            throw new RetryableTransportException();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Chat request was cancelled.");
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
                .timeout(timeouts.current())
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

    private void rejectStreamResponse(HttpResponse<InputStream> response) {
        String error = null;
        try (InputStream body = response.body()) {
            if (response.statusCode() >= 400 && response.statusCode() < 500 && body != null) {
                byte[] bytes = body.readNBytes(16_385);
                if (bytes.length <= 16_384) error = new String(bytes, StandardCharsets.UTF_8);
            }
        } catch (IOException exception) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException("Chat stream was cancelled.");
            throw new ChatProviderUnavailableException();
        }
        if (isQuota(response.statusCode(), error)) throw new ChatProviderQuotaExhaustedException();
        if (!retryable(response.statusCode())) handleRejected(response.statusCode(), null);
    }

    private void consumeStream(InputStream body, Consumer<ChatDelta> sink) {
        Objects.requireNonNull(body, "body");
        try (var lines = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            boolean done = false;
            int lineCount = 0;
            int outputCharacters = 0;
            for (String line = boundedLine(lines); line != null; line = boundedLine(lines)) {
                if (++lineCount > 20_000) throw new ChatProviderUnavailableException();
                if (!line.startsWith("data:")) {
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
                if (root.path("choices").isArray() && root.path("choices").isEmpty()
                        && root.path("usage").isObject()) {
                    sink.accept(new ChatDelta("", false, "", usage(root.path("usage"))));
                    continue;
                }
                JsonNode choice = firstChoice(root);
                String text = choice.path("delta").path("content").isTextual()
                        ? choice.path("delta").path("content").textValue() : "";
                String finish = choice.path("finish_reason").isTextual()
                        ? choice.path("finish_reason").textValue() : "";
                outputCharacters += text.length();
                if (outputCharacters > 50_000) throw new ChatProviderUnavailableException();
                sink.accept(new ChatDelta(text, false, finish, usage(root.path("usage"))));
            }
            if (!done) {
                throw new ChatProviderUnavailableException("CHAT_PROVIDER_UNAVAILABLE: Chat stream ended without completion.");
            }
        } catch (CancellationException | ChatProviderUnavailableException exception) {
            throw exception;
        } catch (IOException exception) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException("Chat stream was cancelled.");
            throw new ChatProviderUnavailableException();
        } catch (RuntimeException exception) {
            throw new ChatProviderUnavailableException();
        }
    }

    private String boundedLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = reader.read()) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException("Chat stream was cancelled.");
            if (value == '\n') break;
            if (line.length() >= 65_536) throw new ChatProviderUnavailableException();
            line.append((char) value);
        }
        return value == -1 && line.isEmpty() ? null : line.toString();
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
            throw new CancellationException("Chat retry was cancelled.");
        }
    }

    private static final class RetryableTransportException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
