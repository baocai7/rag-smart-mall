package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import org.testcontainers.DockerClientFactory;

/** Real SSE-created citation snapshots, compared over HTTP before/after publication lifecycle changes. */
final class KnowledgeHistoricalCitationHttpScenario {
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());
    private final KnowledgePublicationJourneyHttpIT p;
    private final Map<String, Access> sessions = new LinkedHashMap<>();
    private final Map<String, JsonNode> baselines = new LinkedHashMap<>();
    private final Map<String, List<JsonNode>> wireCitations = new LinkedHashMap<>();
    private final List<Map<String, Object>> requests = new ArrayList<>();
    private final Map<String, Object> facts = new LinkedHashMap<>();
    private boolean completed;

    KnowledgeHistoricalCitationHttpScenario(KnowledgePublicationJourneyHttpIT parent) { p = parent; }

    void remember(String name, String session, String cookie, String body) throws Exception {
        String event = body.lines().filter(l -> l.startsWith("id:")).map(l -> l.substring(3).strip()).findFirst().orElseThrow();
        String data = body.lines().filter(l -> l.startsWith("data:")).map(l -> l.substring(5).strip()).findFirst().orElseThrow();
        var accepted = JSON.readTree(data);
        assertThat(accepted.path("sessionId").asText()).isEqualTo(session);
        String trace = p.jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?", String.class, accepted.path("messageId").asText());
        assertThat(trace).matches("[0-9A-HJKMNP-TV-Z]{26}");
        sessions.put(name, new Access(session, cookie, trace, event));
        var citations = new ArrayList<JsonNode>();
        for (String block : body.split("\\r?\\n\\r?\\n")) {
            if (block.lines().anyMatch(line -> line.strip().equals("event:citation") || line.strip().equals("event: citation"))) {
                String json = block.lines().filter(line -> line.startsWith("data:")).map(line -> line.substring(5).strip()).findFirst().orElseThrow();
                citations.add(JSON.readTree(json));
            }
        }
        wireCitations.put(name, citations);
    }

    void capture(String name, long version) throws Exception {
        var access = sessions.get(name);
        var data = read("baseline-" + name, path(access), null, access.cookie(), 200);
        var items = data.path("items"); assertThat(items.size()).isEqualTo(2); assertThat(data.path("hasMore").asBoolean()).isFalse();
        assertThat(items.get(0).path("senderType").asText()).isEqualTo("USER");
        var assistant = items.get(1);
        assertThat(assistant.path("senderType").asText()).isEqualTo("ASSISTANT");
        assertThat(assistant.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(assistant.path("content").asText()).isEqualTo(KnowledgePublicationJourneyHttpIT.ANSWER);
        assertThat(assistant.path("citations").size()).isEqualTo(1);
        String message = assistant.path("messageId").asText();
        var stored = p.jdbc.queryForMap("""
                SELECT c.knowledge_version_id,c.ordinal,c.source_title_snapshot,c.source_version_snapshot,c.page_no,c.quote_snapshot,c.product_id
                  FROM ai_message_citation c JOIN ai_chat_message m ON m.id=c.message_id WHERE m.message_no=?
                """, message);
        assertThat(stored.get("knowledge_version_id").toString()).isEqualTo(Long.toString(version));
        var citation = assistant.path("citations").get(0);
        assertThat(citation.path("ordinal").asInt()).isEqualTo(((Number)stored.get("ordinal")).intValue());
        assertThat(citation.path("sourceTitle").asText()).isEqualTo(stored.get("source_title_snapshot"));
        assertThat(citation.path("sourceVersion").asInt()).isEqualTo(((Number)stored.get("source_version_snapshot")).intValue());
        assertThat(citation.path("quote").asText()).isEqualTo(stored.get("quote_snapshot"));
        assertThat(citation.path("quote").asText()).isNotBlank();
        assertThat(citation.path("pageNo").asText(null)).isEqualTo(stored.get("page_no") == null ? null : stored.get("page_no").toString());
        assertThat(citation.path("productId").asText(null)).isEqualTo(stored.get("product_id") == null ? null : stored.get("product_id").toString());
        assertThat(wireCitations.get(name)).hasSize(1);
        var wire = wireCitations.get(name).getFirst();
        assertThat(wire.path("sourceTitle")).isEqualTo(citation.path("sourceTitle"));
        assertThat(wire.path("sourceVersion")).isEqualTo(citation.path("sourceVersion"));
        assertThat(wire.path("quote")).isEqualTo(citation.path("quote"));
        assertThat(wire.path("versionId").asText()).isEqualTo(Long.toString(version));
        assertThat(wire.path("pageNo").asText(null)).isEqualTo(citation.path("pageNo").asText(null));
        assertThat(wire.path("productId").asText(null)).isEqualTo(citation.path("productId").asText(null));
        assertThat(wire.has("sourceFile")).isFalse(); assertThat(wire.has("page")).isFalse(); assertThat(wire.has("version")).isFalse();
        baselines.put(name, data.deepCopy());
    }

    void verify(String name, String stage) throws Exception {
        var access = sessions.get(name);
        assertThat(read(stage + "-" + name, path(access), null, access.cookie(), 200)).isEqualTo(baselines.get(name));
    }
    void verifyBoth(String stage) throws Exception {
        assertThat(baselines).hasSize(2);
        for (String name : baselines.keySet()) verify(name, stage);
    }

    void finish(long version, long source, String customer) throws Exception {
        int embeddings = KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(), chats = KnowledgePublicationJourneyHttpIT.CHATS.get();
        var before = snapshot();
        Access first = sessions.get("published-answer"), other = sessions.get("rollback-answer");
        try {
            assertThat(p.state(version)).isEqualTo("DISABLED");
            assertThat(p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?", Integer.class, source)).isEqualTo(13);
            verifyBoth("after-result-verification-phase");
            read("missing-owner-does-not-mint-cookie", path(first), null, null, 401);
            read("malformed-guest-proof-denied", path(first), null, "rag_guest_key=invalid", 401);
            empty(read("other-guest-cannot-read-old-citation", path(first), null, other.cookie(), 200));
            empty(read("operator-role-cannot-read-guest-citation", path(first), p.operator, null, 200));
            var login = send("admin-login", "POST", "/auth/login", null, null,
                    Map.of("account", "knowledge_authority_admin", "password", KnowledgePublicationJourneyHttpIT.PASSWORD), 200);
            String admin = data(login).path("accessToken").asText();
            empty(read("admin-role-cannot-read-guest-citation", path(first), admin, null, 200));
            var bounded = read("bounded-history-does-not-split-citations", path(first) + "?limit=1", null, first.cookie(), 200);
            assertThat(bounded.path("items").size()).isEqualTo(1); assertThat(bounded.path("hasMore").asBoolean()).isTrue();
            assertThat(bounded.path("items").get(0)).isEqualTo(baselines.get("published-answer").path("items").get(0));
            read("history-limit-above-contract-denied", path(first) + "?limit=101", null, first.cookie(), 400);

            String key = "smart-mall:rag:sse:v1:" + first.trace();
            assertThat(p.redis.hasKey(key)).isTrue(); assertThat(p.redis.expire(key, Duration.ofMillis(1))).isTrue();
            long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
            while (Boolean.TRUE.equals(p.redis.hasKey(key)) && System.nanoTime() < deadline) Thread.sleep(10);
            assertThat(p.redis.hasKey(key)).isFalse();
            var replay = HttpRequest.newBuilder(uri("/assistant/chat/stream/" + first.trace() + "/replay"))
                    .timeout(Duration.ofSeconds(10)).header("Cookie", first.cookie()).header("Last-Event-ID", first.event()).GET().build();
            var expired = p.http.send(replay, HttpResponse.BodyHandlers.ofString());
            requests.add(Map.of("case", "actual-stream-cache-expired", "status", expired.statusCode())); assertThat(expired.statusCode()).isEqualTo(409);
            verify("published-answer", "history-survives-actual-stream-cache-expiry");
            var docker = DockerClientFactory.instance().client(); docker.pauseContainerCmd(KnowledgePublicationJourneyHttpIT.REDIS.getContainerId()).exec();
            try { verify("published-answer", "guest-history-with-redis-paused"); }
            finally { docker.unpauseContainerCmd(KnowledgePublicationJourneyHttpIT.REDIS.getContainerId()).exec(); }
            try (var heldA = p.jdbc.getDataSource().getConnection(); var heldB = p.jdbc.getDataSource().getConnection(); var heldC = p.jdbc.getDataSource().getConnection(); var heldD = p.jdbc.getDataSource().getConnection()) {
                var unavailable = send("history-db-outage-never-empty-success", "GET", path(first), null, first.cookie(), null, 503);
                assertThat(unavailable.body()).doesNotContain("\"items\"", "HikariPool", "SQLTransientConnectionException");
            }
            verify("published-answer", "history-after-database-restored");
            assertThat(snapshot()).isEqualTo(before);
            assertThat(before.path("messages").size()).isEqualTo(4);
            assertThat(before.path("citations").size()).isEqualTo(2);

            send("claim-without-authentication-denied", "POST", claim(first), null, first.cookie(), Map.of(), 401);
            send("claim-without-guest-proof-denied", "POST", claim(first), customer, null, Map.of(), 401);
            send("claim-real-historical-session", "POST", claim(first), customer, first.cookie(), Map.of(), 200);
            assertThat(read("new-user-owner-retains-old-citation", path(first), customer, null, 200)).isEqualTo(baselines.get("published-answer"));
            empty(read("old-guest-proof-revoked-after-claim", path(first), null, first.cookie(), 200));
            empty(read("authenticated-other-actor-overrides-guest-cookie", path(first), p.operator, first.cookie(), 200));
            empty(read("admin-role-cannot-read-claimed-citation", path(first), admin, null, 200));
            send("duplicate-claim-is-not-another-transfer", "POST", claim(first), customer, first.cookie(), Map.of(), 404);
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='RAG_SESSION_CLAIMED' AND target_id=?", Integer.class, first.session())).isEqualTo(1);
            assertThat(snapshot()).isEqualTo(before);
            send("owner-soft-deletes-historical-session", "DELETE", "/assistant/sessions/" + first.session(), customer, null, null, 200);
            empty(read("deleted-owner-history-hidden", path(first), customer, null, 200));
            verify("rollback-answer", "other-session-history-remains-readable");
            assertThat(snapshot()).isEqualTo(before);
            assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings);
            assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?", Integer.class, version)).isEqualTo(2);
            facts.put("actualAnswerHistories", 2); facts.put("actualPersistedCitationRows", 2); facts.put("originalVersionFinalStatus", "DISABLED"); facts.put("currentSourceVersion", 13);
            facts.put("historyMessages", 4); facts.put("historyCitationSnapshotRowsUnchanged", true); facts.put("claimAuditRows", 1); facts.put("claimedSessionSoftDeleted", true);
            facts.put("actualSseCitationsMatchedHistoryHttp", wireCitations.get("published-answer").size() + wireCitations.get("rollback-answer").size());
            facts.put("streamCacheExpiredBeforeSqlHistoryRead", true); facts.put("guestHistoryIndependentOfRedisAvailability", true); facts.put("databaseOutageNeverEmptySuccess", true); facts.put("newModelHttpCalls", 0);
            facts.put("publishedAnswerSnapshotSha256", hash(JSON.writeValueAsBytes(baselines.get("published-answer"))));
            facts.put("rollbackAnswerSnapshotSha256", hash(JSON.writeValueAsBytes(baselines.get("rollback-answer"))));
            facts.put("storedMessagesAndCitationsSha256", hash(JSON.writeValueAsBytes(before)));
            completed = true;
        } finally {
            var output = Path.of("target/gates/knowledge-historical-citation-http.json"); Files.createDirectories(output.toAbsolutePath().getParent());
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("completed", completed, "requests", requests, "facts", facts,
                    "scope", "Actual SSE-created FAQ citation snapshots, owner HTTP reads across disable/reactivation/replacement, cache expiry/Redis pause, SQL outage, guest claim and owner soft deletion",
                    "limitations", "Two real synthetic answers from one FAQ version/two indexed versions. No raw cookies, JWT, message IDs, content or quotes retained in this gate. Existing message endpoint and claim behavior only; no new P1 history UI or deployed-browser acceptance, formal provider/quality/capacity or multi-instance proof."));
        }
    }

    private JsonNode snapshot() {
        var owned = java.util.stream.Stream.of("published-answer", "rollback-answer").map(sessions::get).filter(Objects::nonNull).map(Access::session).toList();
        if (owned.isEmpty()) return JSON.createObjectNode();
        String placeholders = String.join(",", Collections.nCopies(owned.size(), "?"));
        return JSON.valueToTree(Map.of("messages", p.jdbc.queryForList("SELECT m.* FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no IN (" + placeholders + ") ORDER BY m.id", owned.toArray()),
                "citations", p.jdbc.queryForList("SELECT c.* FROM ai_message_citation c JOIN ai_chat_message m ON m.id=c.message_id JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no IN (" + placeholders + ") ORDER BY c.id", owned.toArray())));
    }
    private JsonNode read(String name, String path, String token, String cookie, int status) throws Exception {
        var before = snapshot(); int embeddings = KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(), chats = KnowledgePublicationJourneyHttpIT.CHATS.get();
        var response = send(name, "GET", path, token, cookie, null, status);
        assertThat(snapshot()).isEqualTo(before); assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings); assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
        if (status == 200) assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        return data(response);
    }
    private void empty(JsonNode value) { assertThat(value.path("items").size()).isZero(); assertThat(value.path("hasMore").asBoolean()).isFalse(); }
    private HttpResponse<String> send(String name, String method, String path, String token, String cookie, Object body, int status) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (cookie != null) request.header("Cookie", cookie);
        if (!method.equals("GET")) request.header("Origin", "http://localhost:5173");
        if (body != null) request.header("Content-Type", "application/json");
        var response = p.http.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case", name, "status", response.statusCode())); assertThat(response.statusCode()).as(name).isEqualTo(status);
        if (!path.equals("/auth/login")) assertThat(response.body()).doesNotContain("rag_guest_key", "accessToken", "refreshToken", KnowledgePublicationJourneyHttpIT.PASSWORD, "jdbc:");
        return response;
    }
    private JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    private String path(Access access) { return "/assistant/sessions/" + access.session() + "/messages"; }
    private String claim(Access access) { return "/assistant/sessions/" + access.session() + "/claim"; }
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + p.port + "/api/v1" + path); }
    private String hash(byte[] data) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
    private record Access(String session, String cookie, String trace, String event) { }
}
