package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;

// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 引入 JavaTimeModule，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 引入 MessageDigest，为本场景提供所需的运行或测试能力。
import java.security.MessageDigest;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;

/** Real SSE-created citation snapshots, compared over HTTP before/after publication lifecycle changes. */
// 保存原始回答引用快照，验证知识停用、回滚或替换后历史证据保持不变，读取仍受当前会话所有权约束。
final class KnowledgeHistoricalCitationHttpScenario {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());
    // 保存共享宿主场景，供后续步骤读取、传递或核对本次业务结果。
    private final KnowledgePublicationJourneyHttpIT p;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final Map<String, Access> sessions = new LinkedHashMap<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final Map<String, JsonNode> baselines = new LinkedHashMap<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final Map<String, List<JsonNode>> wireCitations = new LinkedHashMap<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    private final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    private boolean completed;

    // 保存宿主场景引用，复用已启动的容器、HTTP 客户端与数据库访问。
    KnowledgeHistoricalCitationHttpScenario(KnowledgePublicationJourneyHttpIT parent) { p = parent; }

    // 保存会话身份和原始事件流，供后续历史引用读取及归属校验复用。
    void remember(String name, String session, String cookie, String body) throws Exception {
        // 保存事件，供后续步骤读取、传递或核对本次业务结果。
        String event = body.lines().filter(l -> l.startsWith("id:")).map(l -> l.substring(3).strip()).findFirst().orElseThrow();
        // 保存业务数据节点，供后续步骤读取、传递或核对本次业务结果。
        String data = body.lines().filter(l -> l.startsWith("data:")).map(l -> l.substring(5).strip()).findFirst().orElseThrow();
        // 解析 JSON 并保存accepted，供后续读取业务字段或构造断言。
        var accepted = JSON.readTree(data);
        // 核对 JSON 中的会话标识，确认实际业务数据符合本场景的期望值。
        assertThat(accepted.path("sessionId").asText()).isEqualTo(session);
        // 查询聊天消息的实际数据，供接口结果或业务状态断言使用。
        String trace = p.jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?", String.class, accepted.path("messageId").asText());
        // 核对链路的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(trace).matches("[0-9A-HJKMNP-TV-Z]{26}");
        // 调用场景业务接口并保存结果供后续验证。
        sessions.put(name, new Access(session, cookie, trace, event));
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        var citations = new ArrayList<JsonNode>();
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (String block : body.split("\\r?\\n\\r?\\n")) {
            // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
            if (block.lines().anyMatch(line -> line.strip().equals("event:citation") || line.strip().equals("event: citation"))) {
                // 保存json，供后续步骤读取、传递或核对本次业务结果。
                String json = block.lines().filter(line -> line.startsWith("data:")).map(line -> line.substring(5).strip()).findFirst().orElseThrow();
                // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
                citations.add(JSON.readTree(json));
            }
        }
        // 调用场景业务接口并保存结果供后续验证。
        wireCitations.put(name, citations);
    }

    // 捕获当前回答的引用快照，供知识版本变化后的历史一致性验证。
    void capture(String name, long version) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        var access = sessions.get(name);
        // 保存业务数据节点，供后续步骤读取、传递或核对本次业务结果。
        var data = read("baseline-" + name, path(access), null, access.cookie(), 200);
        // 核对 JSON 中的业务明细 / hasMore，确认实际业务数据符合本场景的期望值。
        var items = data.path("items"); assertThat(items.size()).isEqualTo(2); assertThat(data.path("hasMore").asBoolean()).isFalse();
        // 核对 JSON 中的senderType，确认实际业务数据符合本场景的期望值。
        assertThat(items.get(0).path("senderType").asText()).isEqualTo("USER");
        // 调用场景业务接口并保存结果供后续验证。
        var assistant = items.get(1);
        // 核对 JSON 中的senderType，确认实际业务数据符合本场景的期望值。
        assertThat(assistant.path("senderType").asText()).isEqualTo("ASSISTANT");
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(assistant.path("status").asText()).isEqualTo("COMPLETED");
        // 核对 JSON 中的合成内容，确认实际业务数据符合本场景的期望值。
        assertThat(assistant.path("content").asText()).isEqualTo(KnowledgePublicationJourneyHttpIT.ANSWER);
        // 核对 JSON 中的citations，确认实际业务数据符合本场景的期望值。
        assertThat(assistant.path("citations").size()).isEqualTo(1);
        // 保存消息，供后续步骤读取、传递或核对本次业务结果。
        String message = assistant.path("messageId").asText();
        // 查询消息引用快照、聊天消息的实际数据，供接口结果或业务状态断言使用。
        var stored = p.jdbc.queryForMap("""
                SELECT c.knowledge_version_id,c.ordinal,c.source_title_snapshot,c.source_version_snapshot,c.page_no,c.quote_snapshot,c.product_id
                  FROM ai_message_citation c JOIN ai_chat_message m ON m.id=c.message_id WHERE m.message_no=?
                """, message);
        // 核对stored与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(stored.get("knowledge_version_id").toString()).isEqualTo(Long.toString(version));
        // 调用场景业务接口并保存结果供后续验证。
        var citation = assistant.path("citations").get(0);
        // 核对 JSON 中的ordinal，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("ordinal").asInt()).isEqualTo(((Number)stored.get("ordinal")).intValue());
        // 核对 JSON 中的知识源标识Title，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("sourceTitle").asText()).isEqualTo(stored.get("source_title_snapshot"));
        // 核对 JSON 中的知识源标识版本，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("sourceVersion").asInt()).isEqualTo(((Number)stored.get("source_version_snapshot")).intValue());
        // 核对 JSON 中的quote，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("quote").asText()).isEqualTo(stored.get("quote_snapshot"));
        // 核对 JSON 中的quote，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("quote").asText()).isNotBlank();
        // 核对 JSON 中的分页结果编号，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("pageNo").asText(null)).isEqualTo(stored.get("page_no") == null ? null : stored.get("page_no").toString());
        // 核对 JSON 中的商品标识，确认实际业务数据符合本场景的期望值。
        assertThat(citation.path("productId").asText(null)).isEqualTo(stored.get("product_id") == null ? null : stored.get("product_id").toString());
        // 核对wireCitations的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(wireCitations.get(name)).hasSize(1);
        // 调用场景业务接口并保存结果供后续验证。
        var wire = wireCitations.get(name).getFirst();
        // 核对 JSON 中的知识源标识Title / 知识源标识Title，确认实际业务数据符合本场景的期望值。
        assertThat(wire.path("sourceTitle")).isEqualTo(citation.path("sourceTitle"));
        // 核对 JSON 中的知识源标识版本 / 知识源标识版本，确认实际业务数据符合本场景的期望值。
        assertThat(wire.path("sourceVersion")).isEqualTo(citation.path("sourceVersion"));
        // 核对 JSON 中的quote / quote，确认实际业务数据符合本场景的期望值。
        assertThat(wire.path("quote")).isEqualTo(citation.path("quote"));
        // 核对 JSON 中的知识版本标识，确认实际业务数据符合本场景的期望值。
        assertThat(wire.path("versionId").asText()).isEqualTo(Long.toString(version));
        // 核对 JSON 中的分页结果编号 / 分页结果编号，确认实际业务数据符合本场景的期望值。
        assertThat(wire.path("pageNo").asText(null)).isEqualTo(citation.path("pageNo").asText(null));
        // 核对 JSON 中的商品标识 / 商品标识，确认实际业务数据符合本场景的期望值。
        assertThat(wire.path("productId").asText(null)).isEqualTo(citation.path("productId").asText(null));
        // 核对wire的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(wire.has("sourceFile")).isFalse(); assertThat(wire.has("page")).isFalse(); assertThat(wire.has("version")).isFalse();
        // 调用场景业务接口并保存结果供后续验证。
        baselines.put(name, data.deepCopy());
    }

    // 验证，覆盖当前业务条件及拒绝路径的断言。
    void verify(String name, String stage) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        var access = sessions.get(name);
        // 核对读取与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(read(stage + "-" + name, path(access), null, access.cookie(), 200)).isEqualTo(baselines.get(name));
    }
    // 验证Both，覆盖当前业务条件及拒绝路径的断言。
    void verifyBoth(String stage) throws Exception {
        // 核对baselines的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(baselines).hasSize(2);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (String name : baselines.keySet()) verify(name, stage);
    }

    // 完成辅助场景最后的状态核对并归档观测，保留验收证据。
    void finish(long version, long source, String customer) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        int embeddings = KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(), chats = KnowledgePublicationJourneyHttpIT.CHATS.get();
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        var before = snapshot();
        // 调用场景业务接口并保存结果供后续验证。
        Access first = sessions.get("published-answer"), other = sessions.get("rollback-answer");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 核对共享宿主场景与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(p.state(version)).isEqualTo("DISABLED");
            // 断言数据库事实：读取知识源的乐观锁版本，确认成功时递增、拒绝时保持原值。
            assertThat(p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?", Integer.class, source)).isEqualTo(13);
            // 核对Both的实际结果，确认本步骤遵守权限、状态和数据范围约束。
            verifyBoth("after-result-verification-phase");
            // 读取历史引用并检查当前会话身份和 Cookie，验证所有权与输入边界。
            read("missing-owner-does-not-mint-cookie", path(first), null, null, 401);
            // 读取历史引用并检查当前会话身份和 Cookie，验证所有权与输入边界。
            read("malformed-guest-proof-denied", path(first), null, "rag_guest_key=invalid", 401);
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("other-guest-cannot-read-old-citation", path(first), null, other.cookie(), 200));
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("operator-role-cannot-read-guest-citation", path(first), p.operator, null, 200));
            // 调用/auth/login 接口并保存结果供后续验证。
            var login = send("admin-login", "POST", "/auth/login", null, null,
                    Map.of("account", "knowledge_authority_admin", "password", KnowledgePublicationJourneyHttpIT.PASSWORD), 200);
            // 保存管理员令牌，供后续步骤读取、传递或核对本次业务结果。
            String admin = data(login).path("accessToken").asText();
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("admin-role-cannot-read-guest-citation", path(first), admin, null, 200));
            // 保存bounded，供后续步骤读取、传递或核对本次业务结果。
            var bounded = read("bounded-history-does-not-split-citations", path(first) + "?limit=1", null, first.cookie(), 200);
            // 核对 JSON 中的业务明细 / hasMore，确认实际业务数据符合本场景的期望值。
            assertThat(bounded.path("items").size()).isEqualTo(1); assertThat(bounded.path("hasMore").asBoolean()).isTrue();
            // 核对 JSON 中的业务明细 / 业务明细，确认实际业务数据符合本场景的期望值。
            assertThat(bounded.path("items").get(0)).isEqualTo(baselines.get("published-answer").path("items").get(0));
            // 读取历史引用并检查当前会话身份和 Cookie，验证所有权与输入边界。
            read("history-limit-above-contract-denied", path(first) + "?limit=101", null, first.cookie(), 400);

            // 保存幂等或缓存键，供后续步骤读取、传递或核对本次业务结果。
            String key = "smart-mall:rag:sse:v1:" + first.trace();
            // 核对 Redis 键是否存在，检查拒绝操作是否留下不应产生的缓存或计数。
            assertThat(p.redis.hasKey(key)).isTrue(); assertThat(p.redis.expire(key, Duration.ofMillis(1))).isTrue();
            // 保存轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
            long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
            // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
            while (Boolean.TRUE.equals(p.redis.hasKey(key)) && System.nanoTime() < deadline) Thread.sleep(10);
            // 核对 Redis 键是否存在，检查拒绝操作是否留下不应产生的缓存或计数。
            assertThat(p.redis.hasKey(key)).isFalse();
            // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
            var replay = HttpRequest.newBuilder(uri("/assistant/chat/stream/" + first.trace() + "/replay"))
                    .timeout(Duration.ofSeconds(10)).header("Cookie", first.cookie()).header("Last-Event-ID", first.event()).GET().build();
            // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
            var expired = p.http.send(replay, HttpResponse.BodyHandlers.ofString());
            // 断言 HTTP 409，确认状态或版本冲突。
            requests.add(Map.of("case", "actual-stream-cache-expired", "status", expired.statusCode())); assertThat(expired.statusCode()).isEqualTo(409);
            // 核对的实际结果，确认本步骤遵守权限、状态和数据范围约束。
            verify("published-answer", "history-survives-actual-stream-cache-expiry");
            // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
            var docker = DockerClientFactory.instance().client(); docker.pauseContainerCmd(KnowledgePublicationJourneyHttpIT.REDIS.getContainerId()).exec();
            // 核对的实际结果，确认本步骤遵守权限、状态和数据范围约束。
            try { verify("published-answer", "guest-history-with-redis-paused"); }
            // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
            finally { docker.unpauseContainerCmd(KnowledgePublicationJourneyHttpIT.REDIS.getContainerId()).exec(); }
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try (var heldA = p.jdbc.getDataSource().getConnection(); var heldB = p.jdbc.getDataSource().getConnection(); var heldC = p.jdbc.getDataSource().getConnection(); var heldD = p.jdbc.getDataSource().getConnection()) {
                // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
                var unavailable = send("history-db-outage-never-empty-success", "GET", path(first), null, first.cookie(), null, 503);
                // 核对不可用的数量、字段或状态约束，验证当前场景的业务结果。
                assertThat(unavailable.body()).doesNotContain("\"items\"", "HikariPool", "SQLTransientConnectionException");
            }
            // 核对的实际结果，确认本步骤遵守权限、状态和数据范围约束。
            verify("published-answer", "history-after-database-restored");
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(snapshot()).isEqualTo(before);
            // 核对 JSON 中的消息历史，确认实际业务数据符合本场景的期望值。
            assertThat(before.path("messages").size()).isEqualTo(4);
            // 核对 JSON 中的citations，确认实际业务数据符合本场景的期望值。
            assertThat(before.path("citations").size()).isEqualTo(2);

            // 调用应被拒绝的业务路径，检查权限或状态约束，预期 401（未认证）。
            send("claim-without-authentication-denied", "POST", claim(first), null, first.cookie(), Map.of(), 401);
            // 调用应被拒绝的业务路径，检查权限或状态约束，预期 401（未认证）。
            send("claim-without-guest-proof-denied", "POST", claim(first), customer, null, Map.of(), 401);
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            send("claim-real-historical-session", "POST", claim(first), customer, first.cookie(), Map.of(), 200);
            // 核对读取与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(read("new-user-owner-retains-old-citation", path(first), customer, null, 200)).isEqualTo(baselines.get("published-answer"));
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("old-guest-proof-revoked-after-claim", path(first), null, first.cookie(), 200));
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("authenticated-other-actor-overrides-guest-cookie", path(first), p.operator, first.cookie(), 200));
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("admin-role-cannot-read-claimed-citation", path(first), admin, null, 200));
            // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
            send("duplicate-claim-is-not-another-transfer", "POST", claim(first), customer, first.cookie(), Map.of(), 404);
            // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='RAG_SESSION_CLAIMED' AND target_id=?", Integer.class, first.session())).isEqualTo(1);
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(snapshot()).isEqualTo(before);
            // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            send("owner-soft-deletes-historical-session", "DELETE", "/assistant/sessions/" + first.session(), customer, null, null, 200);
            // 断言历史读取结果为空，验证当前身份无法取得其他会话或已失效归属的引用。
            empty(read("deleted-owner-history-hidden", path(first), customer, null, 200));
            // 核对的实际结果，确认本步骤遵守权限、状态和数据范围约束。
            verify("rollback-answer", "other-session-history-remains-readable");
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(snapshot()).isEqualTo(before);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
            // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?", Integer.class, version)).isEqualTo(2);
            // 把actual回答Histories、actualPersisted引用证据记录行数、original版本最终状态写入校验报告，供统一验收核对。
            facts.put("actualAnswerHistories", 2); facts.put("actualPersistedCitationRows", 2); facts.put("originalVersionFinalStatus", "DISABLED"); facts.put("currentSourceVersion", 13);
            // 把历史消息历史、历史引用证据快照记录行数Unchanged、领取审计记录行数写入校验报告，供统一验收核对。
            facts.put("historyMessages", 4); facts.put("historyCitationSnapshotRowsUnchanged", true); facts.put("claimAuditRows", 1); facts.put("claimedSessionSoftDeleted", true);
            // 把actualSseCitationsMatched历史HTTP、published回答、回滚回答写入校验报告，供统一验收核对。
            facts.put("actualSseCitationsMatchedHistoryHttp", wireCitations.get("published-answer").size() + wireCitations.get("rollback-answer").size());
            // 把响应或文件输入流缓存Expired变更前SQL历史读取、访客会话夹具历史IndependentOfRedisAvailability、database故障NeverEmptySuccess写入校验报告，供统一验收核对。
            facts.put("streamCacheExpiredBeforeSqlHistoryRead", true); facts.put("guestHistoryIndependentOfRedisAvailability", true); facts.put("databaseOutageNeverEmptySuccess", true); facts.put("newModelHttpCalls", 0);
            // 把published回答快照Sha256、published回答写入校验报告，供统一验收核对。
            facts.put("publishedAnswerSnapshotSha256", hash(JSON.writeValueAsBytes(baselines.get("published-answer"))));
            // 把回滚回答快照Sha256、回滚回答写入校验报告，供统一验收核对。
            facts.put("rollbackAnswerSnapshotSha256", hash(JSON.writeValueAsBytes(baselines.get("rollback-answer"))));
            // 把stored消息历史AndCitationsSha256写入校验报告，供统一验收核对。
            facts.put("storedMessagesAndCitationsSha256", hash(JSON.writeValueAsBytes(before)));
            // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
            completed = true;
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
            var output = Path.of("target/gates/knowledge-historical-citation-http.json"); Files.createDirectories(output.toAbsolutePath().getParent());
            // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("completed", completed, "requests", requests, "facts", facts,
                    "scope", "Actual SSE-created FAQ citation snapshots, owner HTTP reads across disable/reactivation/replacement, cache expiry/Redis pause, SQL outage, guest claim and owner soft deletion",
                    "limitations", "Two real synthetic answers from one FAQ version/two indexed versions. No raw cookies, JWT, message IDs, content or quotes retained in this gate. Existing message endpoint and claim behavior only; no new P1 history UI or deployed-browser acceptance, formal provider/quality/capacity or multi-instance proof."));
        }
    }

    // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
    private JsonNode snapshot() {
        // 保存owned，供后续步骤读取、传递或核对本次业务结果。
        var owned = java.util.stream.Stream.of("published-answer", "rollback-answer").map(sessions::get).filter(Objects::nonNull).map(Access::session).toList();
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (owned.isEmpty()) return JSON.createObjectNode();
        // 保存placeholders，供后续步骤读取、传递或核对本次业务结果。
        String placeholders = String.join(",", Collections.nCopies(owned.size(), "?"));
        // 查询消息引用快照、聊天会话、聊天消息的实际数据，供接口结果或业务状态断言使用。
        return JSON.valueToTree(Map.of("messages", p.jdbc.queryForList("SELECT m.* FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no IN (" + placeholders + ") ORDER BY m.id", owned.toArray()),
                "citations", p.jdbc.queryForList("SELECT c.* FROM ai_message_citation c JOIN ai_chat_message m ON m.id=c.message_id JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no IN (" + placeholders + ") ORDER BY c.id", owned.toArray())));
    }
    // 通过实际读取路径取得当前业务数据，供权限与历史一致性断言。
    private JsonNode read(String name, String path, String token, String cookie, int status) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        var before = snapshot(); int embeddings = KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(), chats = KnowledgePublicationJourneyHttpIT.CHATS.get();
        // 调用场景业务接口并保存结果供后续验证。
        var response = send(name, "GET", path, token, cookie, null, status);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(snapshot()).isEqualTo(before); assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings); assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if (status == 200) assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(response.headers().firstValue("Set-Cookie")).isEmpty();
        // 返回业务数据节点，供调用方继续业务验证。
        return data(response);
    }
    // 提取或构造empty，供后续业务断言准确定位当前场景数据。
    private void empty(JsonNode value) { assertThat(value.path("items").size()).isZero(); assertThat(value.path("hasMore").asBoolean()).isFalse(); }
    // 发送测试请求并保留响应，供成功、拒绝和依赖异常路径的断言使用。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、访客会话 Cookie、请求或响应体、状态。
    private HttpResponse<String> send(String name, String method, String path, String token, String cookie, Object body, int status) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if (token != null) request.header("Authorization", "Bearer " + token);
        // 附加访客会话 Cookie，维持匿名会话归属。
        if (cookie != null) request.header("Cookie", cookie);
        // 提供测试来源，经过跨域或访客写入检查。
        if (!method.equals("GET")) request.header("Origin", "http://localhost:5173");
        // 声明 JSON 请求体格式。
        if (body != null) request.header("Content-Type", "application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response = p.http.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case", name, "status", response.statusCode())); assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        if (!path.equals("/auth/login")) assertThat(response.body()).doesNotContain("rag_guest_key", "accessToken", "refreshToken", KnowledgePublicationJourneyHttpIT.PASSWORD, "jdbc:");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return response;
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    private JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    private String path(Access access) { return "/assistant/sessions/" + access.session() + "/messages"; }
    // 通过会话认领接口把访客会话绑定到登录用户，并检查权限与 Cookie 条件。
    private String claim(Access access) { return "/assistant/sessions/" + access.session() + "/claim"; }
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + p.port + "/api/v1" + path); }
    // 对本场景内容计算摘要，验证上传内容或引用证据与持久化摘要一致。
    private String hash(byte[] data) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    private record Access(String session, String cookie, String trace, String event) { }
}
