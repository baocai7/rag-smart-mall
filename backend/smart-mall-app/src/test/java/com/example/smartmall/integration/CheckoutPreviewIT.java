package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 断言调用抛出的异常类型及安全错误信息。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 jwt，为本场景提供所需的运行或测试能力。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 引入 post，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 引入 get，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 multipart，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
// 引入 jsonPath，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 header，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 status，为本场景提供所需的运行或测试能力。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 SensitiveTextProtector 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.SensitiveTextProtector;
// 引入 SensitiveTextPurpose 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
// 引入 KnowledgeIndexJobCompletionService，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
// 引入 KnowledgeIndexJobExecutor，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobExecutor;
// 引入 KnowledgeIndexJobWorkerService，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobWorkerService;
// 引入 KnowledgeParseWorkerService，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeParseWorkerService;
// 引入 KnowledgeEmbeddingWorkerService，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeEmbeddingWorkerService;
// 引入 KnowledgeIndexJobStageService，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobStageService;
// 引入 KnowledgeIndexWorkerProperties，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexWorkerProperties;
// 引入知识索引读取Alias端口，供本集成场景调用或断言。
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
// 引入 ProductIndexDocument 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入 ProductSearchIndexProvisioner，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入 ElasticsearchProductIndexStore，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
// 引入 ChatClient 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.rag.domain.ChatClient;
// 引入 ChatProviderUnavailableException 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 引入 CheckoutPreviewService，从应用服务边界验证实际业务流程。
import com.example.smartmall.trade.application.CheckoutPreviewService;
// 引入 CheckoutPreviewSnapshot 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
// 引入 CheckoutPreviewStore 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BucketExistsArgs，为本场景提供所需的运行或测试能力。
import io.minio.BucketExistsArgs;
// 引入 MakeBucketArgs，为本场景提供所需的运行或测试能力。
import io.minio.MakeBucketArgs;
// 引入 MinioClient，为本场景提供所需的运行或测试能力。
import io.minio.MinioClient;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 精确表达金额、预算或数值偏好，避免浮点误差。
import java.math.BigDecimal;
// 引入 LocalDateTime，为本场景提供所需的运行或测试能力。
import java.time.LocalDateTime;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 引入 Base64，为本场景提供所需的运行或测试能力。
import java.util.Base64;
// 表达有序业务数据或请求观测集合。
import java.util.List;
// 表达请求字段、响应证据或测试数据映射。
import java.util.Map;
// 引入 Set，为本场景提供所需的运行或测试能力。
import java.util.Set;
// 指定异步等待和缓存过期时间的单位。
import java.util.concurrent.TimeUnit;
// 在每个测试前建立隔离的身份与夹具。
import org.junit.jupiter.api.BeforeEach;
// 在测试类开始前准备共享依赖。
import org.junit.jupiter.api.BeforeAll;
// 在整个测试类结束后释放共享资源。
import org.junit.jupiter.api.AfterAll;
// 引入 MethodOrderer，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.api.MethodOrderer;
// 引入 Order，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.api.Order;
// 声明需要由 JUnit 执行的测试场景。
import org.junit.jupiter.api.Test;
// 引入 TestMethodOrder，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.api.TestMethodOrder;
// 引入 ParameterizedTest，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.params.provider.ValueSource;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 AutoConfigureMockMvc，为本场景提供所需的运行或测试能力。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 HttpHeaders，为本场景提供所需的运行或测试能力。
import org.springframework.http.HttpHeaders;
// 引入 MediaType，为本场景提供所需的运行或测试能力。
import org.springframework.http.MediaType;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 MockMultipartFile，为本场景提供所需的运行或测试能力。
import org.springframework.mock.web.MockMultipartFile;
// 引入 SimpleGrantedAuthority，为本场景提供所需的运行或测试能力。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 引入 MockMvc，为本场景提供所需的运行或测试能力。
import org.springframework.test.web.servlet.MockMvc;
// 引入 MvcResult，为本场景提供所需的运行或测试能力。
import org.springframework.test.web.servlet.MvcResult;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName，为本场景提供所需的运行或测试能力。
import org.testcontainers.utility.DockerImageName;
// 等待容器提供可用接口后再启动测试。
import org.testcontainers.containers.wait.strategy.Wait;

// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest
// 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 声明需要执行的业务验证场景。
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
// 本集成测试验证模型故障时混合搜索降级但不阻塞下单，服务恢复后模型调用重新成功。
class CheckoutPreviewIT {

    // 定义结算用户主键场景常量，为后续业务输入与断言提供稳定基准。
    private static final long OWNER_ID = 9_810_000_000_000_001L;
    // 定义OTHER会话所有者标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long OTHER_OWNER_ID = 9_810_000_000_000_002L;
    // 定义运营人员标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long OPERATOR_ID = 9_810_000_000_000_003L;
    // 定义分类标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CATEGORY_ID = 9_810_000_000_000_010L;
    // 定义属性标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long ATTRIBUTE_ID = 9_810_000_000_000_011L;
    // 定义商品标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long PRODUCT_ID = 9_810_000_000_000_020L;
    // 定义OFFSALE商品标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long OFF_SALE_PRODUCT_ID = 9_810_000_000_000_021L;
    // 定义SKU有效标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long SKU_VALID_ID = 9_810_000_000_000_030L;
    // 定义SKUDISABLED标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long SKU_DISABLED_ID = 9_810_000_000_000_031L;
    // 定义SKUOUTOFSTOCK标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long SKU_OUT_OF_STOCK_ID = 9_810_000_000_000_032L;
    // 定义SKULIMITED标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long SKU_LIMITED_ID = 9_810_000_000_000_033L;
    // 定义SKUOFFSALE标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long SKU_OFF_SALE_ID = 9_810_000_000_000_034L;
    // 定义FILE标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long FILE_ID = 9_810_000_000_000_040L;
    // 定义媒体标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long MEDIA_ID = 9_810_000_000_000_041L;
    // 定义仓库标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long WAREHOUSE_ID = 9_810_000_000_000_050L;
    // 定义购物车标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CART_ID = 9_810_000_000_000_060L;
    // 定义地址标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long ADDRESS_ID = 9_810_000_000_000_070L;
    // 定义OTHER地址标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long OTHER_ADDRESS_ID = 9_810_000_000_000_071L;
    // 定义知识知识源标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long KNOWLEDGE_SOURCE_ID = 9_810_000_000_000_080L;
    // 定义顾客角色标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long CUSTOMER_ROLE_ID = 1L;
    // 定义商品运营人员角色标识场景常量，为后续业务输入与断言提供稳定基准。
    private static final long PRODUCT_OPERATOR_ROLE_ID = 3L;
    // 定义ENCRYPTION配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 定义HMAC配置键场景常量，为后续业务输入与断言提供稳定基准。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    // 定义MINIO测试存储桶场景常量，为后续业务输入与断言提供稳定基准。
    private static final String MINIO_BUCKET = "checkout-outage-it";
    // 定义MINIO访问场景常量，为后续业务输入与断言提供稳定基准。
    private static final String MINIO_ACCESS = "checkout-test-access";
    // 定义MINIO密钥场景常量，为后续业务输入与断言提供稳定基准。
    private static final String MINIO_SECRET = "checkout-test-secret";
    // 定义MODELSAVAILABLE场景常量，为后续业务输入与断言提供稳定基准。
    private static final java.util.concurrent.atomic.AtomicBoolean MODELS_AVAILABLE =
            // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
            new java.util.concurrent.atomic.AtomicBoolean();
    // 定义模拟模型 HTTP 服务服务商调用计数场景常量，为后续业务输入与断言提供稳定基准。
    private static final java.util.concurrent.atomic.AtomicInteger MODEL_CALLS =
            // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
            new java.util.concurrent.atomic.AtomicInteger();
    // 保存models，供后续步骤读取、传递或核对本次业务结果。
    private static HttpServer models;

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_checkout_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.2.14-alpine"))
            .withExposedPorts(6379);

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    private static final GenericContainer<?> MINIO = new GenericContainer<>(
            DockerImageName.parse("minio/minio:RELEASE.2025-09-07T16-13-09Z"))
            .withEnv("MINIO_ROOT_USER", MINIO_ACCESS)
            .withEnv("MINIO_ROOT_PASSWORD", MINIO_SECRET)
            .withCommand("server", "/data")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000).forStatusCode(200));

    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 定义隔离的真实测试依赖容器，为持久化和故障场景提供运行环境。
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    // 执行场景前准备共享容器连接或本地模拟服务。
    @BeforeAll
    // 准备测试存储桶和合成模型路由，使上传与故障恢复使用隔离依赖。
    static void createMinioBucket() throws Exception {
        // 在隔离对象存储中创建测试存储桶，供后续上传、下载与清理使用。
        minioClient().makeBucket(MakeBucketArgs.builder().bucket(MINIO_BUCKET).build());
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        models = HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        models.createContext("/v1/", exchange -> {
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            MODEL_CALLS.incrementAndGet();
            // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
            exchange.getRequestBody().readAllBytes();
            // 调用场景业务接口并保存结果供后续验证。
            boolean available = MODELS_AVAILABLE.get();
            // 保存协议载荷，供后续步骤读取、传递或核对本次业务结果。
            String payload = !available ? "private-synthetic-provider-error" :
                    exchange.getRequestURI().getPath().endsWith("/embeddings")
                            ? "{\"data\":[{\"index\":0,\"embedding\":[0.9,0.1]}]}"
                            : "{\"choices\":[{\"message\":{\"content\":\"Synthetic recovery\"},\"finish_reason\":\"stop\"}]}";
            // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            // 发送模拟响应状态与长度；流式响应允许后续分段写出字节。
            exchange.sendResponseHeaders(available ? 200 : 503, bytes.length);
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try (var output = exchange.getResponseBody()) {
                // 写出合成 HTTP 响应字节，验证真实客户端的读取和流式解析。
                output.write(bytes);
            }
            // 关闭当前测试资源，确保连接、响应流或子进程输出不被泄漏。
            exchange.close();
        });
        // 启动本地合成服务商，让生产 HTTP 客户端访问可控响应。
        models.start();
    }

    // 全部场景结束后统一释放共享线程、连接或模拟服务。
    @AfterAll
    // 停止合成模型 HTTP 服务，释放测试创建的本地资源。
    static void stopSyntheticModels() {
        // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
        if (models != null) models.stop(0);
    }

    // 构造指向测试 MinIO 的客户端，使用合成存储账号访问隔离存储桶。
    private static MinioClient minioClient() {
        // 返回MinioClientHTTP 请求构造器，供调用方继续业务验证。
        return MinioClient.builder()
                .endpoint("http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000))
                .credentials(MINIO_ACCESS, MINIO_SECRET).build();
    }

    // 声明动态属性入口，将容器映射端口和测试用配置注入 Spring。
    @DynamicPropertySource
    // 将容器实际端口、模拟模型地址及测试配置注入应用上下文。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 将数据源指向当前 MySQL 容器。
        registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl()
                + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                + "connectTimeout=2000&socketTimeout=2000");
        // 绑定合成容器数据库账号。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 绑定合成容器数据库账号。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 使用测试 Redis 的认证配置。
        registry.add("spring.data.redis.password", () -> "");
        // 注册 smart-mall.security.secrets.pii-encryption-key 的测试值。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 注册 smart-mall.security.secrets.pii-hmac-key 的测试值。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 使用合成 JWT 签名或验签密钥。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 注册 smart-mall.security.cors.allowed-origins[0] 的测试值。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 注册 smart-mall.trade.checkout-preview.ttl 的测试值；注册 5m 的测试值。
        registry.add("smart-mall.trade.checkout-preview.ttl", () -> "5m");
        // 注册 management.health.elasticsearch.enabled 的测试值；注册 false 的测试值。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 注册 spring.data.redis.repositories.enabled 的测试值；注册 false 的测试值。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 注册 springdoc.api-docs.enabled 的测试值；注册 false 的测试值。
        registry.add("springdoc.api-docs.enabled", () -> "false");
        // 绑定本场景对象存储配置；注册 true 的测试值。
        registry.add("smart-mall.infrastructure.minio.enabled", () -> "true");
        // 绑定本场景对象存储配置。
        registry.add("smart-mall.infrastructure.minio.endpoint", () ->
                "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(9000));
        // 绑定本场景对象存储配置。
        registry.add("smart-mall.infrastructure.minio.access-key", () -> MINIO_ACCESS);
        // 绑定本场景对象存储配置。
        registry.add("smart-mall.infrastructure.minio.secret-key", () -> MINIO_SECRET);
        // 绑定本场景对象存储配置。
        registry.add("smart-mall.infrastructure.minio.bucket", () -> MINIO_BUCKET);
        // 连接本场景 ES 容器。
        registry.add("spring.elasticsearch.uris", () -> "http://" + ES.getHost() + ":" + ES.getMappedPort(9200));
        // 注册 spring.elasticsearch.socket-timeout 的测试值；注册 1s 的测试值。
        registry.add("spring.elasticsearch.socket-timeout", () -> "1s");
        // 注册 smart-mall.deployment.elasticsearch-index-prefix 的测试值；注册 checkout-outage-it 的测试值。
        registry.add("smart-mall.deployment.elasticsearch-index-prefix", () -> "checkout-outage-it");
        // 注册 smart-mall.search.product.embedding-dimensions 的测试值。
        registry.add("smart-mall.search.product.embedding-dimensions", () -> 2);
        // 注册 smart-mall.search.public-api.hybrid-enabled 的测试值。
        registry.add("smart-mall.search.public-api.hybrid-enabled", () -> true);
        // 将数据源指向当前 MySQL 容器。
        registry.add("smart-mall.embedding.base-url", () -> "http://127.0.0.1:" + models.getAddress().getPort() + "/v1");
        // 注册 smart-mall.embedding.api-key 的测试值；注册 synthetic-placeholder 的测试值。
        registry.add("smart-mall.embedding.api-key", () -> "synthetic-placeholder");
        // 注册 smart-mall.embedding.dimensions 的测试值。
        registry.add("smart-mall.embedding.dimensions", () -> 2);
        // 注册 smart-mall.embedding.max-retries 的测试值。
        registry.add("smart-mall.embedding.max-retries", () -> 0);
        // 将数据源指向当前 MySQL 容器。
        registry.add("smart-mall.chat.base-url", () -> "http://127.0.0.1:" + models.getAddress().getPort() + "/v1");
        // 注册 smart-mall.chat.api-key 的测试值；注册 synthetic-placeholder 的测试值。
        registry.add("smart-mall.chat.api-key", () -> "synthetic-placeholder");
        // 注册 smart-mall.chat.model-name 的测试值；注册 synthetic-chat 的测试值。
        registry.add("smart-mall.chat.model-name", () -> "synthetic-chat");
        // 注册 smart-mall.chat.max-retries 的测试值。
        registry.add("smart-mall.chat.max-retries", () -> 0);
    }

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存模拟Mvc，供后续步骤读取、传递或核对本次业务结果。
    private MockMvc mockMvc;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 读取数据库并保存数据库访问器，供后续核对实际持久化结果。
    private JdbcTemplate jdbcTemplate;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存Redis 访问器Template，供后续步骤读取、传递或核对本次业务结果。
    private StringRedisTemplate redisTemplate;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    private ObjectMapper objectMapper;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存结算预览服务，供后续步骤读取、传递或核对本次业务结果。
    private CheckoutPreviewService checkoutPreviewService;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存结算预览Store，供后续步骤读取、传递或核对本次业务结果。
    private CheckoutPreviewStore checkoutPreviewStore;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存sensitiveTextProtector，供后续步骤读取、传递或核对本次业务结果。
    private SensitiveTextProtector sensitiveTextProtector;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存知识Leases，供后续步骤读取、传递或核对本次业务结果。
    private KnowledgeIndexJobWorkerService knowledgeLeases;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存知识Parser，供后续步骤读取、传递或核对本次业务结果。
    private KnowledgeParseWorkerService knowledgeParser;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存知识Completion，供后续步骤读取、传递或核对本次业务结果。
    private KnowledgeIndexJobCompletionService knowledgeCompletion;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存知识Stages，供后续步骤读取、传递或核对本次业务结果。
    private KnowledgeIndexJobStageService knowledgeStages;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存商品Indexes，供后续步骤读取、传递或核对本次业务结果。
    private ProductSearchIndexProvisioner productIndexes;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存商品索引Writer，供后续步骤读取、传递或核对本次业务结果。
    private ElasticsearchProductIndexStore productIndexWriter;

    // 注入  应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired
    // 保存聊天客户端Client，供后续步骤读取、传递或核对本次业务结果。
    private ChatClient chatClient;

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(96)
    // 验证模型故障时混合搜索降级但不阻塞下单，服务恢复后模型调用重新成功。
    void modelOutageDegradesHybridSearchWithoutBlockingOrdersAndModelsRecover() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seedSearchIndex();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODELS_AVAILABLE.set(false);
        // 调用场景业务接口并保存结果供后续验证。
        int beforeCalls = MODEL_CALLS.get();
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "hybrid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.degraded").value(true))
                .andExpect(jsonPath("$.data.degradationReason").value("EMBEDDING_UNAVAILABLE"));
        // 创建聊天客户端请求，保存本步骤需要的状态或隔离测试对象。
        var chatRequest = new ChatClient.ChatRequest(
                List.of(new ChatClient.Message("user", "Synthetic outage query")), 64, 0);
        // 断言该操作被拒绝或失败并抛出 ChatProviderUnavailableException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> chatClient.complete(chatRequest))
                .isInstanceOf(ChatProviderUnavailableException.class)
                .hasMessageNotContaining("private-synthetic-provider-error");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(MODEL_CALLS.get()).isEqualTo(beforeCalls + 2);
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertOrderCreationIsIdempotent(createPreviewToken(), "checkout-during-model-outage");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(MODEL_CALLS.get()).as("Trading APIs never call either model provider")
                .isEqualTo(beforeCalls + 2);

        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODELS_AVAILABLE.set(true);
        // 核对聊天客户端Client与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(chatClient.complete(chatRequest).text()).isEqualTo("Synthetic recovery");
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "hybrid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.degraded").value(false))
                .andExpect(jsonPath("$.data.mode").value("HYBRID"));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(97)
    // 验证 ES 故障时搜索拒绝提供不可靠结果，而商品与订单接口继续工作并可恢复搜索。
    void searchFailsClosedDuringEsOutageWhileProductAndOrderApisContinueAndSearchRecovers() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seedSearchIndex();
        // 保存商品标识，供后续步骤读取、传递或核对本次业务结果。
        String productId = Long.toString(PRODUCT_ID);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertSearchFindsFixture();
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存测试容器控制客户端，供后续步骤读取、传递或核对本次业务结果。
        var docker = DockerClientFactory.instance().client();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "bm25"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "5"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value("搜索暂不可用，请稍后重试或通过分类浏览商品。"));
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(get("/api/v1/products/{id}", PRODUCT_ID))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(productId));
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertOrderCreationIsIdempotent(createPreviewToken(), "checkout-during-es-outage");
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            docker.unpauseContainerCmd(ES.getContainerId()).exec();
        }
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertSearchFindsFixture();
    }

    // 写入Search索引测试夹具，固定业务关联与初始状态。
    private void seedSearchIndex() {
        // 保存索引契约，供后续步骤读取、传递或核对本次业务结果。
        var contract = productIndexes.provision();
        // 保存商品标识，供后续步骤读取、传递或核对本次业务结果。
        String productId = Long.toString(PRODUCT_ID);
        // 保存sku标识，供后续步骤读取、传递或核对本次业务结果。
        String skuId = Long.toString(SKU_VALID_ID);
        // 写入具有合成向量和明确 SKU 属性的真实索引文档，供召回与硬过滤测试。
        productIndexWriter.upsert(contract, new ProductIndexDocument(productId, "CHECKOUT_VALID_PRODUCT",
                "Checkout product", "", List.of(), "Synthetic outage fixture", null, "",
                Long.toString(CATEGORY_ID), List.of(Long.toString(CATEGORY_ID)), List.of(),
                List.of(new ProductIndexDocument.SkuSummary(skuId, "CHECKOUT_VALID_SKU",
                        // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                        new BigDecimal("89.90"), Map.of())),
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new BigDecimal("89.90"), new BigDecimal("89.90"), true, "ON_SALE", 1,
                LocalDateTime.of(2026, 10, 21, 0, 0), List.of(0.9, 0.1)));
        // 为测试搜索索引设置读取别名，使真实检索查询当前准备的文档。
        productIndexes.switchReadAlias(null);
    }

    // 核对SearchFindsFixture，把接口表现与数据库或事件流中的实际事实相互验证。
    private void assertSearchFindsFixture() throws Exception {
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/search/products").param("q", "Checkout").param("mode", "bm25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(PRODUCT_ID)))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.degraded").value(false));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(98)
    // 验证 MinIO 读取故障安排受限次数的知识解析重试，恢复后可继续分块。
    void minioReadOutageSchedulesBoundedKnowledgeRetryAndParsingRecovers() throws Exception {
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source (id, source_code, source_type, title, status, created_by)
                VALUES (?, 'CHECKOUT_MINIO_OUTAGE', 'MANUAL', 'Synthetic knowledge', 'ENABLED', ?)
                """, KNOWLEDGE_SOURCE_ID, OPERATOR_ID);
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        var response = mockMvc.perform(multipart("/api/v1/admin/knowledge/sources/{id}/versions", KNOWLEDGE_SOURCE_ID)
                        .file(new MockMultipartFile("file", "outage.txt", "text/plain",
                                "Synthetic knowledge for storage outage recovery.".getBytes(StandardCharsets.UTF_8)))
                        .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                                .authorities(new SimpleGrantedAuthority("knowledge:manage"))))
                .andExpect(status().isAccepted()).andReturn();
        // 保存received，供后续步骤读取、传递或核对本次业务结果。
        var received = objectMapper.readTree(response.getResponse().getContentAsByteArray()).path("data");
        // 保存索引任务标识，供后续步骤读取、传递或核对本次业务结果。
        long jobId = Long.parseLong(received.path("jobId").asText());
        // 保存知识版本标识，供后续步骤读取、传递或核对本次业务结果。
        long versionId = Long.parseLong(received.path("versionId").asText());
        // 调用场景业务接口并保存结果供后续验证。
        var claim = knowledgeLeases.claim("minio-outage-owner", 100).stream()
                .filter(value -> value.id() == jobId).findFirst().orElseThrow();
        // 保存向量客户端，供后续步骤读取、传递或核对本次业务结果。
        var embeddings = org.mockito.Mockito.mock(KnowledgeEmbeddingWorkerService.class);
        // 保存alias，供后续步骤读取、传递或核对本次业务结果。
        var alias = org.mockito.Mockito.mock(KnowledgeIndexReadAliasPort.class);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var heartbeat = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        // 保存测试容器控制客户端，供后续步骤读取、传递或核对本次业务结果。
        var docker = DockerClientFactory.instance().client();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 创建测试执行器，保存本步骤需要的状态或隔离测试对象。
            var executor = new KnowledgeIndexJobExecutor(knowledgeLeases, knowledgeParser, embeddings,
                    knowledgeStages, knowledgeCompletion, alias, heartbeat,
                    // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                    new KnowledgeIndexWorkerProperties(), java.time.Clock.systemUTC());
            // 驱动真实任务执行器处理已领取工作，随后核对持久化状态与副作用。
            executor.execute(claim, "minio-outage-owner");
            // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbcTemplate.queryForMap(
                    "SELECT status, retry_count, lease_owner, error_code FROM ops_index_job WHERE id = ?", jobId))
                    .containsEntry("status", "RETRY_WAIT").containsEntry("retry_count", 1)
                    .containsEntry("lease_owner", null)
                    .containsEntry("error_code", "KNOWLEDGE_DEPENDENCY_UNAVAILABLE");
            // 断言数据库事实：读取知识版本的实际状态，核对生命周期转换和失败回滚。
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId))
                    .isEqualTo("FAILED");
            // 断言目标依赖从未被调用，验证拒绝路径在不允许的外部或仓储操作之前终止。
            org.mockito.Mockito.verifyNoInteractions(embeddings, alias);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();
            // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
            heartbeat.shutdownNow();
        }
        // 核对知识Leases的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(knowledgeLeases.claim("early-owner", 100)).noneMatch(value -> value.id() == jobId);
        // 直接改变索引任务的测试状态，构造并发修改、过期或业务前提变化。
        jdbcTemplate.update("UPDATE ops_index_job SET next_retry_at = DATE_SUB(UTC_TIMESTAMP(3), INTERVAL 1 SECOND) WHERE id = ?", jobId);
        // 调用场景业务接口并保存结果供后续验证。
        var retry = knowledgeLeases.claim("recovered-owner", 100).stream()
                .filter(value -> value.id() == jobId).findFirst().orElseThrow();
        // 核对重试与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(retry.retryCount()).isEqualTo(1);
        // 核对知识Parser与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(knowledgeParser.process(retry, "recovered-owner").versionStatus()).isEqualTo("INDEXING");
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT stage FROM ops_index_job WHERE id = ?", String.class, jobId)).isEqualTo("SPLIT");
        // 断言数据库事实：读取知识版本的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, versionId)).isEqualTo("INDEXING");
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(99)
    // 验证对象存储故障使上传留下安全失败状态，同时下单不受阻，恢复后上传成功。
    void minioOutageLeavesUploadFailedWhileOrdersContinueAndUploadsRecover() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存测试容器控制客户端，供后续步骤读取、传递或核对本次业务结果。
        var docker = DockerClientFactory.instance().client();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                            .file(new MockMultipartFile("file", "outage.png", "image/png",
                                    // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                                    new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
                            .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                                    .authorities(new SimpleGrantedAuthority("catalog:manage"))))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"))
                    .andExpect(jsonPath("$.message").value("File storage is temporarily unavailable."));
            // 断言数据库事实：读取私有文件元数据的实际状态，核对生命周期转换和失败回滚。
            assertThat(jdbcTemplate.queryForList(
                    "SELECT status FROM sys_file_object WHERE created_by = ?", String.class, OPERATOR_ID))
                    .containsExactly("FAILED");
            // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
            String previewToken = createPreviewToken();
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertOrderCreationIsIdempotent(previewToken, "checkout-during-minio-outage");
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();
            // 保存轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            // 保存故障恢复后的结果，供后续步骤读取、传递或核对本次业务结果。
            boolean recovered = false;
            // 在截止时间内重复检查异步结果或依赖恢复，超时后由断言明确失败。
            while (System.nanoTime() < deadline) {
                // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
                try {
                    // 构造指向测试 MinIO 的客户端，使用合成存储账号访问隔离存储桶。
                    recovered = minioClient().bucketExists(BucketExistsArgs.builder().bucket(MINIO_BUCKET).build());
                    // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                    if (recovered) break;
                // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
                } catch (Exception unavailable) {
                    // Pausing preserves the process, data and mapped port during the outage.
                }
                // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                Thread.sleep(100L);
            }
            // 核对故障恢复后的结果的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(recovered).as("MinIO recovers with the original bucket").isTrue();
        }
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(multipart("/api/v1/admin/files/product-media")
                        .file(new MockMultipartFile("file", "recovered.png", "image/png",
                                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                                new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
                        .with(jwt().jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                                .authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        // 断言数据库事实：读取私有文件元数据的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbcTemplate.queryForList(
                "SELECT status FROM sys_file_object WHERE created_by = ?", String.class, OPERATOR_ID))
                .containsExactlyInAnyOrder("FAILED", "ACTIVE");
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(100)
    // 验证 Redis 不可用时结算预览安全拒绝且不创建订单。
    void checkoutPreviewApiFailsClosedWhenRedisIsUnavailableWithoutCreatingOrder() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        DockerClientFactory.instance().client().pauseContainerCmd(REDIS.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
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
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(post("/api/v1/orders")
                            .with(customer(OWNER_ID))
                            .header("Idempotency-Key", "checkout-redis-outage-retry")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(orderRequest(previewToken, ADDRESS_ID, null)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            DockerClientFactory.instance().client().unpauseContainerCmd(REDIS.getContainerId()).exec();
            // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
            ((org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory)
                    // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
                    redisTemplate.getConnectionFactory()).resetConnection();
            // 有界轮询 Redis，确认容器恢复后缓存读写重新可用。
            awaitRedisRecovery();
        }
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertNoPartialOrder();
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertOrderCreationIsIdempotent(previewToken, "checkout-redis-outage-retry");
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(100)
    // 验证数据库故障阻止提交订单，恢复后同一业务输入能够重试成功。
    void orderSubmissionFailsClosedDuringMysqlOutageAndCanBeRetriedAfterRecovery() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        DockerClientFactory.instance().client().pauseContainerCmd(MYSQL.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
            mockMvc.perform(post("/api/v1/orders")
                            .with(customer(OWNER_ID))
                            .header("Idempotency-Key", "checkout-mysql-outage-no-partial")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(orderRequest(previewToken, ADDRESS_ID, null)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.code").value("ERR-009"));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            DockerClientFactory.instance().client().unpauseContainerCmd(MYSQL.getContainerId()).exec();
            // 有界轮询数据库连接，确认故障解除后可继续执行订单场景。
            awaitMysqlRecovery();
        }

        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertNoPartialOrder();
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertOrderCreationIsIdempotent(previewToken, "checkout-mysql-outage-no-partial");
    }

    // 核对订单、明细、库存预留与流水，确认失败后没有部分提交。
    private void assertNoPartialOrder() {
        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID)).isZero();
        // 断言数据库事实：查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU_VALID_ID))
                .isZero();
        // 断言数据库事实：统计订单明细的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order_item", Integer.class)).isZero();
        // 断言数据库事实：统计库存流水的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_inventory_log WHERE sku_id = ?", Integer.class, SKU_VALID_ID))
                .isZero();
        // 断言数据库事实：统计ops_outbox_event的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'", Integer.class))
                .isZero();
    }

    // 重复提交同一预览令牌和幂等键，验证只生成一份订单及库存预留。
    private void assertOrderCreationIsIdempotent(String previewToken, String key) throws Exception {
        // 保存HTTP 请求，供后续步骤读取、传递或核对本次业务结果。
        String request = orderRequest(previewToken, ADDRESS_ID, null);
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        String orderId = objectMapper.readTree(mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray())
                .path("data").path("id").asText();
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId));
        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID)).isEqualTo(1);
        // 断言数据库事实：查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU_VALID_ID))
                .isEqualTo(1);
    }

    // 每个测试前准备夹具和认证状态，隔离不同场景。
    @BeforeEach
    // 重建本场景夹具和缓存，隔离前一次测试产生的状态。
    void resetState() {
        // 清理测试涉及的缓存键，使下一场景从独立状态开始。
        clearCaches();
        // 按表依赖关系清理本测试的合成业务数据，避免场景之间相互污染。
        deleteTestData();
        // 创建合成测试用户并关联角色，供结算身份验证使用。
        createUser(OWNER_ID, "checkout_owner", CUSTOMER_ROLE_ID);
        // 创建合成测试用户并关联角色，供结算身份验证使用。
        createUser(OTHER_OWNER_ID, "checkout_other", CUSTOMER_ROLE_ID);
        // 创建合成测试用户并关联角色，供结算身份验证使用。
        createUser(OPERATOR_ID, "checkout_operator", PRODUCT_OPERATOR_ROLE_ID);
        // 插入商品、SKU 和库存夹具，覆盖可售、禁用、缺货及限购情形。
        insertCatalogFixtures();
        // 写入指定用户的收货地址，供所有权及下单快照验证。
        insertAddress(ADDRESS_ID, OWNER_ID, true);
        // 写入指定用户的收货地址，供所有权及下单快照验证。
        insertAddress(OTHER_ADDRESS_ID, OTHER_OWNER_ID, true);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(1)
    // 验证结算预览同时要求登录身份和创建订单权限。
    void checkoutPreviewRequiresAuthenticationAndOrderCreateAuthority() throws Exception {
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(operator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(2)
    // 验证可结算的预览返回令牌，并把用户、地址、商品和金额快照存入 Redis。
    void createsReadyPreviewWithTokenAndStoresSnapshotInRedis() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 2, true);

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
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

        // 保存业务数据节点，供后续步骤读取、传递或核对本次业务结果。
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
        // 保存访问令牌，供后续步骤读取、传递或核对本次业务结果。
        String token = data.path("previewToken").asText();
        // 保存快照，供后续步骤读取、传递或核对本次业务结果。
        CheckoutPreviewSnapshot snapshot = checkoutPreviewService.requireValid(OWNER_ID, token);
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot.userId()).isEqualTo(OWNER_ID);
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot.addressId()).isEqualTo(ADDRESS_ID);
        // 核对快照的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(snapshot.items()).hasSize(1);
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot.payAmount().toPlainString()).isEqualTo("179.80");
        // 核对调用结果的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("smart-mall:checkout-preview", "receiver_cipher");
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        Set<String> previewKeys = redisTemplate.keys("smart-mall:checkout-preview:v1:*");
        // 核对预览Keys的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(previewKeys).hasSize(1);
        // 保存预览键，供后续步骤读取、传递或核对本次业务结果。
        String previewKey = previewKeys.iterator().next();
        // 核对预览键的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(previewKey).doesNotContain(token);
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redisTemplate.getExpire(previewKey, TimeUnit.SECONDS))
                .isBetween(1L, Duration.ofMinutes(5).toSeconds());
        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?",
                Integer.class,
                OWNER_ID)).isZero();
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(3)
    // 验证缺少地址、无选中商品或未知字段时拒绝结算预览。
    void rejectsMissingAddressEmptySelectionAndUnknownFields() throws Exception {
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(9_899_999_999_999_999L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(OTHER_ADDRESS_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":\"" + ADDRESS_ID + "\",\"payAmount\":\"1.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-002"));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(4)
    // 验证失效 SKU、缺货、限购或下架明细导致不可结算，且不签发令牌。
    void returnsNotReadyWhenSelectedLinesAreInvalidAndDoesNotIssueToken() throws Exception {
        // 批量准备选中的购物车明细，用于多 SKU 预览与库存校验。
        insertSelectedCartLines(List.of(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_DISABLED_ID, 1),
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_OUT_OF_STOCK_ID, 1),
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_LIMITED_ID, 6),
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_OFF_SALE_ID, 1)));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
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

        // 断言Redis 访问器Template为空，确认无匹配数据或不应暴露业务结果。
        assertThat(redisTemplate.keys("smart-mall:checkout-preview:v1:*")).isNullOrEmpty();
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(5)
    // 验证结算令牌只能由所属用户使用，空令牌与过期令牌均被拒绝。
    void requireValidRejectsForeignBlankOrExpiredTokens() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andReturn();
        // 保存访问令牌，供后续步骤读取、传递或核对本次业务结果。
        String token = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("previewToken").asText();

        // 核对结算预览服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(checkoutPreviewService.requireValid(OWNER_ID, token).addressId())
                .isEqualTo(ADDRESS_ID);

        // 保存快照，供后续步骤读取、传递或核对本次业务结果。
        CheckoutPreviewSnapshot snapshot = checkoutPreviewService.requireValid(OWNER_ID, token);
        // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
        checkoutPreviewStore.save("short-lived-preview", snapshot, Duration.ofMillis(1));
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        Thread.sleep(50L);

        // 断言该操作被拒绝或失败，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(OTHER_OWNER_ID, token))
                .hasMessageContaining("Checkout preview");
        // 断言该操作被拒绝或失败，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(OWNER_ID, " "))
                .hasMessageContaining("Checkout preview");
        // 断言该操作被拒绝或失败，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> checkoutPreviewService.requireValid(
                                OWNER_ID, "short-lived-preview"))
                .hasMessageContaining("Checkout preview");
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(6)
    // 验证下单消费预览后，相同幂等请求仍能回放原订单而不重复创建。
    void createsOrderAndReplaysSameIdempotentRequestAfterPreviewIsConsumed() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 2, true);
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        MvcResult first = mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "deliver after 6pm")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        // 保存订单编号，供后续步骤读取、传递或核对本次业务结果。
        String orderNo = objectMapper.readTree(first.getResponse().getContentAsByteArray())
                .path("data").path("orderNo").asText();
        // 直接改变sys_user_address的测试状态，构造并发修改、过期或业务前提变化。
        jdbcTemplate.update("UPDATE sys_user_address SET detail_cipher = ? WHERE id = ?",
                // 按地址字段用途加密合成个人信息，保持夹具与生产隐私存储格式一致。
                sensitiveTextProtector.protect(
                        // 按地址字段用途加密合成个人信息，保持夹具与生产隐私存储格式一致。
                        SensitiveTextPurpose.ADDRESS_DETAIL, "Changed after order"), ADDRESS_ID);

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "deliver after 6pm")))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.data.orderNo").value(orderNo))
                .andExpect(jsonPath("$.data.addressSnapshot.detail").value("No. 1 Checkout Road"));

        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isEqualTo(1);
        // 断言数据库事实：查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_VALID_ID)).isEqualTo(2);
        // 断言数据库事实：统计ops_outbox_event的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM ops_outbox_event
                WHERE aggregate_type = 'ORDER' AND event_type = 'ORDER_CREATED'
                """, Integer.class)).isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(7)
    // 验证同一幂等键绑定原始请求摘要，变更请求内容后不能复用。
    void rejectsReuseOfIdempotencyKeyWithDifferentRequestHash() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 保存HTTP 请求，供后续步骤读取、传递或核对本次业务结果。
        String request = orderRequest(previewToken, ADDRESS_ID, "first remark");

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated());

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-replay-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "different remark")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isEqualTo(1);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(8)
    // 验证下单重新检查库存，任一 SKU 不可用就回滚整单库存预留。
    void rechecksStockAndRollsBackAllReservationsWhenOneSkuBecomesUnavailable() throws Exception {
        // 批量准备选中的购物车明细，用于多 SKU 预览与库存校验。
        insertSelectedCartLines(List.of(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_VALID_ID, 2),
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_LIMITED_ID, 2)));
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 直接改变仓库库存的测试状态，构造并发修改、过期或业务前提变化。
        jdbcTemplate.update("UPDATE mall_inventory SET on_hand_qty = 1 WHERE sku_id = ?", SKU_LIMITED_ID);

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-stock-rollback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isZero();
        // 断言数据库事实：查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_VALID_ID)).isZero();
        // 断言数据库事实：查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class,
                SKU_LIMITED_ID)).isZero();
        // 断言数据库事实：统计ops_outbox_event的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'",
                Integer.class)).isZero();
    }

    // 声明需要执行的业务验证场景。
    @ParameterizedTest
    // 为同一业务约束提供多组输入，逐项覆盖边界情形。
    @ValueSource(strings = {"price", "sku-disabled", "sku-deleted", "product-off-sale", "category-disabled", "binding"})
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(9)
    // 在预览后改变 SKU 事实，验证下单拒绝且不会留下部分订单。
    void rejectsChangedSkuFactsWithoutPartialOrder(String change) throws Exception {
        // 批量准备选中的购物车明细，用于多 SKU 预览与库存校验。
        insertSelectedCartLines(List.of(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CartItemFixture(SKU_VALID_ID, 1), new CartItemFixture(SKU_LIMITED_ID, 1)));
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
        switch (change) {
            // 直接改变SKU的测试状态，构造并发修改、过期或业务前提变化。
            case "price" -> jdbcTemplate.update("UPDATE mall_sku SET sale_price = sale_price + 1 WHERE id = ?", SKU_LIMITED_ID);
            // 直接改变SKU的测试状态，构造并发修改、过期或业务前提变化。
            case "sku-disabled" -> jdbcTemplate.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = ?", SKU_LIMITED_ID);
            // 直接改变SKU的测试状态，构造并发修改、过期或业务前提变化。
            case "sku-deleted" -> jdbcTemplate.update("UPDATE mall_sku SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = ?", SKU_LIMITED_ID);
            // 直接改变商品的测试状态，构造并发修改、过期或业务前提变化。
            case "product-off-sale" -> jdbcTemplate.update("UPDATE mall_product SET status = 'OFF_SALE' WHERE id = ?", PRODUCT_ID);
            // 直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
            case "category-disabled" -> jdbcTemplate.update("UPDATE mall_category SET status = 'DISABLED' WHERE id = ?", CATEGORY_ID);
            // 直接改变SKU的测试状态，构造并发修改、过期或业务前提变化。
            case "binding" -> jdbcTemplate.update("UPDATE mall_sku SET product_id = ? WHERE id = ?", OFF_SALE_PRODUCT_ID, SKU_LIMITED_ID);
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            default -> throw new IllegalArgumentException(change);
        }
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-changed-facts-" + change)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertNoPartialOrder();
        // 断言数据库事实：查询仓库库存的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reserved_qty FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU_LIMITED_ID)).isZero();
        // 断言数据库事实：统计购物车明细的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_cart_item WHERE cart_id = ?", Integer.class, CART_ID)).isEqualTo(2);
        // 核对结算预览Store的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(checkoutPreviewStore.find(previewToken)).isPresent();
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(9)
    // 验证预览后的地址变化阻止创建订单，避免使用过时地址快照。
    void rejectsAddressChangedAfterPreviewBeforeCreatingOrder() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 直接改变sys_user_address的测试状态，构造并发修改、过期或业务前提变化。
        jdbcTemplate.update("UPDATE sys_user_address SET detail_cipher = ? WHERE id = ?",
                "changed-after-preview".getBytes(StandardCharsets.UTF_8), ADDRESS_ID);

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-address-revision")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));
        // 断言数据库事实：统计订单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?", Integer.class, OWNER_ID))
                .isZero();
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(10)
    // 验证订单列表、详情及状态筛选始终限制为当前用户拥有的订单。
    void listsAndReadsOnlyOwnedOrdersWithStatusFiltering() throws Exception {
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders").with(customerCreateOnly(OWNER_ID)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 保存预览令牌，供后续步骤读取、传递或核对本次业务结果。
        String previewToken = createPreviewToken();
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        MvcResult created = mockMvc.perform(post("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .header("Idempotency-Key", "checkout-order-query-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderRequest(previewToken, ADDRESS_ID, "query order")))
                .andExpect(status().isCreated())
                .andReturn();
        // 保存订单标识，供后续步骤读取、传递或核对本次业务结果。
        String orderId = objectMapper.readTree(created.getResponse().getContentAsByteArray())
                .path("data").path("id").asText();

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(orderId))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.totalPages").value(1));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("status", "PAID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .with(customer(OWNER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId))
                .andExpect(jsonPath("$.data.addressSnapshot.detail").value("No. 1 Checkout Road"))
                .andExpect(jsonPath("$.data.timeline[0].status").value("PENDING_PAYMENT"));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId)
                        .with(customer(OTHER_OWNER_ID)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(get("/api/v1/orders")
                        .with(customer(OWNER_ID))
                        .param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Order(101)
    // 验证 Redis 无法保存结算快照时接口返回依赖不可用。
    void returnsServiceUnavailableWhenRedisCannotStorePreview() throws Exception {
        // 为用户写入指定 SKU、数量和选中状态的购物车明细。
        insertSelectedCartLine(SKU_VALID_ID, 1, true);
        // 停止本测试的 Redis 容器，构造结算快照无法保存的真实依赖故障。
        REDIS.stop();

        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ERR-009"));
    }

    // 调用结算预览并提取令牌，供订单提交绑定服务端快照。
    private String createPreviewToken() throws Exception {
        // 通过 MockMvc 进入真实过滤器与控制器链，提交本场景 HTTP 请求。
        MvcResult result = mockMvc.perform(post("/api/v1/checkout-previews")
                        .with(customer(OWNER_ID))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previewRequest(ADDRESS_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ready").value(true))
                .andReturn();
        // 返回对象存储键Mapper读取Tree，供调用方继续业务验证。
        return objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("previewToken").asText();
    }

    // 组装订单请求，把预览令牌和可选备注提交给创建订单接口。
    private String orderRequest(String previewToken, long addressId, String remark) throws Exception {
        // 创建请求或响应体，保存本步骤需要的状态或隔离测试对象。
        Map<String, String> body = new java.util.LinkedHashMap<>();
        // 调用场景业务接口并保存结果供后续验证。
        body.put("previewToken", previewToken);
        // 调用场景业务接口并保存结果供后续验证。
        body.put("addressId", Long.toUnsignedString(addressId));
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (remark != null) {
            // 调用场景业务接口并保存结果供后续验证。
            body.put("remark", remark);
        }
        // 返回对象存储键Mapper写入ValueAsString，供调用方继续业务验证。
        return objectMapper.writeValueAsString(body);
    }

    // 有界轮询 Redis，确认容器恢复后缓存读写重新可用。
    private void awaitRedisRecovery() throws InterruptedException {
        // 保存轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 保存最近一次依赖异常，供后续步骤读取、传递或核对本次业务结果。
        RuntimeException lastFailure = null;
        // 在截止时间内重复检查异步结果或依赖恢复，超时后由断言明确失败。
        while (System.nanoTime() < deadline) {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
                redisTemplate.getConnectionFactory().getConnection().ping();
                // 提前结束当前辅助步骤，避免重复初始化或继续处理已满足条件的场景。
                return;
            // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
            } catch (RuntimeException exception) {
                // 保留最近一次依赖异常，轮询超时后用它说明恢复失败原因。
                lastFailure = exception;
                // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                Thread.sleep(100L);
            }
        }
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        throw new AssertionError("Redis did not recover after the outage test", lastFailure);
    }

    // 有界轮询数据库连接，确认故障解除后可继续执行订单场景。
    private void awaitMysqlRecovery() throws InterruptedException {
        // 保存轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        // 保存最近一次依赖异常，供后续步骤读取、传递或核对本次业务结果。
        RuntimeException lastFailure = null;
        // 在截止时间内重复检查异步结果或依赖恢复，超时后由断言明确失败。
        while (System.nanoTime() < deadline) {
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 查询场景数据的实际数据，供接口结果或业务状态断言使用。
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                // 提前结束当前辅助步骤，避免重复初始化或继续处理已满足条件的场景。
                return;
            // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
            } catch (RuntimeException exception) {
                // 保留最近一次依赖异常，轮询超时后用它说明恢复失败原因。
                lastFailure = exception;
                // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                Thread.sleep(100L);
            }
        }
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        throw new AssertionError("MySQL did not recover after the outage test", lastFailure);
    }

    // 插入商品、SKU 和库存夹具，覆盖可售、禁用、缺货及限购情形。
    private void insertCatalogFixtures() {
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, category_code, name, level, path, status)
                VALUES (?, 'TEST_CHECKOUT_CATEGORY', 'Checkout category', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        // 插入属性定义夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, status)
                VALUES (?, 'TEST_CHECKOUT_COLOR', 'Color', 'TEXT', 'ENABLED')
                """, ATTRIBUTE_ID);
        // 插入商品夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES
                  (?, 'TEST-CHK-ON', ?, 'Checkout product', 'ON_SALE', ?, ?),
                  (?, 'TEST-CHK-OFF', ?, 'Off-sale checkout product', 'OFF_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID,
                OFF_SALE_PRODUCT_ID, CATEGORY_ID, OWNER_ID, OWNER_ID);
        // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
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
        // 插入mall_sku_spec夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_sku_spec (sku_id, attribute_id, value_text, sort_order)
                VALUES (?, ?, 'Black', 10), (?, ?, 'Gray', 10),
                       (?, ?, 'Red', 10), (?, ?, 'Blue', 10), (?, ?, 'White', 10)
                """, SKU_VALID_ID, ATTRIBUTE_ID,
                SKU_DISABLED_ID, ATTRIBUTE_ID,
                SKU_OUT_OF_STOCK_ID, ATTRIBUTE_ID,
                SKU_LIMITED_ID, ATTRIBUTE_ID,
                SKU_OFF_SALE_ID, ATTRIBUTE_ID);
        // 插入私有文件元数据夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, 'smart-mall-checkout-it', 'private/checkout/cover.jpg', 'cover.jpg',
                        'image/jpeg', 128, UNHEX(SHA2('checkout-cover', 256)),
                        'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, FILE_ID, OWNER_ID);
        // 插入mall_product_media夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES (?, ?, ?, 'IMAGE', 1, 10)
                """, MEDIA_ID, PRODUCT_ID, FILE_ID);
        // 插入仓库夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_CHK_WH', 'Checkout warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        // 插入仓库库存夹具，建立本场景需要的关联关系和初始状态。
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

    // 为用户写入指定 SKU、数量和选中状态的购物车明细。
    private void insertSelectedCartLine(long skuId, int quantity, boolean selected) {
        // 插入购物车夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        // 插入购物车明细夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected)
                VALUES (?, ?, ?, ?, ?)
                """, 9_810_000_000_000_090L, CART_ID, skuId, quantity, selected ? 1 : 0);
    }

    // 批量准备选中的购物车明细，用于多 SKU 预览与库存校验。
    private void insertSelectedCartLines(List<CartItemFixture> items) {
        // 插入购物车夹具，建立本场景需要的关联关系和初始状态。
        jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, CART_ID, OWNER_ID);
        // 保存item标识，供后续步骤读取、传递或核对本次业务结果。
        long itemId = 9_810_000_000_000_090L;
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (CartItemFixture item : items) {
            // 插入购物车明细夹具，建立本场景需要的关联关系和初始状态。
            jdbcTemplate.update("""
                    INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected)
                    VALUES (?, ?, ?, ?, 1)
                    """, itemId++, CART_ID, item.skuId(), item.quantity());
        }
    }

    // 写入指定用户的收货地址，供所有权及下单快照验证。
    private void insertAddress(long addressId, long userId, boolean isDefault) {
        // 保存receiverCipher，供后续步骤读取、传递或核对本次业务结果。
        byte[] receiverCipher = sensitiveTextProtector.protect(
                // 按地址字段用途加密合成个人信息，保持夹具与生产隐私存储格式一致。
                SensitiveTextPurpose.ADDRESS_RECEIVER, "Checkout User");
        // 保存phoneCipher，供后续步骤读取、传递或核对本次业务结果。
        byte[] phoneCipher = sensitiveTextProtector.protect(
                // 按地址字段用途加密合成个人信息，保持夹具与生产隐私存储格式一致。
                SensitiveTextPurpose.ADDRESS_PHONE, "13800138000");
        // 保存详情Cipher，供后续步骤读取、传递或核对本次业务结果。
        byte[] detailCipher = sensitiveTextProtector.protect(
                // 按地址字段用途加密合成个人信息，保持夹具与生产隐私存储格式一致。
                SensitiveTextPurpose.ADDRESS_DETAIL, "No. 1 Checkout Road");
        // 创建密码或内容摘要，保存本步骤需要的状态或隔离测试对象。
        byte[] hash = new byte[32];
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbcTemplate.update("""
                INSERT INTO sys_user_address
                  (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, is_default)
                VALUES (?, ?, ?, ?, ?, '110000', '110100', '110105', ?, ?)
                """, addressId, userId, receiverCipher, phoneCipher, hash,
                detailCipher, isDefault ? 1 : 0);
    }

    // 构造结算预览请求，指定本场景使用的收货地址。
    private String previewRequest(long addressId) {
        // 返回当前计算结果，供调用方继续业务验证。
        return "{\"addressId\":\"" + Long.toUnsignedString(addressId) + "\"}";
    }

    // 构造具备顾客角色与订单权限的 MVC 测试身份。
    private org.springframework.test.web.servlet.request.RequestPostProcessor customer(long userId) {
        // 返回jwt，供调用方继续业务验证。
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("order:create"),
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("order:read-own"));
    }

    // 提供运营用户的测试身份，供知识管理请求使用。
    private org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        // 返回jwt，供调用方继续业务验证。
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(OPERATOR_ID)))
                .authorities(
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("ROLE_PRODUCT_OPERATOR"),
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("catalog:manage"));
    }

    // 构造仅有订单创建权限的顾客身份，验证读取和创建权限的区别。
    private org.springframework.test.web.servlet.request.RequestPostProcessor customerCreateOnly(
            long userId) {
        // 返回jwt，供调用方继续业务验证。
        return jwt()
                .jwt(token -> token.subject(Long.toUnsignedString(userId)))
                .authorities(
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        // 声明测试身份拥有的角色或权限，验证接口所需的授权边界。
                        new SimpleGrantedAuthority("order:create"));
    }

    // 创建合成测试用户并关联角色，供结算身份验证使用。
    private void createUser(long userId, String username, long roleId) {
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    // 清理测试涉及的缓存键，使下一场景从独立状态开始。
    private void clearCaches() {
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        Set<String> rbac = redisTemplate.keys("smart-mall:rbac:*");
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (rbac != null && !rbac.isEmpty()) {
            // 移除本场景的 Redis 键，模拟缓存丢失或隔离下一次操作。
            redisTemplate.delete(rbac);
        }
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        Set<String> previews = redisTemplate.keys("smart-mall:checkout-preview:v1:*");
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if (previews != null && !previews.isEmpty()) {
            // 移除本场景的 Redis 键，模拟缓存丢失或隔离下一次操作。
            redisTemplate.delete(previews);
        }
    }

    // 按表依赖关系清理本测试的合成业务数据，避免场景之间相互污染。
    private void deleteTestData() {
        // 移除知识版本、索引任务的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM ops_index_job WHERE knowledge_version_id IN (SELECT id FROM ai_knowledge_version WHERE source_id = ?)", KNOWLEDGE_SOURCE_ID);
        // 移除知识版本的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM ai_knowledge_version WHERE source_id = ?", KNOWLEDGE_SOURCE_ID);
        // 移除知识源的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE id = ?", KNOWLEDGE_SOURCE_ID);
        // 查询订单的实际数据，供接口结果或业务状态断言使用。
        List<Long> orderIds = jdbcTemplate.queryForList(
                "SELECT id FROM mall_order WHERE user_id IN (?, ?)", Long.class,
                OWNER_ID, OTHER_OWNER_ID);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (long orderId : orderIds) {
            // 移除ops_outbox_event的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update(
                    "DELETE FROM ops_outbox_event WHERE aggregate_type = 'ORDER' AND aggregate_id = ?",
                    orderId);
            // 移除库存流水的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id = ?", orderId);
            // 移除mall_order_status_log的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id = ?", orderId);
            // 移除订单明细的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update("DELETE FROM mall_order_item WHERE order_id = ?", orderId);
            // 移除mall_order_address的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update("DELETE FROM mall_order_address WHERE order_id = ?", orderId);
            // 移除订单的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update("DELETE FROM mall_order WHERE id = ?", orderId);
        }
        // 移除购物车明细的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_cart_item WHERE cart_id = ?", CART_ID);
        // 移除购物车的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_cart WHERE user_id IN (?, ?)", OWNER_ID, OTHER_OWNER_ID);
        // 移除sys_user_address的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM sys_user_address WHERE id IN (?, ?)",
                ADDRESS_ID, OTHER_ADDRESS_ID);
        // 移除仓库库存的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE warehouse_id = ?", WAREHOUSE_ID);
        // 移除仓库的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        // 移除mall_product_media的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id = ?", MEDIA_ID);
        // 移除私有文件元数据的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id = ?", FILE_ID);
        // 移除私有文件元数据的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE created_by = ?", OPERATOR_ID);
        // 移除mall_sku_spec的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?)",
                SKU_VALID_ID, SKU_DISABLED_ID);
        // 移除mall_sku_spec的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id IN (?, ?, ?)",
                SKU_OUT_OF_STOCK_ID, SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        // 移除SKU的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?, ?, ?, ?)",
                SKU_VALID_ID, SKU_DISABLED_ID, SKU_OUT_OF_STOCK_ID,
                SKU_LIMITED_ID, SKU_OFF_SALE_ID);
        // 移除商品的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id IN (?, ?)",
                PRODUCT_ID, OFF_SALE_PRODUCT_ID);
        // 移除属性定义的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_attribute WHERE id = ?", ATTRIBUTE_ID);
        // 移除商品分类的测试数据，构造缺失对象或隔离下一场景。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        // 逐个准备参与者或角色关联，覆盖不同授权范围。
        for (long userId : List.of(OWNER_ID, OTHER_OWNER_ID, OPERATOR_ID)) {
            // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            // 移除测试用户的测试数据，构造缺失对象或隔离下一场景。
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    // 将测试用固定字节转换为 Base64，满足加密配置格式。
    private static String base64(String value) {
        // 返回Base64getEncoder，供调用方继续业务验证。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    private record CartItemFixture(long skuId, int quantity) {
    }
}
