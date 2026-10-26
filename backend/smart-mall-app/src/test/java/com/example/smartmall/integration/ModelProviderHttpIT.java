package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;

import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;
import com.example.smartmall.embedding.infrastructure.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.rag.infrastructure.*;
import com.example.smartmall.shared.model.ModelCallBudget;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;

/** Real loopback HTTP traffic with synthetic payloads and placeholder credentials only. */
class ModelProviderHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final ChatClient.ChatRequest REQUEST = new ChatClient.ChatRequest(
            List.of(new ChatClient.Message("user", "synthetic question")), 64, 0);
    static final String DELTA = "data: {\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}\n\n";
    HttpServer server;
    ExecutorService serverThreads;
    String baseUrl;
    AtomicInteger calls;
    AtomicInteger reservations;
    ModelCallBudget budget;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverThreads = Executors.newCachedThreadPool();
        server.setExecutor(serverThreads);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        calls = new AtomicInteger();
        reservations = new AtomicInteger();
        budget = kind -> reservations.incrementAndGet();
    }

    @AfterEach
    void close() {
        if (server != null) server.stop(0);
        if (serverThreads != null) serverThreads.shutdownNow();
    }

    @Test
    void embeddingsSendExplicitDimensionsAndRestoreOutOfOrderVectors() throws Exception {
        context("/v1/embeddings", exchange -> {
            assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer synthetic-placeholder");
            var payload = JSON.readTree(exchange.getRequestBody().readAllBytes());
            assertThat(payload.path("dimensions").intValue()).isEqualTo(2);
            assertThat(payload.path("input").size()).isEqualTo(2);
            reply(exchange, 200, "application/json", "{\"data\":[{\"index\":1,\"embedding\":[3,4]},"
                    + "{\"index\":0,\"embedding\":[1,2]}]}");
        });
        var vectors = embeddings(2).embed(List.of("synthetic one", "synthetic two"));
        assertThat(vectors).extracting(vector -> vector.index()).containsExactly(0, 1);
        assertThat(vectors.getFirst().values()).containsExactly(1d, 2d);
        assertThat(calls.get()).isEqualTo(1);
        assertThat(reservations.get()).isEqualTo(1);
    }

    @Test
    void embeddingQuotaNeverRetriesAndProviderBodyNeverEscapes() {
        context("/v1/embeddings", exchange -> reply(exchange, 400, "application/json",
                "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\",\"message\":\"private-body\"}}"));
        assertThatThrownBy(() -> embeddings(2).embed(List.of("synthetic")))
                .isInstanceOf(EmbeddingQuotaExhaustedException.class).hasMessageNotContaining("private-body");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void embeddingTransientRetriesConsumeSeparateReservations() {
        context("/v1/embeddings", exchange -> reply(exchange, calls.get() < 3 ? 503 : 200,
                "application/json", calls.get() < 3 ? "{}" : "{\"data\":[{\"index\":0,\"embedding\":[1,2]}]}"));
        assertThat(embeddings(2).embed(List.of("synthetic"))).hasSize(1);
        assertThat(calls.get()).isEqualTo(3);
        assertThat(reservations.get()).isEqualTo(3);
    }

    @Test
    void exhaustedTransientEmbeddingRetriesExposeTypedSafeFailure() {
        context("/v1/embeddings", exchange -> reply(exchange, 503, "application/json", "private-body"));
        assertThatThrownBy(() -> embeddings(2).embed(List.of("synthetic")))
                .isInstanceOf(EmbeddingUnavailableException.class)
                .hasMessage("Embedding provider is temporarily unavailable.")
                .hasNoCause();
        assertThat(calls.get()).isEqualTo(3);
        assertThat(reservations.get()).isEqualTo(3);
    }

    @Test
    void streamingParsesSplitUtf8BytesAndUsageOnlyFrame() {
        context("/v1/chat/completions", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            byte[] bytes = (": keepalive\n\n" + DELTA
                    + "data: {\"choices\":[],\"usage\":{\"total_tokens\":5}}\n\n"
                    + "data: [DONE]\n\n").getBytes(StandardCharsets.UTF_8);
            try (var out = exchange.getResponseBody()) {
                for (byte value : bytes) { out.write(value); out.flush(); }
            }
        });
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();
        chat(2).stream(REQUEST, deltas::add);
        assertThat(deltas).extracting(ChatClient.ChatDelta::text).containsExactly("你好", "", "");
        assertThat(deltas.get(1).usage().totalTokens()).isEqualTo(5);
        assertThat(deltas.getLast().done()).isTrue();
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void quotaHttp429IsNotRetriedForStreamingOrCompletion() {
        context("/v1/chat/completions", exchange -> reply(exchange, 429, "application/json",
                "{\"error\":{\"code\":\"insufficient_quota\",\"message\":\"private-body\"}}"));
        assertThatThrownBy(() -> chat(2).stream(REQUEST, delta -> { }))
                .isInstanceOf(ChatProviderQuotaExhaustedException.class).hasMessageNotContaining("private-body");
        assertThat(calls.get()).isEqualTo(1);
        assertThatThrownBy(() -> chat(2).complete(REQUEST)).isInstanceOf(ChatProviderQuotaExhaustedException.class);
        assertThat(calls.get()).isEqualTo(2);
        assertThat(reservations.get()).isEqualTo(2);
    }

    @Test
    void streamCanRetryHttp503BeforeAnyTokens() {
        context("/v1/chat/completions", exchange -> reply(exchange, calls.get() == 1 ? 503 : 200,
                calls.get() == 1 ? "application/json" : "text/event-stream",
                calls.get() == 1 ? "{}" : DELTA + "data: [DONE]\n\n"));
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();
        chat(2).stream(REQUEST, deltas::add);
        assertThat(deltas).extracting(ChatClient.ChatDelta::text).containsExactly("你好", "");
        assertThat(calls.get()).isEqualTo(2);
        assertThat(reservations.get()).isEqualTo(2);
    }

    @Test
    void eofAfterPartialTokenFailsWithoutRestartingGeneration() {
        context("/v1/chat/completions", exchange -> reply(exchange, 200, "text/event-stream", DELTA));
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();
        assertThatThrownBy(() -> chat(2).stream(REQUEST, deltas::add))
                .isInstanceOf(ChatProviderUnavailableException.class);
        assertThat(deltas).hasSize(1);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void sinkCancellationPropagatesAndDoesNotRestartProvider() {
        context("/v1/chat/completions", exchange -> reply(exchange, 200, "text/event-stream",
                DELTA + DELTA + "data: [DONE]\n\n"));
        assertThatThrownBy(() -> chat(2).stream(REQUEST, delta -> { throw new CancellationException("test cancel"); }))
                .isInstanceOf(CancellationException.class);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void oversizedProviderFrameIsRejectedBeforeEmission() {
        context("/v1/chat/completions", exchange -> reply(exchange, 200, "text/event-stream",
                "data: " + "x".repeat(70_000) + "\n\n"));
        AtomicInteger emitted = new AtomicInteger();
        assertThatThrownBy(() -> chat(2).stream(REQUEST, delta -> emitted.incrementAndGet()))
                .isInstanceOf(ChatProviderUnavailableException.class);
        assertThat(emitted.get()).isZero();
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void executorDeadlineInterruptsStalledHttpBodyAndReleasesWorker() throws Exception {
        var headersSent = new CountDownLatch(1);
        var releaseServer = new CountDownLatch(1);
        context("/v1/chat/completions", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write(": waiting\n\n".getBytes(StandardCharsets.UTF_8));
            exchange.getResponseBody().flush();
            headersSent.countDown();
            try { releaseServer.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        var worker = Executors.newSingleThreadExecutor();
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        var finished = new CountDownLatch(1);
        try {
            var executions = new RagStreamExecutionService(worker, scheduler,
                    new RagStreamExecutionProperties(Duration.ofMillis(750), 1, 1));
            var handle = executions.start((token, sink) -> {
                try { chat(0).stream(REQUEST, delta -> token.throwIfCancelled()); }
                finally { finished.countDown(); }
            }, event -> { });
            assertThat(headersSent.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(handle.isCancelled()).isTrue();
            assertThat(worker.submit(() -> "worker-reused").get(2, TimeUnit.SECONDS)).isEqualTo("worker-reused");
            assertThat(calls.get()).isEqualTo(1);
        } finally {
            releaseServer.countDown();
            worker.shutdownNow();
            scheduler.shutdownNow();
        }
    }

    private OpenAiCompatibleEmbeddingClient embeddings(int retries) {
        return new OpenAiCompatibleEmbeddingClient(new EmbeddingProperties(baseUrl, "synthetic-placeholder",
                "text-embedding-v4", 2, Duration.ofSeconds(2), 10, retries), JSON, HttpClient.newHttpClient(), budget);
    }

    private OpenAiCompatibleChatClient chat(int retries) {
        return new OpenAiCompatibleChatClient(new ChatProperties(baseUrl, "synthetic-placeholder", "test-model",
                Duration.ofSeconds(2), retries, 64, 0), JSON, HttpClient.newHttpClient(), budget);
    }

    private void context(String path, com.sun.net.httpserver.HttpHandler handler) {
        server.createContext(path, exchange -> {
            calls.incrementAndGet();
            try { handler.handle(exchange); } finally { exchange.close(); }
        });
    }

    private void reply(HttpExchange exchange, int status, String type, String text) throws IOException {
        exchange.getRequestBody().readAllBytes();
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) { out.write(bytes); }
    }
}
