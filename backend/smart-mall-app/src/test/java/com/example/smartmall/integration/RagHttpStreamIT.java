// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.when;

// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.*;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagPromptVersionProvider;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagAnswerCompletionService;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagConversationService;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.CitationSnapshot;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.TraceSnapshot;
// 引入追踪标识生成相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.infrastructure.ChatProperties;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入本地 HTTP 服务，模拟可控模型响应或远程响应丢失。
import com.sun.net.httpserver.HttpExchange;
// 引入本地 HTTP 服务，模拟可控模型响应或远程响应丢失。
import com.sun.net.httpserver.HttpServer;
// 引入 Java 测试字节流与本地响应处理工具。
import java.io.*;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Files;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring Redis 数据操作与连接支持。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.test.context.ActiveProfiles;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 Spring 真实 Bean 的故障注入支持。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.*;

// 覆盖真实应用 HTTP、SQL、Redis 和上游 HTTP；检索审核结论使用明确的合成夹具。
/** Real application HTTP, SQL, Redis and provider HTTP; retrieval decisions are synthetic fixtures. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 为测试设置整体执行期限，防止并发或流式等待永久阻塞。
@Timeout(20)
// 启用本场景专用测试配置，固定流式、并发和超时参数。
@ActiveProfiles("rag-http-it")
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别。
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        // 固定 smart-mall.rag.request-rate.guest-requests-per-hour 的测试值为 1000。
        "smart-mall.rag.request-rate.guest-requests-per-hour=1000",
        // 固定 smart-mall.rag.request-rate.user-requests-per-hour 的测试值为 2000。
        "smart-mall.rag.request-rate.user-requests-per-hour=2000",
        // 固定 smart-mall.rag.stream.timeout 的测试值为 4s；固定 smart-mall.rag.stream.pool-size 的测试值为 1。
        "smart-mall.rag.stream.timeout=4s", "smart-mall.rag.stream.pool-size=1",
        // 固定 smart-mall.rag.stream.queue-capacity 的测试值为 2；固定 smart-mall.rag.sse.heartbeat-interval 的测试值为 100ms。
        "smart-mall.rag.stream.queue-capacity=2", "smart-mall.rag.sse.heartbeat-interval=100ms",
        // 固定 smart-mall.chat.model-name 的测试值为 synthetic-model；配置合成上游标识或空值。
        "smart-mall.chat.model-name=synthetic-model", "smart-mall.chat.api-key=synthetic-placeholder",
        // 固定 smart-mall.chat.max-retries 的测试值为 0；固定 smart-mall.chat.request-timeout 的测试值为 2s。
        "smart-mall.chat.max-retries=0", "smart-mall.chat.request-timeout=2s",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭知识索引工作线程；关闭商品增量工作线程。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        // 固定 spring.data.redis.timeout 的测试值为 500ms；固定 spring.data.redis.connect-timeout 的测试值为 500ms。
        "spring.data.redis.timeout=500ms", "spring.data.redis.connect-timeout=500ms"
})
// 验证真实 HTTP 的 RAG 流式回答、回放与中断的集成行为。
class RagHttpStreamIT {
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("rag_http_it").withUsername("test").withPassword("test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            // 将容器服务端口映射到宿主随机端口。
            .withExposedPorts(6379);
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 用于检索和引用的合成知识正文，供本类场景共享。
    static final String CONTENT = "Synthetic warranty evidence for application transport tests.";
    // 保存 ANSWER，供本类场景共享。
    static final String ANSWER = "合成回答";
    // 保存 DELTA，供本类场景共享。
    static final String DELTA = "data: {\"choices\":[{\"delta\":{\"content\":\"" + ANSWER + "\"}}]}\n\n";
    // 保存 测试浏览器来源，供本类场景共享。
    static final String ORIGIN = "http://localhost:5173";
    // 保存 MODEL_PERMITS，供本类场景共享。
    static final String MODEL_PERMITS = "smart-mall:rag:{admission}:model";
    // 创建线程安全故障模式引用。
    static final AtomicReference<Mode> MODE = new AtomicReference<>(Mode.SUCCESS);
    // 创建线程安全调用计数器。
    static final AtomicInteger PROVIDER_CALLS = new AtomicInteger();
    // 创建并发信号闩以固定测试交错顺序。
    static volatile CountDownLatch providerEntered = new CountDownLatch(1);
    // 创建并发信号闩以固定测试交错顺序。
    static volatile CountDownLatch releaseProvider = new CountDownLatch(1);
    // 创建场景所需线程池，支持受控并发或心跳调度。
    static final ExecutorService PROVIDER_THREADS = Executors.newCachedThreadPool();
    // 启动本地流式模型服务，根据测试模式产生完整、停滞或提前结束的 SSE 响应。
    static final HttpServer PROVIDER = provider();

    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 registry：动态配置注册器。
    static void properties(DynamicPropertyRegistry registry) {
        // 使用测试 MySQL 容器的 JDBC 地址。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 使用测试数据库用户名。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 指定本地测试上游或空地址。
        registry.add("smart-mall.chat.base-url", () -> "http://127.0.0.1:" + PROVIDER.getAddress().getPort() + "/v1");
        // 使用测试专用 JWT 私钥进行签名。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入Redis 操作模板。
    @Autowired StringRedisTemplate redis;
    // 从测试上下文注入chatProperties。
    @Autowired ChatProperties chatProperties;
    // 从测试上下文注入promptVersions。
    @Autowired RagPromptVersionProvider promptVersions;
    // 从测试上下文注入索引完成确认服务。
    @Autowired RagAnswerCompletionService completion;
    // 从测试上下文注入conversations。
    @Autowired RagConversationService conversations;
    // 从测试上下文注入ids。
    @Autowired TraceIdGenerator ids;
    // 注册测试替身，隔离当前场景不需要真实调用的依赖。
    @MockitoBean RagKnowledgeRetrievalPort retrieval;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 写入本场景需要的合成业务数据与权限夹具。
    void fixtures() {
        // 释放对应信号闩，让等待线程继续处理。
        releaseProvider.countDown();
        // 创建并发信号闩以固定测试交错顺序。
        providerEntered = new CountDownLatch(1);
        // 创建并发信号闩以固定测试交错顺序。
        releaseProvider = new CountDownLatch(1);
        // 设置原子状态或故障模式。
        MODE.set(Mode.SUCCESS);
        // 设置原子状态或故障模式。
        PROVIDER_CALLS.set(0);
        // 全部前置写入限定在当前可丢弃容器，不接触开发数据库。
        // All fixture writes are confined to this disposable container, never the development database.
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT IGNORE INTO sys_user (id, username, password_hash, nickname, status) "
                // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                + "VALUES (97500001, 'rag-http-fixture', 'synthetic', 'Fixture', 'ACTIVE')");
        // 向文件对象元数据写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT IGNORE INTO sys_file_object
                    (id, bucket, object_key, original_name, content_type, size_bytes, sha256, biz_type)
                VALUES (97500002, 'rag-http-it', 'fixture.txt', 'fixture.txt', 'text/plain', 100,
                    UNHEX(SHA2('fixture',256)), 'KNOWLEDGE')
                """);
        // 向ai_knowledge_source 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT IGNORE INTO ai_knowledge_source (id, source_code, source_type, title, created_by)
                VALUES (97500003, 'rag-http-fixture', 'MANUAL', 'Synthetic manual', 97500001)
                """);
        // 向ai_knowledge_version 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT IGNORE INTO ai_knowledge_version (id, source_id, version_no, file_id, content_hash, status)
                VALUES (97500004, 97500003, 1, 97500002, UNHEX(SHA2('fixture',256)), 'ACTIVE')
                """);
        // 向ai_knowledge_chunk 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT IGNORE INTO ai_knowledge_chunk
                    (id, source_id, knowledge_version_id, chunk_no, es_doc_id, content_hash, status)
                VALUES (97500005, 97500003, 97500004, 1, '97500004:1', UNHEX(SHA2(?,256)), 'INDEXED')
                """, CONTENT);
        // 优先复用迁移已创建的活跃提示词模板，仅在不存在时补入测试模板。
        // Prefer the existing active template if migrations seeded it; create one only if absent.
        // 向ai_prompt_template 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_prompt_template (id, template_code, name, purpose, created_by)
                SELECT 97500006, 'SHOPPING_RAG', 'Synthetic prompt', 'Transport test', 97500001
                WHERE NOT EXISTS (SELECT 1 FROM ai_prompt_template WHERE template_code = 'SHOPPING_RAG')
                """);
        // 向ai_prompt_version 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("""
                INSERT INTO ai_prompt_version
                    (id, template_id, version_no, content, content_hash, variables_schema, status, created_by)
                SELECT 97500007, t.id, 999, 'Answer from {{context}}.', UNHEX(SHA2('fixture',256)),
                       JSON_OBJECT(), 'ACTIVE', 97500001
                FROM ai_prompt_template t WHERE t.template_code = 'SHOPPING_RAG'
                  AND NOT EXISTS (SELECT 1 FROM ai_prompt_version v WHERE v.template_id = t.id AND v.status = 'ACTIVE')
                """);
        // 读取ai_knowledge_chunk 表的实际数据库事实，作为接口返回值之外的核对依据。
        String hash = jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=97500005", String.class);
        // 构造检索命中、引用与路由的合成结果，将流式测试聚焦到输出和持久化。
        when(retrieval.retrieve(any(), any())).thenReturn(new RetrievalResult(1, 2,
                // 构造审核结论和候选知识快照，控制回答可使用的引用证据。
                new Decision(DecisionType.ALLOW, List.of(new Candidate("97500003", "97500004", "97500005",
                        // 绑定本次调用的参数：1, 1, hash, CONTENT, 0.9, true, null, CONTENT, "Synthetic manual", 1)), "synthetic"；所属方、记录范围和预期值由当前场景明确给定。
                        1, 1, hash, CONTENT, 0.9, true, null, CONTENT, "Synthetic manual", 1)), "synthetic")));
        // 断言 chatProperties.configured()为真。
        assertThat(chatProperties.configured()).isTrue();
        // 选取chatProperties.baseUrl()作为断言对象，后续检查其值、状态或可见性。
        assertThat(chatProperties.baseUrl()).startsWith("http://127.0.0.1:");
        // 断言 promptVersions.activeShoppingRag().id()大于零。
        assertThat(promptVersions.activeShoppingRag().id()).isPositive();
    }

    // 释放被测试阻塞的上游请求，防止断言失败后线程残留。
    @AfterEach void releaseStalledProvider() { releaseProvider.countDown(); }
    // 关闭本地合成上游及其线程池，释放测试网络资源。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void closeProvider() { PROVIDER.stop(0); PROVIDER_THREADS.shutdownNow(); }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证完整流保存引用，只有所属方能回放且不会再次生成回答。
    void completedStreamPersistsCitationsAndReplaysOnlyToOwnerWithoutRegeneration() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        Stream stream = stream(session);
        // 对stream.events()提取指定字段后继续校验，验证当前场景的数据约束。
        assertThat(stream.events()).extracting(Event::type)
                // 断言 上一行选定的业务结果恰好按顺序包含 "accepted", "status", "retrieval", "status", "token", "citation", "done"。
                .containsExactly("accepted", "status", "retrieval", "status", "token", "citation", "done");
        // 把完整 SSE 响应体拆为事件列表，供终态、引用和回放断言使用。
        Event accepted = stream.events().getFirst();
        // 解析统一响应包并返回 data 业务节点。
        String message = accepted.data().path("messageId").asText();
        // 写入检索路由、命中数和错误原因等客服观测夹具。
        String trace = trace(message);
        // 断言 status(message)等于 "COMPLETED"。
        assertThat(status(message)).isEqualTo("COMPLETED");
        // 选取聊天消息的 content 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT content FROM ai_chat_message WHERE message_no=?", String.class, message))
                // 断言 上一行选定的业务结果等于 ANSWER。
                .isEqualTo(ANSWER);
        // 断言 消息引用记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m "
                // 断言 上一行选定的业务结果等于 1。
                + "ON m.id=c.message_id WHERE m.message_no=?", Integer.class, message)).isEqualTo(1);
        // 断言 ai_trace 表记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id=?", Integer.class, trace)).isEqualTo(1);
        // 把完整 SSE 响应体拆为事件列表，供终态、引用和回放断言使用。
        var token = stream.events().stream().filter(event -> event.type().equals("token")).findFirst().orElseThrow();
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        var replay = request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), token.id());
        // 断言 HTTP 响应状态码等于 200。
        assertThat(replay.statusCode()).isEqualTo(200);
        // 断言 events(replay的响应内容等于 stream.events(。
        assertThat(events(replay.body())).isEqualTo(stream.events().subList(5, 7));
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        var malformed = request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), "bad-id");
        // 断言 HTTP 响应状态码等于 400。
        assertThat(malformed.statusCode()).isEqualTo(400);
        // 断言 malformed的响应内容包含 "ERR-001"。
        assertThat(malformed.body()).contains("ERR-001").doesNotContain("synthetic-chat-key");
        // 对指定版本或对象执行删除操作。
        redis.delete("smart-mall:rag:sse:v1:" + trace);
        // 以 GET 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        var expired = request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), token.id());
        // 断言 HTTP 响应状态码等于 409。
        assertThat(expired.statusCode()).isEqualTo(409);
        // 断言 expired的响应内容包含 "ERR-006", "SSE replay window has expired"。
        assertThat(expired.body()).contains("ERR-006", "SSE replay window has expired")
                // 断言 上一行选定的业务结果不泄露或不包含 "synthetic-chat-key"。
                .doesNotContain("synthetic-chat-key");
        // 断言 HTTP 响应状态码等于 401。
        assertThat(request("GET", "/chat/stream/" + trace + "/replay", null, null, null).statusCode()).isEqualTo(401);
        // 断言 request("GET", "/chat/stream/" + trace + "/replay", null,等于 404。
        assertThat(request("GET", "/chat/stream/" + trace + "/replay", null,
                // 断言 上一行选定的业务结果等于 404。
                "rag_guest_key=" + "B".repeat(43), null).statusCode()).isEqualTo(404);
        // 断言 PROVIDER_CALLS.get()等于 1。
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
        // 断言 聊天消息记录数等于 2。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id "
                // 断言 上一行选定的业务结果等于 2。
                + "WHERE s.session_no=?", Integer.class, session.id())).isEqualTo(2);
        // 断言 HTTP 响应状态码等于 200。
        assertThat(request("DELETE", "/sessions/" + session.id(), null, session.cookie(), null).statusCode()).isEqualTo(200);
        // 断言 HTTP 响应状态码等于 404。
        assertThat(request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), null).statusCode()).isEqualTo(404);
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证配置来源的 CORS 预检允许 Last-Event-ID，其他来源被拒。
    void browserPreflightAllowsLastEventIdOnlyFromConfiguredOrigin() throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var allowed = client.send(HttpRequest.newBuilder(uri("/chat/stream/01K80000000000000000000031/replay"))
                // 设置测试浏览器来源，覆盖真实 CORS 或写请求来源校验。
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).header("Origin", ORIGIN)
                // 补充当前 HTTP 请求所需的协议头。
                .header("Access-Control-Request-Method", "GET")
                // 补充当前 HTTP 请求所需的协议头。
                .header("Access-Control-Request-Headers", "last-event-id").build(), HttpResponse.BodyHandlers.ofString());
        // 断言 HTTP 响应状态码等于 200。
        assertThat(allowed.statusCode()).isEqualTo(200);
        // 选取allowed.headers().firstValue("Access-Control-Allow-Headers").orElse("").toLowerCase()作为断言对象，后续检查其值、状态或可见性。
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Headers").orElse("").toLowerCase())
                // 断言 上一行选定的业务结果包含 "last-event-id"。
                .contains("last-event-id");
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var denied = client.send(HttpRequest.newBuilder(uri("/chat/stream/01K80000000000000000000031/replay"))
                // 设置测试浏览器来源，覆盖真实 CORS 或写请求来源校验。
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).header("Origin", "https://untrusted.invalid")
                // 补充当前 HTTP 请求所需的协议头。
                .header("Access-Control-Request-Method", "GET").build(), HttpResponse.BodyHandlers.ofString());
        // 断言 HTTP 响应状态码等于 403。
        assertThat(denied.statusCode()).isEqualTo(403);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 为测试设置整体执行期限，防止并发或流式等待永久阻塞。
    @Timeout(60)
    // 测量真实客户端首内容 token 与完成耗时，并核对持久化计时事实。
    void measuresFirstContentTokenAndCompletionWithPersistedTimingFacts() throws Exception {
        // 设置原子状态或故障模式。
        MODE.set(Mode.DELAYED_SUCCESS);
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int i = 0; i < 5; i++) measureStreamTiming();
        // 创建可追加的场景结果集合。
        List<TimingSample> samples = new ArrayList<>();
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int i = 0; i < 30; i++) samples.add(measureStreamTiming());
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
        // 断言 PROVIDER_CALLS.get()等于 35。
        assertThat(PROVIDER_CALLS.get()).isEqualTo(35);
        // 创建保留插入顺序的验收事实映射。
        Map<String, Object> report = new LinkedHashMap<>();
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        report.put("generatedAt", Instant.now().toString());
        // 记录当前业务事实。
        report.put("scope", "Real loopback application SSE, MySQL, Redis and local synthetic provider HTTP. Retrieval is a verified synthetic fixture, not a real ES/embedding measurement.");
        // 记录当前业务事实。
        report.put("limitations", "Warm-cache sequential local observation; provider delays 80ms before first content token and 80ms before DONE. Client receive gaps can coalesce due to buffering/scheduling; server timing verifies the injected delays. No real provider latency, cost, throughput or production SLA claim.");
        // 记录当前业务事实。
        report.put("warmup", 5);
        // 记录当前业务事实。
        report.put("measured", samples.size());
        // 记录当前业务事实。
        report.put("errors", 0);
        // 记录当前业务事实。
        report.put("samples", samples);
        // 记录当前业务事实。
        report.put("clientFirstToken", quantiles(samples.stream().map(TimingSample::clientFirstTokenMs).toList()));
        // 记录当前业务事实。
        report.put("clientDone", quantiles(samples.stream().map(TimingSample::clientDoneMs).toList()));
        // 记录当前业务事实。
        report.put("clientEof", quantiles(samples.stream().map(TimingSample::clientEofMs).toList()));
        // 记录当前业务事实。
        report.put("serverFirstToken", quantiles(samples.stream().map(value -> (double) value.serverFirstTokenMs()).toList()));
        // 记录当前业务事实。
        report.put("serverGeneration", quantiles(samples.stream().map(value -> (double) value.serverGenerationMs()).toList()));
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output = Path.of(System.getProperty("smartmall.perf.rag-output", "target/performance/rag-sse-http.json"));
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), report);
    }

    // 测量客户端首内容 token、完成事件与 EOF 时刻，并对应数据库计时事实。
    private TimingSample measureStreamTiming() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        long started = System.nanoTime();
        // 保存 firstToken 身份令牌、done，供后续测试步骤使用。
        double firstToken = -1, done = -1;
        // 创建可追加的场景结果集合。
        List<Event> received = new ArrayList<>();
        // 向实际 RAG 端点打开流式 HTTP 连接，保留输入流用于中断与逐事件断言。
        var response = openStream(session);
        // 断言 HTTP 响应状态码等于 200。
        assertThat(response.statusCode()).isEqualTo(200);
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            // 保存 event，供后续测试步骤使用。
            Event event;
            // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
            while ((event = readEvent(reader)) != null) {
                // 将本次观察结果加入集合。
                received.add(event);
                // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
                double elapsed = (System.nanoTime() - started) / 1_000_000d;
                // 按 (event.type() 条件决定是否处理当前请求或退出等待。
                if (event.type().equals("token") && !event.data().path("text").asText().isEmpty() && firstToken < 0) firstToken = elapsed;
                // 按 (event.type() 条件决定是否处理当前请求或退出等待。
                if (event.type().equals("done")) done = elapsed;
            }
        }
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        double eof = (System.nanoTime() - started) / 1_000_000d;
        // 对received提取指定字段后继续校验，验证当前场景的数据约束。
        assertThat(received).extracting(Event::type)
                // 断言 上一行选定的业务结果恰好按顺序包含 "accepted", "status", "retrieval", "status", "token", "citation", "done"。
                .containsExactly("accepted", "status", "retrieval", "status", "token", "citation", "done");
        // 选取firstToken作为断言对象，后续检查其值、状态或可见性。
        assertThat(firstToken).isGreaterThanOrEqualTo(60);
        // 客户端可能一次读到已缓冲的 TOKEN 和 DONE，故下面通过服务器计时事实核对注入延迟。
        // A client can read buffered TOKEN and DONE together; injected delay is asserted in server timing below.
        // 选取done作为断言对象，后续检查其值、状态或可见性。
        assertThat(done).isGreaterThanOrEqualTo(firstToken);
        // 选取eof作为断言对象，后续检查其值、状态或可见性。
        assertThat(eof).isGreaterThanOrEqualTo(done);
        // 解析统一响应包并返回 data 业务节点。
        String message = received.getFirst().data().path("messageId").asText();
        // 断言 status(message)等于 "COMPLETED"。
        assertThat(status(message)).isEqualTo("COMPLETED");
        // 写入检索路由、命中数和错误原因等客服观测夹具。
        String trace = trace(message);
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        Map<String, Object> persisted = jdbc.queryForMap(
                // 补充当前合成请求、断言或证据的文本参数。
                "SELECT first_token_ms, generation_ms, total_ms FROM ai_trace WHERE trace_id=?", trace);
        // 保存 serverFirst，供后续测试步骤使用。
        int serverFirst = ((Number) persisted.get("first_token_ms")).intValue();
        // 保存 索引代际，供后续测试步骤使用。
        int generation = ((Number) persisted.get("generation_ms")).intValue();
        // 保存 total，供后续测试步骤使用。
        int total = ((Number) persisted.get("total_ms")).intValue();
        // 解析统一响应包并返回 data 业务节点。
        int doneDuration = received.getLast().data().path("durationMs").asInt();
        // 选取serverFirst作为断言对象，后续检查其值、状态或可见性。
        assertThat(serverFirst).isGreaterThanOrEqualTo(60);
        // 选取索引代际作为断言对象，后续检查其值、状态或可见性。
        assertThat(generation).isGreaterThanOrEqualTo(140);
        // 选取total作为断言对象，后续检查其值、状态或可见性。
        assertThat(total).isGreaterThanOrEqualTo(Math.max(serverFirst, generation));
        // 选取doneDuration作为断言对象，后续检查其值、状态或可见性。
        assertThat(doneDuration).isGreaterThanOrEqualTo(total);
        // 断言 消息引用记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m "
                // 断言 上一行选定的业务结果等于 1。
                + "ON m.id=c.message_id WHERE m.message_no=?", Integer.class, message)).isEqualTo(1);
        // 绑定客户端首 token、完成与 EOF 耗时以及服务器计时，供分位数归档，并返回该测试对象。
        return new TimingSample(firstToken, done, eof, serverFirst, generation, total, doneDuration);
    }

    // 排序计时样本并计算分位数，归档本机流式接口的实测耗时。
    // 参数 values：需要统计分位数的本机计时样本。
    private Map<String, Double> quantiles(List<Double> values) {
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        var sorted = values.stream().sorted().toList();
        // 返回Map.of("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1),，供场景后续操作或断言复用。
        return Map.of("p50Ms", sorted.get((int) Math.ceil(sorted.size() * .5) - 1),
                // 设置p95Ms等结构化参数或证据字段。
                "p95Ms", sorted.get((int) Math.ceil(sorted.size() * .95) - 1));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让上游在发出 token 后提前结束，验证只生成一次失败终态并释放许可证。
    void providerEofAfterTokenProducesOneFailedTerminalAndReleasesPermit() throws Exception {
        // 设置原子状态或故障模式。
        MODE.set(Mode.PARTIAL_EOF);
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        Stream stream = stream(session());
        // 断言 stream.events()包含 "token"。
        assertThat(stream.events()).extracting(Event::type).contains("token").endsWith("error").doesNotContain("done");
        // 断言 stream.events().stream().filter(event -> event.type().equals("error"))的数量为 1。
        assertThat(stream.events().stream().filter(event -> event.type().equals("error"))).hasSize(1);
        // 断言 stream.events().getLast().data()中的 code等于 "RAG_DEPENDENCY_UNAVAILABLE"。
        assertThat(stream.events().getLast().data().path("code").asText()).isEqualTo("RAG_DEPENDENCY_UNAVAILABLE");
        // 断言 status(stream.events().getFirst().data()中的 消息标识等于 "FAILED"。
        assertThat(status(stream.events().getFirst().data().path("messageId").asText())).isEqualTo("FAILED");
        // 断言 PROVIDER_CALLS.get()等于 1。
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证上游配额错误映射为专门错误类型，响应不会引导自动重试。
    void providerQuotaIsTypedAndDoesNotInviteAutomaticRetry() throws Exception {
        // 设置原子状态或故障模式。
        MODE.set(Mode.QUOTA);
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        Stream stream = stream(session());
        // 断言 stream.events().getLast().type()等于 "error"。
        assertThat(stream.events().getLast().type()).isEqualTo("error");
        // 断言 stream.events().getLast().data()中的 code等于 "CHAT_PROVIDER_QUOTA_EXHAUSTED"。
        assertThat(stream.events().getLast().data().path("code").asText()).isEqualTo("CHAT_PROVIDER_QUOTA_EXHAUSTED");
        // 断言 stream.events().getLast().data()中的 retryable为假。
        assertThat(stream.events().getLast().data().path("retryable").asBoolean()).isFalse();
        // 断言 stream的响应内容不泄露或不包含 "private-provider-body", "synthetic-placeholder"。
        assertThat(stream.body()).doesNotContain("private-provider-body", "synthetic-placeholder");
        // 断言 status(stream.events().getFirst().data()中的 消息标识等于 "FAILED"。
        assertThat(status(stream.events().getFirst().data().path("messageId").asText())).isEqualTo("FAILED");
        // 断言 PROVIDER_CALLS.get()等于 1。
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让上游响应体停滞，验证超时取消消息后同一所属方和工作线程仍可处理下次请求。
    void stalledBodyDeadlineCancelsMessageAndNextRequestCanUseSameOwnerAndWorker() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 设置原子状态或故障模式。
        MODE.set(Mode.STALL);
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        Stream stalled = stream(session);
        // 把完整 SSE 响应体拆为事件列表，供终态、引用和回放断言使用。
        String message = stalled.events().getFirst().data().path("messageId").asText();
        // 有界等待消息达到指定状态，检查断连、超时与故障的异步终态。
        awaitStatus(message, "CANCELLED");
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
        // 释放对应信号闩，让等待线程继续处理。
        releaseProvider.countDown();
        // 设置原子状态或故障模式。
        MODE.set(Mode.SUCCESS);
        // 断言 stream(session).events().getLast().type()等于 "done"。
        assertThat(stream(session).events().getLast().type()).isEqualTo("done");
        // 断言 PROVIDER_CALLS.get()等于 2。
        assertThat(PROVIDER_CALLS.get()).isEqualTo(2);
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 破坏 Redis 回放数据，验证失败关闭、回答不误完成且许可证不泄漏。
    void redisReplayCorruptionFailsClosedWithoutCompletingAnswerOrLeakingPermit() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 设置原子状态或故障模式。
        MODE.set(Mode.STALL);
        // 向实际 RAG 端点打开流式 HTTP 连接，保留输入流用于中断与逐事件断言。
        var response = openStream(session);
        // 断言 HTTP 响应状态码等于 200。
        assertThat(response.statusCode()).isEqualTo(200);
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var input = response.body(); var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            // 按 SSE 协议逐行读取事件 ID、类型与 JSON 数据，直到一个完整事件结束。
            Event accepted = readEvent(reader);
            // 断言 providerEntered.await(3, TimeUnit.SECONDS)为真。
            assertThat(providerEntered.await(3, TimeUnit.SECONDS)).isTrue();
            // 解析统一响应包并返回 data 业务节点。
            String message = accepted.data().path("messageId").asText();
            // 写入检索路由、命中数和错误原因等客服观测夹具。
            String trace = trace(message);
            // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
            redis.opsForValue().set("smart-mall:rag:sse:v1:" + trace, "synthetic-wrong-type", Duration.ofMinutes(1));
            // 释放对应信号闩，让等待线程继续处理。
            releaseProvider.countDown();
            // 读取流中剩余文本，供 EOF、取消或后续事件断言使用。
            String remaining = readRest(reader);
            // 断言 remaining不泄露或不包含 "event:done", "private-provider-body"。
            assertThat(remaining).doesNotContain("event:done", "private-provider-body");
            // 有界等待消息达到指定状态，检查断连、超时与故障的异步终态。
            awaitStatus(message, "FAILED");
            // 选取HTTP 响应状态码作为断言对象，后续检查其值、状态或可见性。
            assertThat(request("GET", "/chat/stream/" + trace + "/replay", null, session.cookie(), null).statusCode())
                    // 断言 上一行选定的业务结果等于 503。
                    .isEqualTo(503);
        }
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让检索依赖失败，验证模型调用前就终止并标记消息失败。
    void retrievalDependencyFailureStopsBeforeProviderAndMarksFailed() throws Exception {
        // 将同步或资源故障转为明确的测试失败。
        when(retrieval.retrieve(any(), any())).thenThrow(new IllegalStateException("private-retrieval-body"));
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        Stream stream = stream(session());
        // 断言 stream.events()恰好按顺序包含 "accepted", "status", "error"。
        assertThat(stream.events()).extracting(Event::type).containsExactly("accepted", "status", "error");
        // 断言 status(stream.events().getFirst().data()中的 消息标识等于 "FAILED"。
        assertThat(status(stream.events().getFirst().data().path("messageId").asText())).isEqualTo("FAILED");
        // 断言 stream的响应内容不泄露或不包含 "private-retrieval-body"。
        assertThat(stream.body()).doesNotContain("private-retrieval-body");
        // 断言 PROVIDER_CALLS.get()为零。
        assertThat(PROVIDER_CALLS.get()).isZero();
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 关闭真实 HTTP 连接，验证消息被取消且并发许可证释放。
    void closingRealHttpConnectionCancelsMessageAndReleasesPermit() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 设置原子状态或故障模式。
        MODE.set(Mode.STALL);
        // 保存 聊天消息记录，供后续测试步骤使用。
        String message;
        // 向实际 RAG 端点打开流式 HTTP 连接，保留输入流用于中断与逐事件断言。
        var response = openStream(session);
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var input = response.body(); var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            // 按 SSE 协议逐行读取事件 ID、类型与 JSON 数据，直到一个完整事件结束。
            message = readEvent(reader).data().path("messageId").asText();
            // 断言 providerEntered.await(3, TimeUnit.SECONDS)为真。
            assertThat(providerEntered.await(3, TimeUnit.SECONDS)).isTrue();
        }
        // 有界等待消息达到指定状态，检查断连、超时与故障的异步终态。
        awaitStatus(message, "CANCELLED");
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
        // 断言 PROVIDER_CALLS.get()等于 1。
        assertThat(PROVIDER_CALLS.get()).isEqualTo(1);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 让引用外键失败，验证消息完成状态和所有成功事实整体回滚。
    void citationForeignKeyFailureRollsBackCompletedMessageAndAllSuccessFacts() throws Exception {
        // 读取ai_knowledge_chunk 表的实际数据库事实，作为接口返回值之外的核对依据。
        String hash = jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=97500005", String.class);
        // 构造检索命中、引用与路由的合成结果，将流式测试聚焦到输出和持久化。
        when(retrieval.retrieve(any(), any())).thenReturn(new RetrievalResult(1, 2,
                // 构造审核结论和候选知识快照，控制回答可使用的引用证据。
                new Decision(DecisionType.ALLOW, List.of(new Candidate("97500003", "97500004", "97509999",
                        // 绑定本次调用的参数：1, 1, hash, CONTENT, 0.9, true, null, CONTENT, "Synthetic manual", 1)), "synthetic"；所属方、记录范围和预期值由当前场景明确给定。
                        1, 1, hash, CONTENT, 0.9, true, null, CONTENT, "Synthetic manual", 1)), "synthetic")));
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        Stream stream = stream(session());
        // 把完整 SSE 响应体拆为事件列表，供终态、引用和回放断言使用。
        String message = stream.events().getFirst().data().path("messageId").asText();
        // 断言 stream.events()包含 "token"。
        assertThat(stream.events()).extracting(Event::type).contains("token").endsWith("error")
                // 断言 上一行选定的业务结果不泄露或不包含 "citation", "done"。
                .doesNotContain("citation", "done");
        // 断言 status(message)等于 "FAILED"。
        assertThat(status(message)).isEqualTo("FAILED");
        // 核对失败或取消的回答没有留下成功轨迹、命中与引用事实。
        assertNoSuccessFacts(message);
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 生成过程中删除会话，验证迟到回答不能提交成功结果。
    void deletingSessionDuringGenerationPreventsLateAnswerAndSuccessFacts() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 设置原子状态或故障模式。
        MODE.set(Mode.STALL);
        // 向实际 RAG 端点打开流式 HTTP 连接，保留输入流用于中断与逐事件断言。
        var response = openStream(session);
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var input = response.body(); var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            // 按 SSE 协议逐行读取事件 ID、类型与 JSON 数据，直到一个完整事件结束。
            String message = readEvent(reader).data().path("messageId").asText();
            // 断言 providerEntered.await(3, TimeUnit.SECONDS)为真。
            assertThat(providerEntered.await(3, TimeUnit.SECONDS)).isTrue();
            // 断言 HTTP 响应状态码等于 200。
            assertThat(request("DELETE", "/sessions/" + session.id(), null, session.cookie(), null).statusCode()).isEqualTo(200);
            // 释放对应信号闩，让等待线程继续处理。
            releaseProvider.countDown();
            // 断言 readRest(reader)不泄露或不包含 "event:citation", "event:done"。
            assertThat(readRest(reader)).doesNotContain("event:citation", "event:done");
            // 有界等待消息达到指定状态，检查断连、超时与故障的异步终态。
            awaitStatus(message, "CANCELLED");
            // 核对失败或取消的回答没有留下成功轨迹、命中与引用事实。
            assertNoSuccessFacts(message);
        }
        // 有界等待并核对 Redis 中不存在残留并发占用。
        awaitNoPermits();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 在轨迹写入后取消，验证整段 SQL 完成事务回滚。
    void cancellationAfterTraceWritesRollsBackEntireSqlCompletion() throws Exception {
        // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
        Session session = session();
        // 保存 guestHash，供后续测试步骤使用。
        byte[] guestHash = java.security.MessageDigest.getInstance("SHA-256")
                // 对 UTF-8 内容计算摘要，用于内容一致性或幂等键比较。
                .digest(session.cookie().substring("rag_guest_key=".length()).getBytes(StandardCharsets.US_ASCII));
        // 构造用户或游客的会话所属方。
        var owner = new ConversationOwner(null, guestHash);
        // 保存 traceId 业务标识，供后续测试步骤使用。
        String traceId = ids.next();
        // 从业务返回数据中提取标识。
        var assistant = conversations.appendPendingAssistant(session.id(), owner, traceId);
        // 按预期消息状态执行条件流转，防止迟到结果覆盖已取消或失败的消息。
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.PENDING,
                // 指定助手消息目标状态、内容和统计字段，覆盖流式开始或取消后的状态约束。
                ChatMessageStatus.STREAMING, "", 0, null);
        // 读取ai_knowledge_chunk 表的实际数据库事实，作为接口返回值之外的核对依据。
        String hash = jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=97500005", String.class);
        // 构造检索轨迹快照，记录路由、计数、错误及耗时，供原子写入验证。
        var trace = new TraceSnapshot(traceId, "Synthetic completion", assistant.sessionId(), null, null, assistant.id(),
                // 设置KNOWLEDGE、COMPLETED、synthetic等结构化参数或证据字段。
                "KNOWLEDGE", "COMPLETED", null, null, promptVersions.activeShoppingRag().id(), "synthetic",
                // 绑定本次调用的参数：1, 1, 0, 1, 0, 0, 1, 2, 0, 0, null, null, null；所属方、记录范围和预期值由当前场景明确给定。
                1, 1, 0, 1, 0, 0, 1, 2, 0, 0, null, null, null);
        // 构造带来源、片段和内容证据的检索候选，供引用与回答验证。
        var candidate = new RagRetrievalCandidate(new RetrievalHitSnapshot("RRF", 1, 97500005L, 97500003L,
                // 绑定本次调用的参数：97500004L, null, 0.9, true, 1, hash, "{}"), CONTENT, "Synthetic manual", 1；所属方、记录范围和预期值由当前场景明确给定。
                97500004L, null, 0.9, true, 1, hash, "{}"), CONTENT, "Synthetic manual", 1);
        // 构造消息引用快照，绑定来源版本、片段序号与用户可见摘录。
        var citation = new CitationSnapshot(97500003L, 97500004L, 97500005L, null, 1, 1, "Synthetic manual", 1, CONTENT);
        // 创建线程安全调用计数器。
        var checks = new AtomicInteger();
        // 验证该故障路径被拒绝，并抛出 CancellationException。
        assertThatThrownBy(() -> completion.complete(assistant, owner, ANSWER, trace, List.of(candidate),
                // 为当前测试依赖提供回调，在实际调用时按本场景设定处理参数和结果。
                List.of(citation), () -> {
                    // 按 (checks.incrementAndGet() 条件决定是否处理当前请求或退出等待。
                    if (checks.incrementAndGet() == 3) throw new CancellationException("Synthetic deadline after writes");
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                })).isInstanceOf(CancellationException.class);
        // 断言 checks.get()等于 3。
        assertThat(checks.get()).isEqualTo(3);
        // 断言 status(assistant.messageNo())等于 "STREAMING"。
        assertThat(status(assistant.messageNo())).isEqualTo("STREAMING");
        // 核对失败或取消的回答没有留下成功轨迹、命中与引用事实。
        assertNoSuccessFacts(assistant.messageNo());
        // 断言 PROVIDER_CALLS.get()为零。
        assertThat(PROVIDER_CALLS.get()).isZero();
        // 按预期消息状态执行条件流转，防止迟到结果覆盖已取消或失败的消息。
        conversations.transitionAssistantMessage(assistant.messageNo(), ChatMessageStatus.STREAMING,
                // 指定助手消息目标状态、内容和统计字段，覆盖流式开始或取消后的状态约束。
                ChatMessageStatus.CANCELLED, "", 0, null);
    }

    // 核对失败或取消的回答没有留下成功轨迹、命中与引用事实。
    // 参数 message：目标消息编号或合成内容。
    private void assertNoSuccessFacts(String message) {
        // 断言 ai_trace 表记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE trace_id=?", Integer.class, trace(message))).isZero();
        // 断言 消息引用记录数等于 201。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m "
                // 断言 上一行选定的业务结果为零。
                + "ON m.id=c.message_id WHERE m.message_no=?", Integer.class, message)).isZero();
        // 断言 检索命中记录数等于 201。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit h JOIN ai_trace t "
                // 断言 上一行选定的业务结果为零。
                + "ON t.id=h.trace_pk WHERE t.trace_id=?", Integer.class, trace(message))).isZero();
    }

    // 通过实际 HTTP 接口创建游客会话，取得会话标识和 Cookie。
    private Session session() throws Exception {
        // 以 POST 方法向指定会话资源发送真实 HTTP 请求，保留响应供协议与业务断言。
        var response = request("POST", "/sessions", "{}", null, null);
        // 断言 HTTP 响应状态码等于 201。
        assertThat(response.statusCode()).isEqualTo(201);
        // 保存 游客会话 Cookie，供后续测试步骤使用。
        String cookie = response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        return new Session(JSON.readTree(response.body()).path("data").path("sessionId").asText(), cookie);
    }

    // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
    // 参数 session：当前会话标识与 Cookie。
    private Stream stream(Session session) throws Exception {
        // 向实际 RAG 端点打开流式 HTTP 连接，保留输入流用于中断与逐事件断言。
        var response = openStream(session);
        // 断言 HTTP 响应状态码等于 200。
        assertThat(response.statusCode()).isEqualTo(200);
        // 选取response.headers().firstValue("Content-Type").orElse("")作为断言对象，后续检查其值、状态或可见性。
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("text/event-stream");
        // 保存 请求负载，供后续测试步骤使用。
        String body;
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var input = response.body()) {
            // 按指定字符集把实际响应字节转换为文本。
            body = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        // 绑定完整 SSE 正文与解析事件列表，供回放和终态断言，并返回该测试对象。
        return new Stream(body, events(body));
    }

    // 向实际 RAG 端点打开流式 HTTP 连接，保留输入流用于中断与逐事件断言。
    // 参数 session：当前会话标识与 Cookie。
    private HttpResponse<InputStream> openStream(Session session) throws Exception {
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        String body = JSON.writeValueAsString(Map.of("sessionId", session.id(), "message", "保修是什么"));
        // 返回client.send(HttpRequest.newBuilder(uri("/chat/stream")).timeout(Duration.ofSeconds(10))，供场景后续操作或断言复用。
        return client.send(HttpRequest.newBuilder(uri("/chat/stream")).timeout(Duration.ofSeconds(10))
                // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                .header("Content-Type", "application/json").header("Cookie", session.cookie())
                // 设置实际 HTTP 方法与请求体，保持测试通过真实协议入口执行。
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    // 发送指定会话 API 方法、正文和游客凭证，并可携带 Last-Event-ID 申请回放。
    // 参数 method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；body：业务请求体或待解析响应正文；cookie：游客会话 Cookie，空值表示不携带游客凭证；lastId：SSE 回放中断点事件标识。
    private HttpResponse<String> request(String method, String path, String body, String cookie, String lastId) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10));
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        if (body != null) builder.header("Content-Type", "application/json");
        // 仅在提供游客凭证时添加会话 Cookie。
        if (cookie != null) builder.header("Cookie", cookie);
        // 按 (lastId != null) 条件决定是否处理当前请求或退出等待。
        if (lastId != null) builder.header("Last-Event-ID", lastId);
        // 返回client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()，供场景后续操作或断言复用。
        return client.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                // 构造带身份、来源和 JSON 内容类型的 HTTP 请求。
                : HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + "/api/v1/assistant" + path); }
    // 读取或断言业务状态，验证操作的实际流转。
    // 参数 message：目标消息编号或合成内容。
    private String status(String message) {
        // 读取聊天消息的实际数据库事实，作为接口返回值之外的核对依据。
        return jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?", String.class, message);
    }
    // 写入检索路由、命中数和错误原因等客服观测夹具。
    // 参数 message：目标消息编号或合成内容。
    private String trace(String message) {
        // 读取聊天消息的实际数据库事实，作为接口返回值之外的核对依据。
        return jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?", String.class, message);
    }
    // 有界等待消息达到指定状态，检查断连、超时与故障的异步终态。
    // 参数 message：目标消息编号或合成内容；expected：预期业务值或 HTTP 状态。
    private void awaitStatus(String message, String expected) throws Exception {
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
        while (!expected.equals(status(message)) && System.nanoTime() < end) Thread.sleep(20);
        // 断言 status(message)等于 expected。
        assertThat(status(message)).isEqualTo(expected);
    }
    // 有界等待并核对 Redis 中不存在残留并发占用。
    private void awaitNoPermits() throws Exception {
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
        while (redis.opsForZSet().zCard(MODEL_PERMITS) != 0 && System.nanoTime() < end) Thread.sleep(20);
        // 断言 redis.opsForZSet().zCard(MODEL_PERMITS)为零。
        assertThat(redis.opsForZSet().zCard(MODEL_PERMITS)).isZero();
    }
    // 把完整 SSE 响应体拆为事件列表，供终态、引用和回放断言使用。
    // 参数 body：业务请求体或待解析响应正文。
    private List<Event> events(String body) throws Exception {
        // 创建可追加的场景结果集合。
        List<Event> events = new ArrayList<>();
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (var reader = new BufferedReader(new StringReader(body))) {
            // 保存 event，供后续测试步骤使用。
            Event event;
            // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
            while ((event = readEvent(reader)) != null) events.add(event);
        }
        // 返回List.copyOf(events)，供场景后续操作或断言复用。
        return List.copyOf(events);
    }
    // 按 SSE 协议逐行读取事件 ID、类型与 JSON 数据，直到一个完整事件结束。
    // 参数 reader：读取 SSE 文本的缓冲输入流。
    private Event readEvent(BufferedReader reader) throws Exception {
        // 初始化 SSE 事件标识、类型、JSON 数据及当前读取行，逐字段累积一个完整事件。
        String id = null, type = null, data = null, line;
        // 逐行读取 SSE 输入流，遇到事件分隔空行时返回完整事件。
        while ((line = reader.readLine()) != null) {
            // 遇到空行且已有事件类型时，解析累积 data 并返回一个完整 SSE 事件。
            if (line.isEmpty() && type != null) return new Event(id, type, JSON.readTree(data));
            // 读取 SSE 的 id 字段并去除前缀及首尾空白，保存回放中断点。
            if (line.startsWith("id:")) id = line.substring(3).strip();
            // 读取 SSE 的 event 字段，区分 TOKEN、DONE 和失败等事件类型。
            if (line.startsWith("event:")) type = line.substring(6).strip();
            // 读取 SSE 的 data 字段，保留该事件的 JSON 负载。
            if (line.startsWith("data:")) data = line.substring(5).strip();
        }
        // 输入流已到达 EOF 且未组成新事件，返回空值结束 SSE 解析。
        return null;
    }
    // 读取流中剩余文本，供 EOF、取消或后续事件断言使用。
    // 参数 reader：读取 SSE 文本的缓冲输入流。
    private String readRest(BufferedReader reader) throws IOException {
        // 累积逐行读取的剩余 SSE 文本。
        StringBuilder result = new StringBuilder();
        // 保存 当前读取的 SSE 文本行，供后续测试步骤使用。
        String line;
        // 逐行读取尚未消费的响应内容并恢复换行，直到实际 EOF。
        while ((line = reader.readLine()) != null) result.append(line).append('\n');
        // 返回尚未消费的 SSE 响应全文，供 EOF 与后续事件断言。
        return result.toString();
    }

    // 启动本地流式模型服务，根据测试模式产生完整、停滞或提前结束的 SSE 响应。
    private static HttpServer provider() {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 选择本机回环地址与随机可用端口，隔离合成模型服务。
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            // 给本地服务配置测试线程池。
            server.setExecutor(PROVIDER_THREADS);
            // 注册本地合成上游的 HTTP 路由与响应处理。
            server.createContext("/v1/chat/completions", RagHttpStreamIT::respond);
            // 启动本地合成服务或独立测试工作进程。
            server.start();
            // 返回本地合成 HTTP 服务，供场景后续操作或断言复用。
            return server;
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch (IOException exception) { throw new ExceptionInInitializerError(exception); }
    }
    // 根据当前故障模式向本地模型请求写出受控 HTTP 和 SSE 内容。
    // 参数 exchange：本地模型服务的实际 HTTP 请求上下文。
    private static void respond(HttpExchange exchange) throws IOException {
        // 原子累计一次调用或已完成事件。
        PROVIDER_CALLS.incrementAndGet();
        // 读取并消费模型请求体，再按当前测试模式产生受控响应。
        exchange.getRequestBody().readAllBytes();
        // 读取当前模型故障模式，决定返回成功、配额失败、停滞或提前 EOF。
        Mode mode = MODE.get();
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try (exchange) {
            // 在配额故障模式返回带专门错误码的 429，验证应用映射为不可自动重试的配额异常。
            if (mode == Mode.QUOTA) {
                // 保存 请求负载，供后续测试步骤使用。
                byte[] body = "{\"error\":{\"code\":\"insufficient_quota\",\"message\":\"private-provider-body\"}}"
                        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
                        .getBytes(StandardCharsets.UTF_8);
                // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                // 写出本地合成服务的 HTTP 状态和响应长度。
                exchange.sendResponseHeaders(429, body.length);
                // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
                exchange.getResponseBody().write(body);
                // 已达到当前等待或响应分支的目标，结束本次方法处理。
                return;
            }
            // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            // 写出本地合成服务的 HTTP 状态和响应长度。
            exchange.sendResponseHeaders(200, 0);
            // 在停滞模式保持响应连接但不输出正文，验证应用自己的读取截止时间。
            if (mode == Mode.STALL) {
                // 先写出 SSE 心跳并保持连接，模拟响应体停滞而非正常完成。
                exchange.getResponseBody().write(": waiting\n\n".getBytes(StandardCharsets.UTF_8));
                // 立即刷新响应流，确保客户端在连接仍打开时已经观察到本次增量。
                exchange.getResponseBody().flush();
                // 释放对应信号闩，让等待线程继续处理。
                providerEntered.countDown();
                // 进入需要故障恢复或异常断言保护的测试步骤。
                try { releaseProvider.await(8, TimeUnit.SECONDS); }
                // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
                // 已达到当前等待或响应分支的目标，结束本次方法处理。
                catch (InterruptedException exception) { Thread.currentThread().interrupt(); return; }
            }
            // 在延迟成功模式插入可控等待，分别测量正文 token 与完成事件时刻。
            if (mode == Mode.DELAYED_SUCCESS) {
                // 先写出只含角色而无正文的 SSE 增量，确保首内容 token 计时不被角色事件提前触发。
                exchange.getResponseBody().write("data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}\n\n".getBytes(StandardCharsets.UTF_8));
                // 立即刷新响应流，确保客户端在连接仍打开时已经观察到本次增量。
                exchange.getResponseBody().flush();
                // 进入需要故障恢复或异常断言保护的测试步骤。
                try { Thread.sleep(80); }
                // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
                // 已达到当前等待或响应分支的目标，结束本次方法处理。
                catch (InterruptedException exception) { Thread.currentThread().interrupt(); return; }
            }
            // 写出合成的正文 token 增量，供首 token、部分输出和终态断言。
            exchange.getResponseBody().write(DELTA.getBytes(StandardCharsets.UTF_8));
            // 立即刷新响应流，确保客户端在连接仍打开时已经观察到本次增量。
            exchange.getResponseBody().flush();
            // 在延迟成功模式插入可控等待，分别测量正文 token 与完成事件时刻。
            if (mode == Mode.DELAYED_SUCCESS) {
                // 进入需要故障恢复或异常断言保护的测试步骤。
                try { Thread.sleep(80); }
                // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
                // 已达到当前等待或响应分支的目标，结束本次方法处理。
                catch (InterruptedException exception) { Thread.currentThread().interrupt(); return; }
            }
            // 仅在非提前 EOF 模式下写出 [DONE]，验证缺少终止标记会被识别为生成失败。
            if (mode != Mode.PARTIAL_EOF) exchange.getResponseBody().write("data: [DONE]\n\n".getBytes(StandardCharsets.UTF_8));
        }
    }
    // 列出本地模型完整响应、提前 EOF、配额失败及停滞等受控模式。
    enum Mode { SUCCESS, PARTIAL_EOF, QUOTA, STALL, DELAYED_SUCCESS }
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record TimingSample(double clientFirstTokenMs, double clientDoneMs, double clientEofMs,
                        // 保存 服务器首正文 token 耗时、服务器模型生成耗时、服务器总体耗时，供后续测试步骤使用。
                        int serverFirstTokenMs, int serverGenerationMs, int serverTotalMs, int doneDurationMs) { }
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Session(String id, String cookie) { }
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Stream(String body, List<Event> events) { }
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Event(String id, String type, JsonNode data) { }
}
