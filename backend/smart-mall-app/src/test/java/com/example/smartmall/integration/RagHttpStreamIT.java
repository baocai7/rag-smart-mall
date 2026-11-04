package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.*;
import com.example.smartmall.rag.application.RagPromptVersionProvider;
import com.example.smartmall.rag.application.RagAnswerCompletionService;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.CitationSnapshot;
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
import com.example.smartmall.rag.domain.TraceSnapshot;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.rag.infrastructure.ChatProperties;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Real application HTTP, SQL, Redis and provider HTTP; retrieval decisions are synthetic fixtures. */
@Testcontainers
@Timeout(20)
@ActiveProfiles("rag-http-it")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "smart-mall.rag.request-rate.guest-requests-per-hour=1000",
        "smart-mall.rag.request-rate.user-requests-per-hour=2000",
        "smart-mall.rag.stream.timeout=4s", "smart-mall.rag.stream.pool-size=1",
        "smart-mall.rag.stream.queue-capacity=2", "smart-mall.rag.sse.heartbeat-interval=100ms",
        "smart-mall.chat.model-name=synthetic-model", "smart-mall.chat.api-key=synthetic-placeholder",
        "smart-mall.chat.max-retries=0", "smart-mall.chat.request-timeout=2s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "spring.data.redis.timeout=500ms", "spring.data.redis.connect-timeout=500ms"
})
class RagHttpStreamIT {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("rag_http_it").withUsername("test").withPassword("test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            .withExposedPorts(6379);
    static final ObjectMapper JSON = new ObjectMapper();
    static final String CONTENT = "Synthetic warranty evidence for application transport tests.";
    static final String ANSWER = "合成回答";
    static final String DELTA = "data: {\"choices\":[{\"delta\":{\"content\":\"" + ANSWER + "\"}}]}\n\n";
    static final String ORIGIN = "http://localhost:5173";
    static final String MODEL_PERMITS = "smart-mall:rag:{admission}:model";
    static final AtomicReference<Mode> MODE = new AtomicReference<>(Mode.SUCCESS);
    static final AtomicInteger PROVIDER_CALLS = new AtomicInteger();
    static volatile CountDownLatch providerEntered = new CountDownLatch(1);
    static volatile CountDownLatch releaseProvider = new CountDownLatch(1);
    static final ExecutorService PROVIDER_THREADS = Executors.newCachedThreadPool();
    static final HttpServer PROVIDER = provider();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("smart-mall.chat.base-url", () -> "http://127.0.0.1:" + PROVIDER.getAddress().getPort() + "/v1");
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ChatProperties chatProperties;
    @Autowired RagPromptVersionProvider promptVersions;
    @Autowired RagAnswerCompletionService completion;
    @Autowired RagConversationService conversations;
    @Autowired TraceIdGenerator ids;
    @MockitoBean RagKnowledgeRetrievalPort retrieval;
    final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    @BeforeEach
    void fixtures() {
        releaseProvider.countDown();
        providerEntered = new CountDownLatch(1);
        releaseProvider = new CountDownLatch(1);
        MODE.set(Mode.SUCCESS);
        PROVIDER_CALLS.set(0);
        // All fixture writes are confined to this disposable container, never the development database.
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) "
                + "VALUES (97500001, 'rag-http-fixture', 'synthetic', 'Fixture', 'ACTIVE')");
        jdbc.update("""
                INSERT IGNORE INTO sys_file_object
                    (id, bucket, object_key, original_name, content_type, size_bytes, sha256, biz_type)
                VALUES (97500002, 'rag-http-it', 'fixture.txt', 'fixture.txt', 'text/plain', 100,
                    UNHEX(SHA2('fixture',256)), 'KNOWLEDGE')
                """);
        jdbc.update("""
                INSERT IGNORE INTO ai_knowledge_source (id, source_code, source_type, title, created_by)
                VALUES (97500003, 'rag-http-fixture', 'MANUAL', 'Synthetic manual', 97500001)
                """);
        jdbc.update("""
                INSERT IGNORE INTO ai_knowledge_version (id, source_id, version_no, file_id, content_hash, status)
                VALUES (97500004, 97500003, 1, 97500002, UNHEX(SHA2('fixture',256)), 'ACTIVE')
                """);
        jdbc.update("""
                INSERT IGNORE INTO ai_knowledge_chunk
                    (id, source_id, knowledge_version_id, chunk_no, es_doc_id, content_hash, status)
                VALUES (97500005, 97500003, 97500004, 1, '97500004:1', UNHEX(SHA2(?,256)), 'INDEXED')
                """, CONTENT);
        // Prefer the existing active template if migrations seeded it; create one only if absent.
        jdbc.update("""
                INSERT INTO ai_prompt_template (id, template_code, name, purpose, created_by)
                SELECT 97500006, 'SHOPPING_RAG', 'Synthetic prompt', 'Transport test', 97500001
                WHERE NOT EXISTS (SELECT 1 FROM ai_prompt_template WHERE template_code = 'SHOPPING_RAG')
                """);
        jdbc.update("""
                INSERT INTO ai_prompt_version
                    (id, template_id, version_no, content, content_hash, variables_schema, status, created_by)
                SELECT 97500007, t.id, 999, 'Answer from {{context}}.', UNHEX(SHA2('fixture',256)),
                       JSON_OBJECT(), 'ACTIVE', 97500001
                FROM ai_prompt_template t WHERE t.template_code = 'SHOPPING_RAG'
                  AND NOT EXISTS (SELECT 1 FROM ai_prompt_version v WHERE v.template_id = t.id AND v.status = 'ACTIVE')
                """);
        String hash = jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=97500005", String.class);
        when(retrieval.retrieve(any(), any())).thenReturn(new RetrievalResult(1, 2,
                new Decision(DecisionType.ALLOW, List.of(new Candidate("97500003", "97500004", "97500005",
                        1, 1, hash, CONTENT, 0.9, true, null, CONTENT, "Synthetic manual", 1)), "synthetic")));
        assertThat(chatProperties.configured()).isTrue();
        assertThat(chatProperties.baseUrl()).startsWith("http://127.0.0.1:");
        assertThat(promptVersions.activeShoppingRag().id()).isPositive();
    }

    @AfterEach void releaseStalledProvider() { releaseProvider.countDown(); }
    @AfterAll static void closeProvider() { PROVIDER.stop(0); PROVIDER_THREADS.shutdownNow(); }

    @Test
    void completedStreamPersistsCitationsAndReplaysOnlyToOwnerWithoutRegeneration() throws Exception {
        Session session = session();
        Stream stream = stream(session);
        assertThat(stream.events()).extracting(Event::type)
                .containsExactly("accepted", "status", "retrieval", "status", "token", "citation", "done");
        Event accepted = stream.events().getFirst();
        String message = accepted.data().path("messageId").asText();
        String trace = trace(message);
        assertThat(status(message)).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("SELECT content FROM ai_chat_message WHERE message_no=?", String.class, message))
                .isEqualTo(ANSWER);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m "
                + "ON m.id=c.message_id WHERE m.message_no=?", Integer.class, message)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id=?", Integer.class, trace)).isEqualTo(1);
        var token = stream.events().stream().filter(event -> event.type().equals("token")).findFirst().orElseThrow();
        var replay = request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), token.id());
        assertThat(replay.statusCode()).isEqualTo(200);
        assertThat(events(replay.body())).isEqualTo(stream.events().subList(5, 7));
        var malformed = request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), "bad-id");
        assertThat(malformed.statusCode()).isEqualTo(400);
        assertThat(malformed.body()).contains("ERR-001").doesNotContain("synthetic-chat-key");
        redis.delete("smart-mall:rag:sse:v1:" + trace);
        var expired = request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), token.id());
        assertThat(expired.statusCode()).isEqualTo(409);
        assertThat(expired.body()).contains("ERR-006", "SSE replay window has expired")
                .doesNotContain("synthetic-chat-key");
        assertThat(request("GET", "/chat/stream/" + trace + "/replay", null, null, null).statusCode()).isEqualTo(401);
        assertThat(request("GET", "/chat/stream/" + trace + "/replay", null,
                "rag_guest_key=" + "B".repeat(43), null).statusCode()).isEqualTo(404);
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id "
                + "WHERE s.session_no=?", Integer.class, session.id())).isEqualTo(2);
        assertThat(request("DELETE", "/sessions/" + session.id(), null, session.cookie(), null).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), null).statusCode()).isEqualTo(404);
        awaitNoPermits();
    }

    @Test
    void browserPreflightAllowsLastEventIdOnlyFromConfiguredOrigin() throws Exception {
        var allowed = client.send(HttpRequest.newBuilder(uri("/chat/stream/01K80000000000000000000031/replay"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).header("Origin", ORIGIN)
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "last-event-id").build(), HttpResponse.BodyHandlers.ofString());
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Headers").orElse("").toLowerCase())
                .contains("last-event-id");
        var denied = client.send(HttpRequest.newBuilder(uri("/chat/stream/01K80000000000000000000031/replay"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).header("Origin", "https://untrusted.invalid")
                .header("Access-Control-Request-Method", "GET").build(), HttpResponse.BodyHandlers.ofString());
        assertThat(denied.statusCode()).isEqualTo(403);
    }

    @Test
    @Timeout(60)
    void measuresFirstContentTokenAndCompletionWithPersistedTimingFacts() throws Exception {
        MODE.set(Mode.DELAYED_SUCCESS);
        for (int i = 0; i < 5; i++) measureStreamTiming();
        List<TimingSample> samples = new ArrayList<>();
        for (int i = 0; i < 30; i++) samples.add(measureStreamTiming());
        awaitNoPermits();
        assertThat(PROVIDER_CALLS.get()).isEqualTo(35);
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("generatedAt", Instant.now().toString());
        report.put("scope", "Real loopback application SSE, MySQL, Redis and local synthetic provider HTTP. Retrieval is a verified synthetic fixture, not a real ES/embedding measurement.");
        report.put("limitations", "Warm-cache sequential local observation; provider delays 80ms before first content token and 80ms before DONE. Client receive gaps can coalesce due to buffering/scheduling; server timing verifies the injected delays. No real provider latency, cost, throughput or production SLA claim.");
        report.put("warmup", 5);
        report.put("measured", samples.size());
        report.put("errors", 0);
        report.put("samples", samples);
        report.put("clientFirstToken", quantiles(samples.stream().map(TimingSample::clientFirstTokenMs).toList()));
        report.put("clientDone", quantiles(samples.stream().map(TimingSample::clientDoneMs).toList()));
        report.put("clientEof", quantiles(samples.stream().map(TimingSample::clientEofMs).toList()));
        report.put("serverFirstToken", quantiles(samples.stream().map(value -> (double) value.serverFirstTokenMs()).toList()));
        report.put("serverGeneration", quantiles(samples.stream().map(value -> (double) value.serverGenerationMs()).toList()));
        Path output = Path.of(System.getProperty("smartmall.perf.rag-output", "target/performance/rag-sse-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
    }

    private TimingSample measureStreamTiming() throws Exception {
        Session session = session();
        long started = System.nanoTime();
        double firstToken = -1, done = -1;
        List<Event> received = new ArrayList<>();
        var response = openStream(session);
        assertThat(response.statusCode()).isEqualTo(200);
        try (var reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            Event event;
            while ((event = readEvent(reader)) != null) {
                received.add(event);
                double elapsed = (System.nanoTime() - started) / 1_000_000d;
                if (event.type().equals("token") && !event.data().path("text").asText().isEmpty() && firstToken < 0) firstToken = elapsed;
                if (event.type().equals("done")) done = elapsed;
            }
        }
        double eof = (System.nanoTime() - started) / 1_000_000d;
        assertThat(received).extracting(Event::type)
                .containsExactly("accepted", "status", "retrieval", "status", "token", "citation", "done");
        assertThat(firstToken).isGreaterThanOrEqualTo(60);
        // A client can read buffered TOKEN and DONE together; injected delay is asserted in server timing below.
        assertThat(done).isGreaterThanOrEqualTo(firstToken);
        assertThat(eof).isGreaterThanOrEqualTo(done);
        String message = received.getFirst().data().path("messageId").asText();
        assertThat(status(message)).isEqualTo("COMPLETED");
        String trace = trace(message);
        Map<String, Object> persisted = jdbc.queryForMap(
                "SELECT first_token_ms, generation_ms, total_ms FROM ai_trace WHERE trace_id=?", trace);
        int serverFirst = ((Number) persisted.get("first_token_ms")).intValue();
        int generation = ((Number) persisted.get("generation_ms")).intValue();
        int total = ((Number) persisted.get("total_ms")).intValue();
        int doneDuration = received.getLast().data().path("durationMs").asInt();
        assertThat(serverFirst).isGreaterThanOrEqualTo(60);
        assertThat(generation).isGreaterThanOrEqualTo(140);
        assertThat(total).isGreaterThanOrEqualTo(Math.max(serverFirst, generation));
        assertThat(doneDuration).isGreaterThanOrEqualTo(total);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m "
                + "ON m.id=c.message_id WHERE m.message_no=?", Integer.class, message)).isEqualTo(1);
        return new TimingSample(firstToken, done, eof, serverFirst, generation, total, doneDuration);
    }

    private Map<String, Double> quantiles(List<Double> values) {
        var sorted = values.stream().sorted().toList();
        return Map.of("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1),
                "p95Ms", sorted.get((int) Math.ceil(sorted.size() * .95) - 1));
    }

    @Test
    void providerEofAfterTokenProducesOneFailedTerminalAndReleasesPermit() throws Exception {
        MODE.set(Mode.PARTIAL_EOF);
        Stream stream = stream(session());
        assertThat(stream.events()).extracting(Event::type).contains("token").endsWith("error").doesNotContain("done");
        assertThat(stream.events().stream().filter(event -> event.type().equals("error"))).hasSize(1);
        assertThat(stream.events().getLast().data().path("code").asText()).isEqualTo("RAG_DEPENDENCY_UNAVAILABLE");
        assertThat(status(stream.events().getFirst().data().path("messageId").asText())).isEqualTo("FAILED");
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
        awaitNoPermits();
    }

    @Test
    void providerQuotaIsTypedAndDoesNotInviteAutomaticRetry() throws Exception {
        MODE.set(Mode.QUOTA);
        Stream stream = stream(session());
        assertThat(stream.events().getLast().type()).isEqualTo("error");
        assertThat(stream.events().getLast().data().path("code").asText()).isEqualTo("CHAT_PROVIDER_QUOTA_EXHAUSTED");
        assertThat(stream.events().getLast().data().path("retryable").asBoolean()).isFalse();
        assertThat(stream.body()).doesNotContain("private-provider-body", "synthetic-placeholder");
        assertThat(status(stream.events().getFirst().data().path("messageId").asText())).isEqualTo("FAILED");
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
        awaitNoPermits();
    }

    @Test
    void stalledBodyDeadlineCancelsMessageAndNextRequestCanUseSameOwnerAndWorker() throws Exception {
        Session session = session();
        MODE.set(Mode.STALL);
        Stream stalled = stream(session);
        String message = stalled.events().getFirst().data().path("messageId").asText();
        awaitStatus(message, "CANCELLED");
        awaitNoPermits();
        releaseProvider.countDown();
        MODE.set(Mode.SUCCESS);
        assertThat(stream(session).events().getLast().type()).isEqualTo("done");
        assertThat(PROVIDER_CALLS.get()).isEqualTo(2);
        awaitNoPermits();
    }

    @Test
    void redisReplayCorruptionFailsClosedWithoutCompletingAnswerOrLeakingPermit() throws Exception {
        Session session = session();
        MODE.set(Mode.STALL);
        var response = openStream(session);
        assertThat(response.statusCode()).isEqualTo(200);
        try (var input = response.body(); var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            Event accepted = readEvent(reader);
            assertThat(providerEntered.await(3, TimeUnit.SECONDS)).isTrue();
            String message = accepted.data().path("messageId").asText();
            String trace = trace(message);
            redis.opsForValue().set("smart-mall:rag:sse:v1:" + trace, "synthetic-wrong-type", Duration.ofMinutes(1));
            releaseProvider.countDown();
            String remaining = readRest(reader);
            assertThat(remaining).doesNotContain("event:done", "private-provider-body");
            awaitStatus(message, "FAILED");
            assertThat(request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), null).statusCode())
                    .isEqualTo(503);
        }
        awaitNoPermits();
    }

    @Test
    void retrievalDependencyFailureStopsBeforeProviderAndMarksFailed() throws Exception {
        when(retrieval.retrieve(any(), any())).thenThrow(new IllegalStateException("private-retrieval-body"));
        Stream stream = stream(session());
        assertThat(stream.events()).extracting(Event::type).containsExactly("accepted", "status", "error");
        assertThat(status(stream.events().getFirst().data().path("messageId").asText())).isEqualTo("FAILED");
        assertThat(stream.body()).doesNotContain("private-retrieval-body");
        assertThat(PROVIDER_CALLS.get()).isZero();
        awaitNoPermits();
    }

    @Test
    void closingRealHttpConnectionCancelsMessageAndReleasesPermit() throws Exception {
        Session session = session();
        MODE.set(Mode.STALL);
        String message;
        var response = openStream(session);
        try (var input = response.body(); var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            message = readEvent(reader).data().path("messageId").asText();
            assertThat(providerEntered.await(3, TimeUnit.SECONDS)).isTrue();
        }
        awaitStatus(message, "CANCELLED");
        awaitNoPermits();
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
    }

    @Test
    void citationForeignKeyFailureRollsBackCompletedMessageAndAllSuccessFacts() throws Exception {
        String hash = jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=97500005", String.class);
        when(retrieval.retrieve(any(), any())).thenReturn(new RetrievalResult(1, 2,
                new Decision(DecisionType.ALLOW, List.of(new Candidate("97500003", "97500004", "97509999",
                        1, 1, hash, CONTENT, 0.9, true, null, CONTENT, "Synthetic manual", 1)), "synthetic")));
        Stream stream = stream(session());
        String message = stream.events().getFirst().data().path("messageId").asText();
        assertThat(stream.events()).extracting(Event::type).contains("token").endsWith("error")
                .doesNotContain("citation", "done");
        assertThat(status(message)).isEqualTo("FAILED");
        assertNoSuccessFacts(message);
        awaitNoPermits();
    }

    @Test
    void deletingSessionDuringGenerationPreventsLateAnswerAndSuccessFacts() throws Exception {
        Session session = session();
        MODE.set(Mode.STALL);
        var response = openStream(session);
        try (var input = response.body(); var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String message = readEvent(reader).data().path("messageId").asText();
            assertThat(providerEntered.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(request("DELETE", "/sessions/" + session.id(), null, session.cookie(), null).statusCode()).isEqualTo(200);
            releaseProvider.countDown();
            assertThat(readRest(reader)).doesNotContain("event:citation", "event:done");
            awaitStatus(message, "CANCELLED");
            assertNoSuccessFacts(message);
        }
        awaitNoPermits();
    }

    @Test
    void cancellationAfterTraceWritesRollsBackEntireSqlCompletion() throws Exception {
        Session session = session();
        byte[] guestHash = java.security.MessageDigest.getInstance("SHA-256")
                .digest(session.cookie().substring("rag_guest_key=".length()).getBytes(StandardCharsets.US_ASCII));
        var owner = new ConversationOwner(null, guestHash);
        String traceId = ids.next();
        var assistant = conversations.appendPendingAssistant(session.id(), owner, traceId);
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.PENDING,
                ChatMessageStatus.STREAMING, "", 0, null);
        String hash = jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=97500005", String.class);
        var trace = new TraceSnapshot(traceId, "Synthetic completion", assistant.sessionId(), null, null, assistant.id(),
                "KNOWLEDGE", "COMPLETED", null, null, promptVersions.activeShoppingRag().id(), "synthetic",
                1, 1, 0, 1, 0, 0, 1, 2, 0, 0, null, null, null);
        var candidate = new RagRetrievalCandidate(new RetrievalHitSnapshot("RRF", 1, 97500005L, 97500003L,
                97500004L, null, 0.9, true, 1, hash, "{}"), CONTENT, "Synthetic manual", 1);
        var citation = new CitationSnapshot(97500003L, 97500004L, 97500005L, null, 1, 1, "Synthetic manual", 1, CONTENT);
        var checks = new AtomicInteger();
        assertThatThrownBy(() -> completion.complete(assistant, owner, ANSWER, trace, List.of(candidate),
                List.of(citation), () -> {
                    if (checks.incrementAndGet() == 3) throw new CancellationException("Synthetic deadline after writes");
                })).isInstanceOf(CancellationException.class);
        assertThat(checks.get()).isEqualTo(3);
        assertThat(status(assistant.messageNo())).isEqualTo("STREAMING");
        assertNoSuccessFacts(assistant.messageNo());
        assertThat(PROVIDER_CALLS.get()).isZero();
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                ChatMessageStatus.CANCELLED, "", 0, null);
    }

    private void assertNoSuccessFacts(String message) {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id=?", Integer.class, trace(message))).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m "
                + "ON m.id=c.message_id WHERE m.message_no=?", Integer.class, message)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit h JOIN ai_trace t "
                + "ON t.id=h.trace_pk WHERE t.trace_id=?", Integer.class, trace(message))).isZero();
    }

    private Session session() throws Exception {
        var response = request("POST", "/sessions", "{}", null, null);
        assertThat(response.statusCode()).isEqualTo(201);
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
        return new Session(JSON.readTree(response.body()).path("data").path("sessionId").asText(), cookie);
    }

    private Stream stream(Session session) throws Exception {
        var response = openStream(session);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("text/event-stream");
        String body;
        try (var input = response.body()) {
            body = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        return new Stream(body, events(body));
    }

    private HttpResponse<InputStream> openStream(Session session) throws Exception {
        String body = JSON.writeValueAsString(Map.of("sessionId", session.id(), "message", "保修是什么"));
        return client.send(HttpRequest.newBuilder(uri("/chat/stream")).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").header("Cookie", session.cookie())
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    private HttpResponse<String> request(String method, String path, String body, String cookie, String lastId) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10));
        if (body != null) builder.header("Content-Type", "application/json");
        if (cookie != null) builder.header("Cookie", cookie);
        if (lastId != null) builder.header("Last-Event-ID", lastId);
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1/assistant" + path); }
    private String status(String message) {
        return jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?", String.class, message);
    }
    private String trace(String message) {
        return jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?", String.class, message);
    }
    private void awaitStatus(String message, String expected) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!expected.equals(status(message)) && System.nanoTime() < end) Thread.sleep(20);
        assertThat(status(message)).isEqualTo(expected);
    }
    private void awaitNoPermits() throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (redis.opsForZSet().zCard(MODEL_PERMITS) != 0 && System.nanoTime() < end) Thread.sleep(20);
        assertThat(redis.opsForZSet().zCard(MODEL_PERMITS)).isZero();
    }
    private List<Event> events(String body) throws Exception {
        List<Event> events = new ArrayList<>();
        try (var reader = new BufferedReader(new StringReader(body))) {
            Event event;
            while ((event = readEvent(reader)) != null) events.add(event);
        }
        return List.copyOf(events);
    }
    private Event readEvent(BufferedReader reader) throws Exception {
        String id = null, type = null, data = null, line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty() && type != null) return new Event(id, type, JSON.readTree(data));
            if (line.startsWith("id:")) id = line.substring(3).strip();
            if (line.startsWith("event:")) type = line.substring(6).strip();
            if (line.startsWith("data:")) data = line.substring(5).strip();
        }
        return null;
    }
    private String readRest(BufferedReader reader) throws IOException {
        StringBuilder result = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) result.append(line).append('\n');
        return result.toString();
    }

    private static HttpServer provider() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(PROVIDER_THREADS);
            server.createContext("/v1/chat/completions", RagHttpStreamIT::respond);
            server.start();
            return server;
        } catch (IOException exception) { throw new ExceptionInInitializerError(exception); }
    }
    private static void respond(HttpExchange exchange) throws IOException {
        PROVIDER_CALLS.incrementAndGet();
        exchange.getRequestBody().readAllBytes();
        Mode mode = MODE.get();
        try (exchange) {
            if (mode == Mode.QUOTA) {
                byte[] body = "{\"error\":{\"code\":\"insufficient_quota\",\"message\":\"private-provider-body\"}}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(429, body.length);
                exchange.getResponseBody().write(body);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            if (mode == Mode.STALL) {
                exchange.getResponseBody().write(": waiting\n\n".getBytes(StandardCharsets.UTF_8));
                exchange.getResponseBody().flush();
                providerEntered.countDown();
                try { releaseProvider.await(8, TimeUnit.SECONDS); }
                catch (InterruptedException exception) { Thread.currentThread().interrupt(); return; }
            }
            if (mode == Mode.DELAYED_SUCCESS) {
                exchange.getResponseBody().write("data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}\n\n".getBytes(StandardCharsets.UTF_8));
                exchange.getResponseBody().flush();
                try { Thread.sleep(80); }
                catch (InterruptedException exception) { Thread.currentThread().interrupt(); return; }
            }
            exchange.getResponseBody().write(DELTA.getBytes(StandardCharsets.UTF_8));
            exchange.getResponseBody().flush();
            if (mode == Mode.DELAYED_SUCCESS) {
                try { Thread.sleep(80); }
                catch (InterruptedException exception) { Thread.currentThread().interrupt(); return; }
            }
            if (mode != Mode.PARTIAL_EOF) exchange.getResponseBody().write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
        }
    }
    enum Mode { SUCCESS, PARTIAL_EOF, QUOTA, STALL, DELAYED_SUCCESS }
    record TimingSample(double clientFirstTokenMs, double clientDoneMs, double clientEofMs,
                        int serverFirstTokenMs, int serverGenerationMs, int serverTotalMs, int doneDurationMs) { }
    record Session(String id, String cookie) { }
    record Stream(String body, List<Event> events) { }
    record Event(String id, String type, JsonNode data) { }
}
