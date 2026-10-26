package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobExecutor;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobWorkerService;
import com.example.smartmall.knowledge.application.KnowledgeParseWorkerService;
import com.example.smartmall.knowledge.application.KnowledgeEmbeddingWorkerService;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobStageService;
import com.example.smartmall.knowledge.application.KnowledgeIndexWorkerProperties;
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
import com.sun.net.httpserver.HttpServer;
import com.example.smartmall.trade.application.CheckoutPreviewService;
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.containers.wait.strategy.Wait;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CheckoutPreviewIT {

    private static final long OWNER_ID = 9_810_000_000_000_001L;
    private static final long OTHER_OWNER_ID = 9_810_000_000_000_002L;
    private static final long OPERATOR_ID = 9_810_000_000_000_003L;
    private static final long CATEGORY_ID = 9_810_000_000_000_010L;
    private static final long ATTRIBUTE_ID = 9_810_000_000_000_011L;
    private static final long PRODUCT_ID = 9_810_000_000_000_020L;
    private static final long OFF_SALE_PRODUCT_ID = 9_810_000_000_000_021L;
    private static final long SKU_VALID_ID = 9_810_000_000_000_030L;
    private static final long SKU_DISABLED_ID = 9_810_000_000_000_031L;
    private static final long SKU_OUT_OF_STOCK_ID = 9_810_000_000_000_032L;
    private static final long SKU_LIMITED_ID = 9_810_000_000_000_033L;
    private static final long SKU_OFF_SALE_ID = 9_810_000_000_000_034L;
    private static final long FILE_ID = 9_810_000_000_000_040L;
    private static final long MEDIA_ID = 9_810_000_000_000_041L;
    private static final long WAREHOUSE_ID = 9_810_000_000_000_050L;
    private static final long CART_ID = 9_810_000_000_000_060L;
    private static final long ADDRESS_ID = 9_810_000_000_000_070L;
    private static final long OTHER_ADDRESS_ID = 9_810_000_000_000_071L;
    private static final long KNOWLEDGE_SOURCE_ID = 9_810_000_000_000_080L;
    private static final long CUSTOMER_ROLE_ID = 1L;
    private static final long PRODUCT_OPERATOR_ROLE_ID = 3L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    private static final String MINIO_BUCKET = "checkout-outage-it";
    private static final String MINIO_ACCESS = "checkout-test-access";
    private static final String MINIO_SECRET = "checkout-test-secret";
    private static final java.util.concurrent.atomic.AtomicBoolean MODELS_AVAILABLE =
            new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicInteger MODEL_CALLS =
            new java.util.concurrent.atomic.AtomicInteger();
    private static HttpServer models;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_checkout_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.2.14-alpine"))
            .withExposedPorts(6379);

    @Container
    private static final GenericContainer<?> MINIO = new GenericContainer<>(
            DockerImageName.parse("minio/minio:RELEASE.2025-09-07T16-13-09Z"))
            .withEnv("MINIO_ROOT_USER", MINIO_ACCESS)
            .withEnv("MINIO_ROOT_PASSWORD", MINIO_SECRET)
            .withCommand("server", "/data")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000).forStatusCode(200));

    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    @BeforeAll
    static void createMinioBucket() throws Exception {
        minioClient().makeBucket(MakeBucketArgs.builder().bucket(MINIO_BUCKET).build());
        models = HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        models.createContext("/v1/", exchange -> {
            MODEL_CALLS.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            boolean available = MODELS_AVAILABLE.get();
            String payload = !available ? "private-synthetic-provider-error" :
                    exchange.getRequestURI().getPath().endsWith("/embeddings")
                            ? "{\"data\":[{\"index\":0,\"embedding\":[0.9,0.1]}]}"
                            : "{\"choices\":[{\"message\":{\"content\":\"Synthetic recovery\"},\"finish_reason\":\"stop\"}]}";
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(available ? 200 : 503, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
            exchange.close();
        });
        models.start();
    }

    @AfterAll
    static void stopSyntheticModels() {
        if (models != null) models.stop(0);
    }

    private static MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint("http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000))
                .credentials(MINIO_ACCESS, MINIO_SECRET).build();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl()
                + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                + "connectTimeout=2000&socketTimeout=2000");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("smart-mall.trade.checkout-preview.ttl", () -> "5m");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
        registry.add("smart-mall.infrastructure.minio.enabled", () -> "true");
        registry.add("smart-mall.infrastructure.minio.endpoint", () ->
                "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000));
        registry.add("smart-mall.infrastructure.minio.access-key", () -> MINIO_ACCESS);
        registry.add("smart-mall.infrastructure.minio.secret-key", () -> MINIO_SECRET);
        registry.add("smart-mall.infrastructure.minio.bucket", () -> MINIO_BUCKET);
        registry.add("spring.elasticsearch.uris", () -> "http://" + ES.getHost() + ":" + ES.getMappedPort(9200));
        registry.add("spring.elasticsearch.socket-timeout", () -> "1s");
        registry.add("smart-mall.deployment.elasticsearch-index-prefix", () -> "checkout-outage-it");
        registry.add("smart-mall.search.product.embedding-dimensions", () -> 2);
        registry.add("smart-mall.search.public-api.hybrid-enabled", () -> true);
        registry.add("smart-mall.embedding.base-url", () -> "http://127.0.0.1:" + models.getAddress().getPort() + "/v1");
        registry.add("smart-mall.embedding.api-key", () -> "synthetic-placeholder");
        registry.add("smart-mall.embedding.dimensions", () -> 2);
        registry.add("smart-mall.embedding.max-retries", () -> 0);
        registry.add("smart-mall.chat.base-url", () -> "http://127.0.0.1:" + models.getAddress().getPort() + "/v1");
        registry.add("smart-mall.chat.api-key", () -> "synthetic-placeholder");
        registry.add("smart-mall.chat.model-name", () -> "synthetic-chat");
        registry.add("smart-mall.chat.max-retries", () -> 0);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CheckoutPreviewService checkoutPreviewService;

    @Autowired
    private CheckoutPreviewStore checkoutPreviewStore;

    @Autowired
    private SensitiveTextProtector sensitiveTextProtector;

    @Autowired
    private KnowledgeIndexJobWorkerService knowledgeLeases;

    @Autowired
    private KnowledgeParseWorkerService knowledgeParser;

    @Autowired
    private KnowledgeIndexJobCompletionService knowledgeCompletion;

    @Autowired
    private KnowledgeIndexJobStageService knowledgeStages;

    @Autowired
    private ProductSearchIndexProvisioner productIndexes;

    @Autowired
    private ElasticsearchProductIndexStore productIndexWriter;

    @Autowired
    private ChatClient chatClient;

    @Test
    @Order(96)
    void modelOutageDegradesHybridSearchWithoutBlockingOrdersAndModelsRecover() throws Exception {
        seedSearchIndex();
        MODELS_AVAILABLE.set(false);
        int beforeCalls = MODEL_CALLS.get();
        mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "hybrid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.degraded").value(true))
                .andExpect(jsonPath("$.data.degradationReason").value("EMBEDDING_UNAVAILABLE"));
        var chatRequest = new ChatClient.ChatRequest(
                List.of(new ChatClient.Message("user", "Synthetic outage query")), 64, 0);
        assertThatThrownBy(() -> chatClient.complete(chatRequest))
                .isInstanceOf(ChatProviderUnavailableException.class)
                .hasMessageNotContaining("private-synthetic-provider-error");
        assertThat(MODEL_CALLS.get()).isEqualTo(beforeCalls + 2);
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        assertOrderCreationIsIdempotent(createPreviewToken(), "checkout-during-model-outage");
        assertThat(MODEL_CALLS.get()).as("Trading APIs never call either model provider")
                .isEqualTo(beforeCalls + 2);

        MODELS_AVAILABLE.set(true);
        assertThat(chatClient.complete(chatRequest).text()).isEqualTo("Synthetic recovery");
        mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "hybrid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.degraded").value(false))
                .andExpect(jsonPath("$.data.mode").value("HYBRID"));
    }

    @Test
    @Order(97)
    void searchFailsClosedDuringEsOutageWhileProductAndOrderApisContinueAndSearchRecovers() throws Exception {
        seedSearchIndex();
        String productId = Long.toString(PRODUCT_ID);
        assertSearchFindsFixture();
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(ES.getContainerId()).exec();
        try {
            mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "bm25"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "5"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value("搜索暂不可用，请稍后重试或通过分类浏览商品。"));
            mockMvc.perform(get("/api/v1/products/{id}", PRODUCT_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(productId));
            assertOrderCreationIsIdempotent(createPreviewToken(), "checkout-during-es-outage");
        } finally {
            docker.unpauseContainerCmd(ES.getContainerId()).exec();
        }
        assertSearchFindsFixture();
    }

    private void seedSearchIndex() {
        var contract = productIndexes.provision();
        String productId = Long.toString(PRODUCT_ID);
        String skuId = Long.toString(SKU_VALID_ID);
        productIndexWriter.upsert(contract, new ProductIndexDocument(productId, "CHECKOUT_VALID_PRODUCT",
                "Checkout product", "", List.of(), "Synthetic outage fixture", null, "",
                Long.toString(CATEGORY_ID), List.of(Long.toString(CATEGORY_ID)), List.of(),
                List.of(new ProductIndexDocument.SkuSummary(skuId, "CHECKOUT_VALID_SKU",
                        new BigDecimal("89.90"), Map.of())),
                new BigDecimal("89.90"), new BigDecimal("89.90"), true, "ON_SALE", 1,
                LocalDateTime.of(2026, 10, 21, 0, 0), List.of(0.9, 0.1)));
        productIndexes.switchReadAlias(null);
    }

    private void assertSearchFindsFixture() throws Exception {
        mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "bm25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.degraded").value(false));
    }

    @Test
    @Order(98)
    void minioReadOutageSchedulesBoundedKnowledgeRetryAndParsingRecovers() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source (id, source_code, source_type, title, status, created_by)
                VALUES (?, 'CHECKOUT_MINIO_OUTAGE', 'MANUAL', 'Synthetic knowledge', 'ENABLED', ?)
                """, KNOWLEDGE_SOURCE_ID, OPERATOR_ID);
        var response = mockMvc.perform(multipart("/api/v1/admin/knowledge/sources/{id}/versions", KNOWLEDGE_SOURCE_ID)
                        .file(new MockMultipartFile("file", "outage.txt", "text/plain",
                                "Synthetic knowledge for storage outage recovery.".getBytes(StandardCharsets.UTF_8)))
                        .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                                .authorities(new SimpleGrantedAuthority("knowledge:manage"))))
                .andExpect(status().isAccepted()).andReturn();
        var received = objectMapper.readTree(response.getResponse().getContentAsByteArray()).path("data");
        long jobId = Long.parseLong(received.path("jobId").asText());
        long versionId = Long.parseLong(received.path("versionId").asText());
        var claim = knowledgeLeases.claim("minio-outage-owner", 100).stream()
                .filter(value -> value.id() == jobId).findFirst().orElseThrow();
        var embeddings = org.mockito.Mockito.mock(KnowledgeEmbeddingWorkerService.class);
        var alias = org.mockito.Mockito.mock(KnowledgeIndexReadAliasPort.class);
        var heartbeat = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        try {
            var executor = new KnowledgeIndexJobExecutor(knowledgeLeases, knowledgeParser, embeddings,
                    knowledgeStages, knowledgeCompletion, alias, heartbeat,
                    new KnowledgeIndexWorkerProperties(), java.time.Clock.systemUTC());
            executor.execute(claim, "minio-outage-owner");
            assertThat(jdbcTemplate.queryForMap(
                    "SELECT status, retry_count, lease_owner, error_code FROM ops_index_job WHERE id = ?", jobId))
                    .containsEntry("status", "RETRY_WAIT").containsEntry("retry_count", 1)
                    .containsEntry("lease_owner", null)
                    .containsEntry("error_code", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE");
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId))
                    .isEqualTo("FAILED");
            org.mockito.Mockito.verifyNoInteractions(embeddings, alias);
        } finally {
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();
            heartbeat.shutdownNow();
        }
        assertThat(knowledgeLeases.claim("early-owner", 100)).noneMatch(value -> value.id() == jobId);
        jdbcTemplate.update("UPDATE ops_index_job SET next_retry_at = DATE_SUB(UTC_TIMESTAMP(3), INTERVAL 1 SECOND) WHERE id = ?", jobId);
        var retry = knowledgeLeases.claim("recovered-owner", 100).stream()
                .filter(value -> value.id() == jobId).findFirst().orElseThrow();
        assertThat(retry.retryCount()).isEqualTo(1);
        assertThat(knowledgeParser.process(retry, "recovered-owner").versionStatus()).isEqualTo("INDEXING");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT stage FROM ops_index_job WHERE id = ?", String.class, jobId)).isEqualTo("SPLIT");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId)).isEqualTo("INDEXING");
    }

    @Test
    @Order(99)
    void minioOutageLeavesUploadFailedWhileOrdersContinueAndUploadsRecover() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        var docker = DockerClientFactory.instance().client();
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        try {
            mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                            .file(new MockMultipartFile("file", "outage.png", "image/png",
                                    new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
                            .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                                    .authorities(new SimpleGrantedAuthority("catalog:manage"))))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value("File storage is temporarily unavailable."));
            assertThat(jdbcTemplate.queryForList(
                    "SELECT status FROM sys_file_object WHERE created_by = ?", String.class, OPERATOR_ID))
                    .containsExactly("FAILED");
            String previewToken = createPreviewToken();
            assertOrderCreationIsIdempotent(previewToken, "checkout-during-minio-outage");
        } finally {
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean recovered = false;
            while (System.nanoTime() < deadline) {
                try {
                    recovered = minioClient().bucketExists(BucketExistsArgs.builder().bucket(MINIO_BUCKET).build());
                    if (recovered) break;
                } catch (Exception unavailable) {
                    // Pausing preserves the process, data and mapped port during the outage.
                }
                Thread.sleep(100L);
            }
            assertThat(recovered).as("MinIO recovers with the original bucket").isTrue();
        }
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(new MockMultipartFile("file", "recovered.png", "image/png",
                                new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
                        .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                                .authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        assertThat(jdbcTemplate.queryForList(
                "SELECT status FROM sys_file_object WHERE created_by = ?", String.class, OPERATOR_ID))
                .containsExactlyInAnyOrder("FAILED", "ACTIVE");
    }

    @Test
    @Order(100)
    void checkoutPreviewApiFailsClosedWhenRedisIsUnavailableWithoutCreatingOrder() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        DockerClientFactory.instance().client().pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            mockMvc.perform(post("/api/v1/checkout-previews")
                            .with(customer(OWNER_ID))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(previewRequest(ADDRESS_ID)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value(
                            "Checkout preview storage is temporarily unavailable."));
            mockMvc.perform(post("/api/v1/orders")
                            .with(customer(OWNER_ID))
                            .header("Idempotency-Key", "checkout-redis-outage-retry")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(orderRequest(previewToken, ADDRESS_ID, null)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        } finally {
            DockerClientFactory.instance().client().unpauseContainerCmd(REDIS.getContainerId()).exec();
            ((org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory)
                    redisTemplate.getConnectionFactory()).resetConnection();
            awaitRedisRecovery();
        }
        assertNoPartialOrder();
        assertOrderCreationIsIdempotent(previewToken, "checkout-redis-outage-retry");
    }

    @Test
    @Order(100)
    void orderSubmissionFailsClosedDuringMysqlOutageAndCanBeRetriedAfterRecovery() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        DockerClientFactory.instance().client().pauseContainerCmd(MYSQL.getContainerId()).exec();
        try {
            mockMvc.perform(post("/api/v1/orders")
                            .with(customer(OWNER_ID))
                            .header("Idempotency-Key", "checkout-mysql-outage-no-partial")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(orderRequest(previewToken, ADDRESS_ID, null)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        } finally {
            DockerClientFactory.instance().client().unpauseContainerCmd(MYSQL.getContainerId()).exec();
            awaitMysqlRecovery();
        }

        assertNoPartialOrder();
        assertOrderCreationIsIdempotent(previewToken, "checkout-mysql-outage-no-partial");
    }

    private void assertNoPartialOrder() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU_VALID_ID))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order_item", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_inventory_log WHERE sku_id = ?", Integer.class, SKU_VALID_ID))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'", Integer.class))
                .isZero();
    }

    private void assertOrderCreationIsIdempotent(String previewToken, String key) throws Exception {
        String request = orderRequest(previewToken, ADDRESS_ID, null);
        String orderId = objectMapper.readTree(mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray())
                .path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU_VALID_ID))
                .isEqualTo(1);
    }

    @BeforeEach
    void resetState() {
        clearCaches();
        deleteTestData();
        createUser(OWNER_ID, "checkout_owner", CUSTOMER_ROLE_ID);
        createUser(OTHER_OWNER_ID, "checkout_other", CUSTOMER_ROLE_ID);
        createUser(OPERATOR_ID, "checkout_operator", PRODUCT_OPERATOR_ROLE_ID);
        insertCatalogFixtures();
        insertAddress(ADDRESS_ID, OWNER_ID, true);
        insertAddress(OTHER_ADDRESS_ID, OTHER_OWNER_ID, true);
    }

    @Test
    @Order(1)
    void checkoutPreviewRequiresAuthenticationAndOrderCreateAuthority() throws Exception {
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(operator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    @Order(2)
    void createsReadyPreviewWithTokenAndStoresSnapshotInRedis() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 2, true);

        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(true))
                .andExpect(jsonPath("$.data.addressId").value(Long.toString(ADDRESS_ID)))
                .andExpect(jsonPath("$.data.goodsAmount").value("179.80"))
                .andExpect(jsonPath("$.data.freightAmount").value("0.00"))
                .andExpect(jsonPath("$.data.payAmount").value("179.80"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].skuId").value(Long.toString(SKU_VALID_ID)))
                .andExpect(jsonPath("$.data.items[0].quantity").value(2))
                .andExpect(jsonPath("$.data.invalidLines.length()").value(0))
                .andExpect(jsonPath("$.data.previewToken").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
                .andReturn();

        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        String token = data.path("previewToken").asText();
        CheckoutPreviewSnapshot snapshot = checkoutPreviewService.requireValid(OWNER_ID, token);
        assertThat(snapshot.userId()).isEqualTo(OWNER_ID);
        assertThat(snapshot.addressId()).isEqualTo(ADDRESS_ID);
        assertThat(snapshot.items()).hasSize(1);
        assertThat(snapshot.payAmount().toPlainString()).isEqualTo("179.80");
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("smart-mall:checkout-preview", "receiver_cipher");
        Set<String> previewKeys = redisTemplate.keys("smart-mall:checkout-preview:v1:*");
        assertThat(previewKeys).hasSize(1);
        String previewKey = previewKeys.iterator().next();
        assertThat(previewKey).doesNotContain(token);
        assertThat(redisTemplate.getExpire(previewKey, TimeUnit.SECONDS))
                .isBetween(1L, Duration.ofMinutes(5).toSeconds());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?",
                Integer.class,
                OWNER_ID)).isZero();
    }

    @Test
    @Order(3)
    void rejectsMissingAddressEmptySelectionAndUnknownFields() throws Exception {
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        insertSelectedCartLine(SKU_VALID_ID, 1, true);

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(9_899_999_999_999_999L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(OTHER_ADDRESS_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":\"" + ADDRESS_ID + "\",\"payAmount\":\"1.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-002"));
    }

    @Test
    @Order(4)
    void returnsNotReadyWhenSelectedLinesAreInvalidAndDoesNotIssueToken() throws Exception {
        insertSelectedCartLines(List.of(
                new CartItemFixture(SKU_DISABLED_ID, 1),
                new CartItemFixture(SKU_OUT_OF_STOCK_ID, 1),
                new CartItemFixture(SKU_LIMITED_ID, 6),
                new CartItemFixture(SKU_OFF_SALE_ID, 1)));

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(false))
                .andExpect(jsonPath("$.data.previewToken").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.invalidLines.length()").value(4))
                .andExpect(jsonPath("$.data.invalidLines[*].code").value(
                        org.hamcrest.Matchers.containsInAnyOrder(
                                "SKU_DISABLED",
                                "OUT_OF_STOCK",
                                "INSUFFICIENT_STOCK",
                                "PRODUCT_OFF_SALE")));

        assertThat(redisTemplate.keys("smart-mall:checkout-preview:v1:*")).isNullOrEmpty();
    }

    @Test
    @Order(5)
    void requireValidRejectsForeignBlankOrExpiredTokens() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("previewToken").asText();

        assertThat(checkoutPreviewService.requireValid(OWNER_ID, token).addressId())
                .isEqualTo(ADDRESS_ID);

        CheckoutPreviewSnapshot snapshot = checkoutPreviewService.requireValid(OWNER_ID, token);
        checkoutPreviewStore.save("short-lived-preview", snapshot, Duration.ofMillis(1));
        Thread.sleep(50L);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(OTHER_OWNER_ID, token))
                .hasMessageContaining("Checkout preview");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(OWNER_ID, " "))
                .hasMessageContaining("Checkout preview");
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(
                                OWNER_ID, "short-lived-preview"))
                .hasMessageContaining("Checkout preview");
    }

    @Test
    @Order(6)
    void createsOrderAndReplaysSameIdempotentRequestAfterPreviewIsConsumed() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 2, true);
        String previewToken = createPreviewToken();

        MvcResult first = mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "deliver after 6pm")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        String orderNo = objectMapper.readTree(first.getResponse().getContentAsByteArray())
                .path("data").path("orderNo").asText();
        jdbcTemplate.update("UPDATE sys_user_address SET detail_cipher = ? WHERE id = ?",
                sensitiveTextProtector.protect(
                        SensitiveTextPurpose.ADDRESS_DETAIL, "Changed after order"), ADDRESS_ID);

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "deliver after 6pm")))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.orderNo").value(orderNo))
                .andExpect(jsonPath("$.data.addressSnapshot.detail").value("No. 1 Checkout Road"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_VALID_ID)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM ops_outbox_event
                WHERE aggregate_type = 'ORDER' AND event_type = 'ORDER_CREATED'
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    @Order(7)
    void rejectsReuseOfIdempotencyKeyWithDifferentRequestHash() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        String request = orderRequest(previewToken, ADDRESS_ID, "first remark");

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "different remark")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isEqualTo(1);
    }

    @Test
    @Order(8)
    void rechecksStockAndRollsBackAllReservationsWhenOneSkuBecomesUnavailable() throws Exception {
        insertSelectedCartLines(List.of(
                new CartItemFixture(SKU_VALID_ID, 2),
                new CartItemFixture(SKU_LIMITED_ID, 2)));
        String previewToken = createPreviewToken();
        jdbcTemplate.update("UPDATE mall_inventory SET on_hand_qty = 1 WHERE sku_id = ?", SKU_LIMITED_ID);

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-stock-rollback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_VALID_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_LIMITED_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'",
                Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"price", "sku-disabled", "sku-deleted", "product-off-sale", "category-disabled", "binding"})
    @Order(9)
    void rejectsChangedSkuFactsWithoutPartialOrder(String change) throws Exception {
        insertSelectedCartLines(List.of(
                new CartItemFixture(SKU_VALID_ID, 1), new CartItemFixture(SKU_LIMITED_ID, 1)));
        String previewToken = createPreviewToken();
        switch (change) {
            case "price" -> jdbcTemplate.update("UPDATE mall_sku SET sale_price = sale_price + 1 WHERE id = ?", SKU_LIMITED_ID);
            case "sku-disabled" -> jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?", SKU_LIMITED_ID);
            case "sku-deleted" -> jdbcTemplate.update("UPDATE mall_sku SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?", SKU_LIMITED_ID);
            case "product-off-sale" -> jdbcTemplate.update("UPDATE mall_product SET status = 'OFF_SALE' WHERE id = ?", PRODUCT_ID);
            case "category-disabled" -> jdbcTemplate.update("UPDATE mall_category SET status = 'DISABLED' WHERE id = ?", CATEGORY_ID);
            case "binding" -> jdbcTemplate.update("UPDATE mall_sku SET product_id = ? WHERE id = ?", OFF_SALE_PRODUCT_ID, SKU_LIMITED_ID);
            default -> throw new IllegalArgumentException(change);
        }
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-changed-facts-" + change)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        assertNoPartialOrder();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU_LIMITED_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = ?", Integer.class, CART_ID)).isEqualTo(2);
        assertThat(checkoutPreviewStore.find(previewToken)).isPresent();
    }

    @Test
    @Order(9)
    void rejectsAddressChangedAfterPreviewBeforeCreatingOrder() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        jdbcTemplate.update("UPDATE sys_user_address SET detail_cipher = ? WHERE id = ?",
                "changed-after-preview".getBytes(StandardCharsets.UTF_8), ADDRESS_ID);

        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-address-revision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isZero();
    }

    @Test
    @Order(10)
    void listsAndReadsOnlyOwnedOrdersWithStatusFiltering() throws Exception {
        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));
        mockMvc.perform(get("/api/v1/orders").with(customerCreateOnly(OWNER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        String previewToken = createPreviewToken();
        MvcResult created = mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-query-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "query order")))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsByteArray())
                .path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(orderId))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.totalPages").value(1));

        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("status", "PAID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0));

        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .with(customer(OWNER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId))
                .andExpect(jsonPath("$.data.addressSnapshot.detail").value("No. 1 Checkout Road"))
                .andExpect(jsonPath("$.data.timeline[0].status").value("PENDING_PAYMENT"));

        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .with(customer(OTHER_OWNER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    @Test
    @Order(101)
    void returnsServiceUnavailableWhenRedisCannotStorePreview() throws Exception {
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        REDIS.stop();

        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ERR-009"));
    }

    private String createPreviewToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("previewToken").asText();
    }

    private String orderRequest(String previewToken, long addressId, String remark) throws Exception {
        Map<String, String> body = new java.util.LinkedHashMap<>();
        body.put("previewToken", previewToken);
        body.put("addressId", Long.toUnsignedString(addressId));
        if (remark != null) {
            body.put("remark", remark);
        }
        return objectMapper.writeValueAsString(body);
    }

    private void awaitRedisRecovery() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        RuntimeException lastFailure = null;
        while (System.nanoTime() < deadline) {
            try {
                redisTemplate.getConnectionFactory().getConnection().ping();
                return;
            } catch (RuntimeException exception) {
                lastFailure = exception;
                Thread.sleep(100L);
            }
        }
        throw new AssertionError("Redis did not recover after the outage test", lastFailure);
    }

    private void awaitMysqlRecovery() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        RuntimeException lastFailure = null;
        while (System.nanoTime() < deadline) {
            try {
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                return;
            } catch (RuntimeException exception) {
                lastFailure = exception;
                Thread.sleep(100L);
            }
        }
        throw new AssertionError("MySQL did not recover after the outage test", lastFailure);
    }

    private void insertCatalogFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_CHECKOUT_CATEGORY', 'Checkout category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_CHECKOUT_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES
                  (?, 'TEST-CHK-ON', ?, 'Checkout product', 'ON_SALE', ?, ?),
                  (?, 'TEST-CHK-OFF', ?, 'Off-sale checkout product', 'OFF_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID,
                OFF_SALE_PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES
                  (?, ?, 'TEST-CHK-VALID', JSON_OBJECT('Color', 'Black'),
                   UNHEX(SHA2('chk-valid', 256)), 89.90, 'ENABLED', 10),
                  (?, ?, 'TEST-CHK-DISABLED', JSON_OBJECT('Color', 'Gray'),
                   UNHEX(SHA2('chk-disabled', 256)), 39.00, 'DISABLED', 20),
                  (?, ?, 'TEST-CHK-OUT', JSON_OBJECT('Color', 'Red'),
                   UNHEX(SHA2('chk-out', 256)), 29.00, 'ENABLED', 30),
                  (?, ?, 'TEST-CHK-LIMITED', JSON_OBJECT('Color', 'Blue'),
                   UNHEX(SHA2('chk-limited', 256)), 49.00, 'ENABLED', 40),
                  (?, ?, 'TEST-CHK-OFF-SALE', JSON_OBJECT('Color', 'White'),
                   UNHEX(SHA2('chk-off-sale', 256)), 19.00, 'ENABLED', 50)
                """, SKU_VALID_ID, PRODUCT_ID,
                SKU_DISABLED_ID, PRODUCT_ID,
                SKU_OUT_OF_STOCK_ID, PRODUCT_ID,
                SKU_LIMITED_ID, PRODUCT_ID,
                SKU_OFF_SALE_ID, OFF_SALE_PRODUCT_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec (sku_id, attribute_id, value_text, sort_order)
                VALUES (?, ?, 'Black', 10), (?, ?, 'Gray', 10),
                       (?, ?, 'Red', 10), (?, ?, 'Blue', 10), (?, ?, 'White', 10)
                """, SKU_VALID_ID, ATTRIBUTE_ID,
                SKU_DISABLED_ID, ATTRIBUTE_ID,
                SKU_OUT_OF_STOCK_ID, ATTRIBUTE_ID,
                SKU_LIMITED_ID, ATTRIBUTE_ID,
                SKU_OFF_SALE_ID, ATTRIBUTE_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-checkout-it', 'private/checkout/cover.jpg', 'cover.jpg',
                        'image/jpeg', 128, UNHEX(SHA2('checkout-cover', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (?, ?, ?, 'IMAGE', 1, 10)
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_CHK_WH', 'Checkout warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (?, ?, ?, 120, 0), (?, ?, ?, 10, 0),
                       (?, ?, ?, 0, 0), (?, ?, ?, 5, 0), (?, ?, ?, 10, 0)
                """, 9_810_000_000_000_080L, WAREHOUSE_ID, SKU_VALID_ID,
                9_810_000_000_000_081L, WAREHOUSE_ID, SKU_DISABLED_ID,
                9_810_000_000_000_082L, WAREHOUSE_ID, SKU_OUT_OF_STOCK_ID,
                9_810_000_000_000_083L, WAREHOUSE_ID, SKU_LIMITED_ID,
                9_810_000_000_000_084L, WAREHOUSE_ID, SKU_OFF_SALE_ID);
    }

    private void insertSelectedCartLine(long skuId, int quantity, boolean selected) {
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected)
                VALUES (?, ?, ?, ?, ?)
                """, 9_810_000_000_000_090L, CART_ID, skuId, quantity, selected ? 1 : 0);
    }

    private void insertSelectedCartLines(List<CartItemFixture> items) {
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        long itemId = 9_810_000_000_000_090L;
        for (CartItemFixture item : items) {
            jdbcTemplate.update("""
                    INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected)
                    VALUES (?, ?, ?, ?, 1)
                    """, itemId++, CART_ID, item.skuId(), item.quantity());
        }
    }

    private void insertAddress(long addressId, long userId, boolean isDefault) {
        byte[] receiverCipher = sensitiveTextProtector.protect(
                SensitiveTextPurpose.ADDRESS_RECEIVER, "Checkout User");
        byte[] phoneCipher = sensitiveTextProtector.protect(
                SensitiveTextPurpose.ADDRESS_PHONE, "13800138000");
        byte[] detailCipher = sensitiveTextProtector.protect(
                SensitiveTextPurpose.ADDRESS_DETAIL, "No. 1 Checkout Road");
        byte[] hash = new byte[32];
        jdbcTemplate.update("""
                INSERT INTO sys_user_address
                  (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, is_default)
                VALUES (?, ?, ?, ?, ?, '110000', '110100', '110105', ?, ?)
                """, addressId, userId, receiverCipher, phoneCipher, hash,
                detailCipher, isDefault ? 1 : 0);
    }

    private String previewRequest(long addressId) {
        return "{\"addressId\":\"" + Long.toUnsignedString(addressId) + "\"}";
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(long userId) {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("order:create"),
                        new SimpleGrantedAuthority("order:read-own"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(OPERATOR_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"),
                        new SimpleGrantedAuthority("catalog:manage"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customerCreateOnly(
            long userId) {
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("order:create"));
    }

    private void createUser(long userId, String username, long roleId) {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    private void clearCaches() {
        Set<String> rbac = redisTemplate.keys("smart-mall:rbac:*");
        if (rbac != null && !rbac.isEmpty()) {
            redisTemplate.delete(rbac);
        }
        Set<String> previews = redisTemplate.keys("smart-mall:checkout-preview:v1:*");
        if (previews != null && !previews.isEmpty()) {
            redisTemplate.delete(previews);
        }
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM ops_index_job WHERE knowledge_version_id IN (SELECT id FROM ai_knowledge_version WHERE source_id = ?)", KNOWLEDGE_SOURCE_ID);
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE source_id = ?", KNOWLEDGE_SOURCE_ID);
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE id = ?", KNOWLEDGE_SOURCE_ID);
        List<Long> orderIds = jdbcTemplate.queryForList(
                "SELECT id FROM mall_order WHERE user_id IN (?, ?)", Long.class,
                OWNER_ID, OTHER_OWNER_ID);
        for (long orderId : orderIds) {
            jdbcTemplate.update(
                    "DELETE FROM ops_outbox_event WHERE aggregate_type = 'ORDER' AND aggregate_id = ?",
                    orderId);
            jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order_item WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order_address WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM mall_order WHERE id = ?", orderId);
        }
        jdbcTemplate.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART_ID);
        jdbcTemplate.update("DELETE FROM mall_cart WHERE user_id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        jdbcTemplate.update("DELETE FROM sys_user_address WHERE id IN (?, ?)",
                ADDRESS_ID, OTHER_ADDRESS_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE warehouse_id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE created_by = ?", OPERATOR_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?)",
                SKU_VALID_ID, SKU_DISABLED_ID);
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?, ?)",
                SKU_OUT_OF_STOCK_ID, SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?, ?, ?, ?)",
                SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
                SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, OFF_SALE_PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id = ?", ATTRIBUTE_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        for (long userId : List.of(OWNER_ID, OTHER_OWNER_ID, OPERATOR_ID)) {
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private record CartItemFixture(long skuId, int quantity) {
    }
}
