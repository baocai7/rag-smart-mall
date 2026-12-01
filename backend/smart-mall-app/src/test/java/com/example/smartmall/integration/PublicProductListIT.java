// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 static org.hamcrest.Matchers.containsString，用于本场景的依赖装配。
import static org.hamcrest.Matchers.containsString;
// 引入 static org.hamcrest.Matchers.not，用于本场景的依赖装配。
import static org.hamcrest.Matchers.not;
// 确认输入校验失败前没有调用外部依赖。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch._types.Refresh;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Map;
// 引入 Java 金额的精确十进制表示工具。
import java.math.BigDecimal;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.LocalDateTime;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Base64;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeEach;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 Spring 真实 Bean 的故障注入支持。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.test.web.servlet.MockMvc;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.utility.DockerImageName;

// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest
// 启用 MockMvc，通过 Spring Servlet 过滤器与控制器链验证接口。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证公开商品查询和分页筛选的集成行为。
class PublicProductListIT {

    // 保存 ROOT_CATEGORY_ID 业务标识，供本类场景共享。
    private static final long ROOT_CATEGORY_ID = 9_740_001L;
    // 保存 CHILD_CATEGORY_ID 业务标识，供本类场景共享。
    private static final long CHILD_CATEGORY_ID = 9_740_002L;
    // 保存 OTHER_CATEGORY_ID 业务标识，供本类场景共享。
    private static final long OTHER_CATEGORY_ID = 9_740_003L;
    // 保存 DISABLED_CATEGORY_ID 业务标识，供本类场景共享。
    private static final long DISABLED_CATEGORY_ID = 9_740_004L;
    // 保存 BRAND_A_ID 业务标识，供本类场景共享。
    private static final long BRAND_A_ID = 9_740_005L;
    // 保存 BRAND_B_ID 业务标识，供本类场景共享。
    private static final long BRAND_B_ID = 9_740_006L;
    // 保存 OPERATOR_ID 业务标识，供本类场景共享。
    private static final long OPERATOR_ID = 9_740_007L;
    // 保存 ROOT_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long ROOT_PRODUCT_ID = 9_740_010L;
    // 保存 CHILD_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long CHILD_PRODUCT_ID = 9_740_011L;
    // 保存 OTHER_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long OTHER_PRODUCT_ID = 9_740_012L;
    // 保存 OFF_SALE_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long OFF_SALE_PRODUCT_ID = 9_740_013L;
    // 保存 DELETED_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long DELETED_PRODUCT_ID = 9_740_014L;
    // 保存 DISABLED_SKU_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long DISABLED_SKU_PRODUCT_ID = 9_740_015L;
    // 保存 DISABLED_CATEGORY_PRODUCT_ID 业务标识，供本类场景共享。
    private static final long DISABLED_CATEGORY_PRODUCT_ID = 9_740_016L;
    // 保存 ROOT_SKU_ID 业务标识，供本类场景共享。
    private static final long ROOT_SKU_ID = 9_740_020L;
    // 保存 CHILD_SKU_ID 业务标识，供本类场景共享。
    private static final long CHILD_SKU_ID = 9_740_021L;
    // 保存 CHILD_SECOND_SKU_ID 业务标识，供本类场景共享。
    private static final long CHILD_SECOND_SKU_ID = 9_740_022L;
    // 保存 OTHER_SKU_ID 业务标识，供本类场景共享。
    private static final long OTHER_SKU_ID = 9_740_023L;
    // 保存 ROOT_FILE_ID 业务标识，供本类场景共享。
    private static final long ROOT_FILE_ID = 9_740_030L;
    // 保存 CHILD_FILE_ID 业务标识，供本类场景共享。
    private static final long CHILD_FILE_ID = 9_740_031L;
    // 保存 FAILED_FILE_ID 业务标识，供本类场景共享。
    private static final long FAILED_FILE_ID = 9_740_032L;
    // 保存 WAREHOUSE_ID 业务标识，供本类场景共享。
    private static final long WAREHOUSE_ID = 9_740_040L;
    // 将合成测试值编码为 Base64 安全配置字符串。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 将合成测试值编码为 Base64 安全配置字符串。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定 MySQL 测试镜像版本，保持数据库约束行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 隔离测试数据库名称。
            .withDatabaseName("smart_mall_product_list_it")
            // 设置合成数据库用户名。
            .withUsername("smart_mall_test")
            // 设置合成测试口令。
            .withPassword("smart_mall_test_password")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            // 设置单节点、测试认证或内存等容器环境参数。
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            // 将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数。
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            // 等待容器实际服务健康或端口就绪后再运行用例。
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            // 将容器服务端口映射到宿主随机端口。
            .withExposedPorts(6379);

    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 将容器连接参数与测试配置传入应用上下文。
    // 参数 registry：动态配置注册器。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 使用测试 MySQL 容器的 JDBC 地址。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 使用测试数据库用户名。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 设置测试 Elasticsearch 地址。
        registry.add("spring.elasticsearch.uris", () -> "http://" + ES.getHost() + ":" + ES.getMappedPort(9200));
        // 隔离测试索引命名空间。
        registry.add("smart-mall.deployment.elasticsearch-index-prefix", () -> "public-product-api-it");
        // 固定测试向量维度以匹配索引契约。
        registry.add("smart-mall.search.product.embedding-dimensions", () -> "2");
        // 固定 smart-mall.search.public-api.hybrid-enabled 的测试值。
        registry.add("smart-mall.search.public-api.hybrid-enabled", () -> "false");
        // 使用 Redis 容器实际宿主地址。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 配置合成的个人信息加密密钥。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 配置合成的个人信息摘要密钥。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 使用测试专用 JWT 私钥进行签名。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 限定测试浏览器来源以验证 CORS。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 按夹具设置management.health.redis.enabled。
        registry.add("management.health.redis.enabled", () -> "false");
        // 按夹具设置ES 健康检查。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 按夹具设置Redis 仓储扫描。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 按夹具设置springdoc.api-docs.enabled。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 经过 Spring Servlet 链的测试客户端，供后续测试步骤使用。
    private MockMvc mockMvc;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 cardQueries，供后续测试步骤使用。
    private PublicProductCardQueryService cardQueries;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 jdbcTemplate，供后续测试步骤使用。
    private JdbcTemplate jdbcTemplate;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 searchIndices，供后续测试步骤使用。
    private ProductSearchIndexProvisioner searchIndices;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 searchWriter，供后续测试步骤使用。
    private ElasticsearchProductIndexStore searchWriter;

    // 从测试上下文注入实际业务依赖。
    @Autowired
    // 保存 searchClient，供后续测试步骤使用。
    private ElasticsearchClient searchClient;

    // 注册测试替身，隔离当前场景不需要真实调用的依赖。
    @MockitoBean
    // 保存 embedding，供后续测试步骤使用。
    private EmbeddingClient embedding;

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 将测试用户、订单等状态恢复到本用例的已知起点。
    void resetState() {
        // 按外键依赖顺序移除本类固定主键段内的测试数据。
        deleteTestData();
        // 插入启用、禁用与子分类等目录夹具，覆盖公开商品可见性。
        insertCatalogFixtures();
        // 插入不同价格和状态的 SKU 组合，验证公开商品价格与资格筛选。
        insertSkuFixtures();
        // 插入有效及失败文件、媒体关联，覆盖封面与私有对象隐私边界。
        insertMediaFixtures();
        // 插入库存夹具，覆盖现货筛选与公开卡片补全。
        insertInventoryFixtures();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证匿名列表只返回符合展示资格的商品，并保持前端所需字段形状。
    void anonymousListReturnsOnlyDisplayableProductsInFrontendShape() throws Exception {
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products")
                        // 设置查询参数 sort="price_asc"，覆盖筛选、排序与分页条件。
                        .param("sort", "price_asc")
                        // 设置查询参数 size="10"，覆盖筛选、排序与分页条件。
                        .param("size", "10"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 3。
                .andExpect(jsonPath("$.data.total").value(3))
                // 核对响应 JSON 字段 $.data.page 的值为 1。
                .andExpect(jsonPath("$.data.page").value(1))
                // 核对响应 JSON 字段 $.data.size 的值为 10。
                .andExpect(jsonPath("$.data.size").value(10))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 3。
                .andExpect(jsonPath("$.data.items.length()").value(3))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(ROOT_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.items[0].price 的值为 "199.00"。
                .andExpect(jsonPath("$.data.items[0].price").value("199.00"))
                // 选择响应 JSON 字段 $.data.items[0].cover，继续核对其值或是否可见。
                .andExpect(jsonPath("$.data.items[0].cover").value(
                        // 补充当前合成请求、断言或证据的文本参数。
                        "/api/v1/files/" + ROOT_FILE_ID + "/content"))
                // 核对响应 JSON 字段 $.data.items[0].onSale 的值为 true。
                .andExpect(jsonPath("$.data.items[0].onSale").value(true))
                // 要求响应不暴露 $.data.items[0].defaultSkuId 字段。
                .andExpect(jsonPath("$.data.items[0].defaultSkuId").doesNotExist())
                // 核对响应 JSON 字段 $.data.items[1].id 的值为 Long.toString(OTHER_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[1].id").value(Long.toString(OTHER_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.items[1].cover 的值为 ""。
                .andExpect(jsonPath("$.data.items[1].cover").value(""))
                // 核对响应 JSON 字段 $.data.items[2].id 的值为 Long.toString(CHILD_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[2].id").value(Long.toString(CHILD_PRODUCT_ID)))
                // 选择响应 JSON 字段 $.data.items[2].defaultSkuId，继续核对其值或是否可见。
                .andExpect(jsonPath("$.data.items[2].defaultSkuId")
                        // 将上一行选定的 JSON 字段与本行期望值比较。
                        .value(Long.toString(CHILD_SKU_ID)))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString(Long.toString(OFF_SALE_PRODUCT_ID)))))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString(Long.toString(DELETED_PRODUCT_ID)))))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString(
                        // 绑定本次调用的参数：Long.toString(DISABLED_SKU_PRODUCT_ID；所属方、记录范围和预期值由当前场景明确给定。
                        Long.toString(DISABLED_SKU_PRODUCT_ID)))))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString(
                        // 绑定本次调用的参数：Long.toString(DISABLED_CATEGORY_PRODUCT_ID；所属方、记录范围和预期值由当前场景明确给定。
                        Long.toString(DISABLED_CATEGORY_PRODUCT_ID)))))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString("private/catalog/"))))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString("smart-mall-list-test"))));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证搜索卡片补全只查询选中商品 ID，并排除当前目录中已失效事实。
    void searchCardEnrichmentReadsOnlySelectedIdsAndRejectsInactiveCatalogFacts() {
        // 保存 目录补全后的公开商品卡片集合，供后续测试步骤使用。
        var cards = cardQueries.findByIds(List.of(CHILD_PRODUCT_ID, ROOT_PRODUCT_ID, OFF_SALE_PRODUCT_ID,
                // 绑定本次调用的参数：DELETED_PRODUCT_ID, DISABLED_SKU_PRODUCT_ID, DISABLED_CATEGORY_PRODUCT_ID, 9_999_999L；所属方、记录范围和预期值由当前场景明确给定。
                DELETED_PRODUCT_ID, DISABLED_SKU_PRODUCT_ID, DISABLED_CATEGORY_PRODUCT_ID, 9_999_999L));
        // 断言 目录补全后的公开商品卡片集合恰好包含 。
        assertThat(cards).extracting(item -> item.id()).containsExactlyInAnyOrder(
                // 绑定本次调用的参数：Long.toString(CHILD_PRODUCT_ID), Long.toString(ROOT_PRODUCT_ID；所属方、记录范围和预期值由当前场景明确给定。
                Long.toString(CHILD_PRODUCT_ID), Long.toString(ROOT_PRODUCT_ID));
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        var child = cards.stream().filter(item -> item.id().equals(Long.toString(CHILD_PRODUCT_ID))).findFirst().orElseThrow();
        // 断言 child.cover()等于 "/api/v1/files/" + CHILD_FILE_ID + "/content"。
        assertThat(child.cover()).isEqualTo("/api/v1/files/" + CHILD_FILE_ID + "/content");
        // 断言 child.defaultSkuId()等于 Long.toString(CHILD_SKU_ID)。
        assertThat(child.defaultSkuId()).isEqualTo(Long.toString(CHILD_SKU_ID));
        // 断言 child.categoryName()等于 "Child category"。
        assertThat(child.categoryName()).isEqualTo("Child category");
        // 断言 cardQueries.findByIds(List.of())为空集合或空值。
        assertThat(cardQueries.findByIds(List.of())).isEmpty();
        // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
        assertThatThrownBy(() -> cardQueries.findByIds(java.util.Collections.nCopies(101, CHILD_PRODUCT_ID)))
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                .isInstanceOf(IllegalArgumentException.class);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 通过真实 ES 与 MySQL 验证匿名搜索、明确降级模式及错误脱敏。
    void anonymousSearchUsesRealEsAndMysqlWithExplicitDegradationAndSanitizedFailures() throws Exception {
        // 虽然目录夹具存在，但尚未发布读别名，搜索必须返回不可用，不能自动改用 SQL 关键词查询。
        // Catalog fixtures already exist, but no published alias: never substitute a SQL keyword search.
        // 核对搜索依赖不可用时返回统一错误，不泄露内部细节。
        assertSearchUnavailable();
        // 按配置创建并验证物理索引契约。
        var contract = searchIndices.provision();
        // 写入或更新指定版本的索引文档。
        searchWriter.upsert(contract, searchDocument(ROOT_PRODUCT_ID, ROOT_CATEGORY_ID, BRAND_A_ID,
                // 绑定本次调用的参数：ROOT_SKU_ID, "Root product", "Alpha brand", "199.00", false；所属方、记录范围和预期值由当前场景明确给定。
                ROOT_SKU_ID, "Root product", "Alpha brand", "199.00", false));
        // 写入或更新指定版本的索引文档。
        searchWriter.upsert(contract, searchDocument(CHILD_PRODUCT_ID, CHILD_CATEGORY_ID, BRAND_A_ID,
                // 绑定本次调用的参数：CHILD_SKU_ID, "Child product", "Alpha brand", "899.00", true；所属方、记录范围和预期值由当前场景明确给定。
                CHILD_SKU_ID, "Child product", "Alpha brand", "899.00", true));
        // 写入或更新指定版本的索引文档。
        searchWriter.upsert(contract, searchDocument(OTHER_PRODUCT_ID, OTHER_CATEGORY_ID, BRAND_B_ID,
                // 绑定本次调用的参数：OTHER_SKU_ID, "Other product", "Beta brand", "499.00", false；所属方、记录范围和预期值由当前场景明确给定。
                OTHER_SKU_ID, "Other product", "Beta brand", "499.00", false));
        // 设置测试索引读别名的目标代际。
        searchIndices.switchReadAlias(null);

        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/search/products").param("q", "product").param("sort", "price_asc"))
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                // 核对响应 JSON 字段 $.data.mode 的值为 "BM25"。
                .andExpect(jsonPath("$.data.mode").value("BM25"))
                // 核对响应 JSON 字段 $.data.total 的值为 3。
                .andExpect(jsonPath("$.data.total").value(3))
                // 核对响应 JSON 字段 $.data.totalIsExact 的值为 true。
                .andExpect(jsonPath("$.data.totalIsExact").value(true))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(ROOT_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.items[0].price 的值为 "199.00"。
                .andExpect(jsonPath("$.data.items[0].price").value("199.00"))
                // 核对响应 JSON 字段 $.data.items[0].cover 的值为 "/api/v1/files/" + ROOT_FILE_ID + "/content"。
                .andExpect(jsonPath("$.data.items[0].cover").value("/api/v1/files/" + ROOT_FILE_ID + "/content"))
                // 核对响应 JSON 字段 $.data.items[1].id 的值为 Long.toString(OTHER_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[1].id").value(Long.toString(OTHER_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.items[2].defaultSkuId 的值为 Long.toString(CHILD_SKU_ID。
                .andExpect(jsonPath("$.data.items[2].defaultSkuId").value(Long.toString(CHILD_SKU_ID)))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString("embedding"))))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString("private/catalog/"))));
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        var telemetry = jdbcTemplate.queryForMap("""
                SELECT query_text, normalized_query, filters_json, result_snapshot_json, hit_count, latency_ms, trace_id
                FROM mall_search_log ORDER BY id DESC LIMIT 1
                """);
        // 对query_text 字段值符合指定格式，验证当前场景的数据约束。
        assertThat(telemetry.get("query_text").toString()).matches("hmac:v1:[0-9a-f]{64}");
        // 断言 normalized_query 字段值等于 telemetry.get("query_text")。
        assertThat(telemetry.get("normalized_query")).isEqualTo(telemetry.get("query_text"));
        // 断言 filters_json 字段值包含 "PRICE_ASC", "SUCCESS"。
        assertThat(telemetry.get("filters_json").toString()).contains("PRICE_ASC", "SUCCESS");
        // 断言 result_snapshot_json 字段值包含 Long.toString(ROOT_PRODUCT_ID)。
        assertThat(telemetry.get("result_snapshot_json").toString()).contains(Long.toString(ROOT_PRODUCT_ID))
                // 断言 上一行选定的业务结果不泄露或不包含 "embedding"。
                .doesNotContain("embedding");
        // 断言 hit_count 字段值等于 3。
        assertThat(((Number) telemetry.get("hit_count")).intValue()).isEqualTo(3);
        // 选取latency_ms 字段值作为断言对象，后续检查其值、状态或可见性。
        assertThat(((Number) telemetry.get("latency_ms")).longValue()).isGreaterThanOrEqualTo(0);
        // 断言 trace_id 字段值的数量为 26。
        assertThat(telemetry.get("trace_id").toString()).hasSize(26);

        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/search/products").param("q", "product")
                        // 设置查询参数 mode="hybrid"；brand="Alpha brand"，覆盖筛选、排序与分页条件。
                        .param("mode", "hybrid").param("brand", "Alpha brand")
                        // 设置查询参数 categoryId=Long.toString(ROOT_CATEGORY_ID；onlyInStock="true"，覆盖筛选、排序与分页条件。
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID)).param("onlyInStock", "true"))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 1。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(CHILD_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(CHILD_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.mode 的值为 "BM25_FALLBACK"。
                .andExpect(jsonPath("$.data.mode").value("BM25_FALLBACK"))
                // 核对响应 JSON 字段 $.data.degraded 的值为 true。
                .andExpect(jsonPath("$.data.degraded").value(true))
                // 核对响应 JSON 字段 $.data.degradationReason 的值为 "EMBEDDING_UNAVAILABLE"。
                .andExpect(jsonPath("$.data.degradationReason").value("EMBEDDING_UNAVAILABLE"));

        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/search/products").param("q", "联系 me@example.com 13800138000 某小区")
                        // 设置查询参数 brand="秘密品牌-me@example.com"，覆盖筛选、排序与分页条件。
                        .param("brand", "秘密品牌-me@example.com"))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 0。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(0));
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        var privateTelemetry = jdbcTemplate.queryForMap("""
                SELECT query_text, normalized_query, filters_json, result_snapshot_json
                FROM mall_search_log ORDER BY id DESC LIMIT 1
                """);
        // 断言 privateTelemetry.toString()不泄露或不包含 "me@example.com", "13800138000", "某小区", "秘密品牌"。
        assertThat(privateTelemetry.toString()).doesNotContain("me@example.com", "13800138000", "某小区", "秘密品牌");
        // 断言 filters_json 字段值包含 "NO_RESULTS", "hmac:v1:"。
        assertThat(privateTelemetry.get("filters_json").toString()).contains("NO_RESULTS", "hmac:v1:");

        // 更新商品的 status = 'OFF_SALE'，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("UPDATE mall_product SET status = 'OFF_SALE' WHERE id = ?", OTHER_PRODUCT_ID);
        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/search/products").param("q", "product"))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 2。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(2))
                // 核对响应 JSON 字段 $.data.total 的值为 3。
                .andExpect(jsonPath("$.data.total").value(3))
                // 核对响应 JSON 字段 $.data.totalIsExact 的值为 false。
                .andExpect(jsonPath("$.data.totalIsExact").value(false))
                // 核对响应 JSON 字段 $.data.indexStale 的值为 true。
                .andExpect(jsonPath("$.data.indexStale").value(true))
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString(Long.toString(OTHER_PRODUCT_ID)))));

        // ES 的 scaled_float 保留原始 source，因此需要拒绝非法金额，避免 DTO 映射失败变成 500。
        // ES scaled_float retains original source: reject invalid currency rather than failing DTO mapping with 500.
        // 按命名空间与代际计算测试物理索引名。
        searchClient.update(update -> update.index(contract.physicalIndexName()).id(Long.toString(ROOT_PRODUCT_ID))
                // 以十进制构造精确金额。
                .doc(Map.of("priceMin", new BigDecimal("199.001"))).refresh(Refresh.WaitFor), Map.class);
        // 核对搜索依赖不可用时返回统一错误，不泄露内部细节。
        assertSearchUnavailable();
        // 断言 jdbcTemplate.queryForObject("""等于 "SEARCH_UNAVAILABLE"。
        assertThat(jdbcTemplate.queryForObject("""
                SELECT JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome'))
                FROM mall_search_log ORDER BY id DESC LIMIT 1
                """, String.class)).isEqualTo("SEARCH_UNAVAILABLE");
        // 确认输入校验失败前没有调用外部依赖。
        verifyNoInteractions(embedding);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证搜索参数在访问外部依赖前完成校验，非法请求不消耗模型或索引调用。
    void searchHttpRejectsInvalidQueryAndFiltersBeforeAccessingDependencies() throws Exception {
        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/search/products"))
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ERR-001"));
        // 逐个处理 Map.of("page", "0", "size", "101", "sort", "_script", "categoryId", "9223372036854775808",，验证每条记录或等待每个并发结果。
        for (var filter : Map.of("page", "0", "size", "101", "sort", "_script", "categoryId", "9223372036854775808",
                // 设置minPrice、mode、unknown、onSaleOnly等结构化参数或证据字段。
                "minPrice", "1e3", "mode", "unknown", "onSaleOnly", "false").entrySet()) {
            // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
            mockMvc.perform(get("/api/v1/search/products").param("q", "product")
                            // 设置查询参数 .param(filter.getKey(), filter.getValue()))，覆盖筛选、排序与分页条件。
                            .param(filter.getKey(), filter.getValue()))
                    // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ERR-001"));
        }
        // 确认输入校验失败前没有调用外部依赖。
        verifyNoInteractions(embedding);
    }

    // 核对搜索依赖不可用时返回统一错误，不泄露内部细节。
    private void assertSearchUnavailable() throws Exception {
        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/search/products").param("q", "product"))
                // 核对响应 JSON 字段 $.code 的值为 "ERR-009"。
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Retry-After", "5"))
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Cache-Control", "no-store"))
                // 要求响应 $.traceId 字段包含实际值。
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                // 要求响应不暴露 $.data 字段。
                .andExpect(jsonPath("$.data").doesNotExist())
                // 检查响应文本，不包含不可见商品或内部对象存储等敏感内容。
                .andExpect(content().string(not(containsString("public-product-api-it"))));
    }

    // 构造明确商品、分类、品牌、SKU 和向量的搜索测试文档。
    // 参数 id：当前操作的业务主键；category：本场景传入的 long 类型参数；brand：本场景传入的 long 类型参数；sku：本场景传入的 long 类型参数；title：用于版本冲突或投影核对的商品标题；brandName：本场景传入的 String 类型参数；price：SKU 的精确十进制价格；inStock：本场景传入的 boolean 类型参数。
    private static ProductIndexDocument searchDocument(long id, long category, long brand, long sku,
            // 保存 title、brandName、price，供后续测试步骤使用。
            String title, String brandName, String price, boolean inStock) {
        // 以十进制构造精确金额。
        var amount = new BigDecimal(price);
        // 构造给定版本、商品字段和向量的 ES 文档，验证查询资格与版本判断，并返回该测试对象。
        return new ProductIndexDocument(Long.toString(id), "SEARCH-" + id, title, "subtitle", List.of(), "description",
                // 绑定本次调用的参数：Long.toString(brand), brandName, Long.toString(category；所属方、记录范围和预期值由当前场景明确给定。
                Long.toString(brand), brandName, Long.toString(category),
                // 更新category，供当前场景后续步骤读取。
                category == CHILD_CATEGORY_ID ? List.of(Long.toString(ROOT_CATEGORY_ID), Long.toString(category))
                        // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                        : List.of(Long.toString(category)), List.of(),
                // 构造商品选中 SKU 的价格和库存摘要，验证搜索卡片补全。
                List.of(new ProductIndexDocument.SkuSummary(Long.toString(sku), "SKU-" + sku, amount, Map.of())),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                amount, amount, inStock, "ON_SALE", 1, LocalDateTime.of(2026, 10, 13, 10, 0), List.of(0.9, 0.1));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证列表按分类后代、品牌与价格筛选，并正确分页。
    void listFiltersCategoryDescendantsBrandPriceAndPaginates() throws Exception {
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products")
                        // 设置查询参数 categoryId=Long.toString(ROOT_CATEGORY_ID，覆盖筛选、排序与分页条件。
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID))
                        // 设置查询参数 brand="Alpha brand"，覆盖筛选、排序与分页条件。
                        .param("brand", "Alpha brand")
                        // 设置查询参数 sort="price_desc"，覆盖筛选、排序与分页条件。
                        .param("sort", "price_desc")
                        // 设置查询参数 page="2"，覆盖筛选、排序与分页条件。
                        .param("page", "2")
                        // 设置查询参数 size="1"，覆盖筛选、排序与分页条件。
                        .param("size", "1")
                        // 设置查询参数 onSaleOnly="true"，覆盖筛选、排序与分页条件。
                        .param("onSaleOnly", "true"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 2。
                .andExpect(jsonPath("$.data.total").value(2))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 1。
                .andExpect(jsonPath("$.data.items.length()").value(1))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(ROOT_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)));

        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products")
                        // 设置查询参数 categoryId=Long.toString(ROOT_CATEGORY_ID，覆盖筛选、排序与分页条件。
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID))
                        // 设置查询参数 brand="Alpha brand"，覆盖筛选、排序与分页条件。
                        .param("brand", "Alpha brand")
                        // 设置查询参数 minPrice="200.00"，覆盖筛选、排序与分页条件。
                        .param("minPrice", "200.00")
                        // 设置查询参数 maxPrice="900.00"，覆盖筛选、排序与分页条件。
                        .param("maxPrice", "900.00"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 1。
                .andExpect(jsonPath("$.data.total").value(1))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(CHILD_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(CHILD_PRODUCT_ID)));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证目录分页先满足展示资格、筛选及最低 SKU 价格，再保持稳定排序。
    void catalogPagingPreservesEligibilityFiltersMinimumPriceAndStableOrder() throws Exception {
        // 更新商品的 updated_at = '2026-10-01 00:00:00.000'，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("UPDATE mall_product SET updated_at = '2026-10-01 00:00:00.000' WHERE id = ?", ROOT_PRODUCT_ID);
        // 更新商品的 updated_at = '2026-10-02 00:00:00.000'，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("UPDATE mall_product SET updated_at = '2026-10-02 00:00:00.000' WHERE id = ?", CHILD_PRODUCT_ID);
        // 更新商品的 updated_at = '2026-10-03 00:00:00.000'，构造当前测试需要的状态或故障条件。
        jdbcTemplate.update("UPDATE mall_product SET updated_at = '2026-10-03 00:00:00.000' WHERE id = ?", OTHER_PRODUCT_ID);
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products").param("size", "1"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 3。
                .andExpect(jsonPath("$.data.total").value(3))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 1。
                .andExpect(jsonPath("$.data.items.length()").value(1))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(OTHER_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(OTHER_PRODUCT_ID)));
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products")
                        // 设置查询参数 categoryId=Long.toString(ROOT_CATEGORY_ID；brand="Alpha brand"，覆盖筛选、排序与分页条件。
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID)).param("brand", "Alpha brand")
                        // 设置查询参数 page="2"；size="1"，覆盖筛选、排序与分页条件。
                        .param("page", "2").param("size", "1"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 2。
                .andExpect(jsonPath("$.data.total").value(2))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(ROOT_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.items[0].price 的值为 "199.00"。
                .andExpect(jsonPath("$.data.items[0].price").value("199.00"));
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products")
                        // 设置查询参数 minPrice="200.00"；maxPrice="900.00"，覆盖筛选、排序与分页条件。
                        .param("minPrice", "200.00").param("maxPrice", "900.00")
                        // 设置查询参数 page="2"；size="1"，覆盖筛选、排序与分页条件。
                        .param("page", "2").param("size", "1"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 2。
                .andExpect(jsonPath("$.data.total").value(2))
                // 核对响应 JSON 字段 $.data.items[0].id 的值为 Long.toString(CHILD_PRODUCT_ID。
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(CHILD_PRODUCT_ID)))
                // 核对响应 JSON 字段 $.data.items[0].price 的值为 "899.00"。
                .andExpect(jsonPath("$.data.items[0].price").value("899.00"));
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products").param("page", "5").param("size", "1"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk())
                // 核对响应 JSON 字段 $.data.total 的值为 3。
                .andExpect(jsonPath("$.data.total").value(3))
                // 核对响应 JSON 字段 $.data.items.length() 的值为 0。
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证列表接口拒绝不支持的全文查询和非法筛选参数。
    void listRejectsSearchAndInvalidFilters() throws Exception {
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("q", "headphones");
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("categoryId", "not-an-id");
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("minPrice", "-1");
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products")
                        // 设置查询参数 minPrice="10.00"，覆盖筛选、排序与分页条件。
                        .param("minPrice", "10.00")
                        // 设置查询参数 maxPrice="9.99"，覆盖筛选、排序与分页条件。
                        .param("maxPrice", "9.99"))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("sort", "newest");
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("page", "0");
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("size", "101");
        // 发送指定非法筛选参数并要求接口返回参数错误。
        assertBadRequest("onSaleOnly", "false");
    }

    // 发送指定非法筛选参数并要求接口返回参数错误。
    // 参数 name：验收步骤名称；value：本次设置或核对的目标值。
    private void assertBadRequest(String name, String value) throws Exception {
        // 场景 /api/v1/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mockMvc.perform(get("/api/v1/products").param(name, value))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isBadRequest())
                // 核对响应 JSON 字段 $.code 的值为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 插入启用、禁用与子分类等目录夹具，覆盖公开商品可见性。
    private void insertCatalogFixtures() {
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES
                  (?, NULL, 'TEST_LIST_ROOT', 'Root category', 1, '/', 'ENABLED'),
                  (?, ?, 'TEST_LIST_CHILD', 'Child category', 2, ?, 'ENABLED'),
                  (?, NULL, 'TEST_LIST_OTHER', 'Other category', 1, '/', 'ENABLED'),
                  (?, NULL, 'TEST_LIST_DISABLED', 'Disabled category', 1, '/', 'DISABLED')
                """, ROOT_CATEGORY_ID, CHILD_CATEGORY_ID, ROOT_CATEGORY_ID,
                // 补充当前合成请求、断言或证据的文本参数。
                "/" + ROOT_CATEGORY_ID + "/", OTHER_CATEGORY_ID, DISABLED_CATEGORY_ID);
        // 向品牌写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_brand (id, brand_code, name, status)
                VALUES
                  (?, 'TEST_LIST_BRAND_A', 'Alpha brand', 'ENABLED'),
                  (?, 'TEST_LIST_BRAND_B', 'Beta brand', 'ENABLED')
                """, BRAND_A_ID, BRAND_B_ID);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_list_operator', '$2a$12$test-only-unused-hash',
                        'Product list operator', 'ACTIVE')
                """, OPERATOR_ID);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(ROOT_PRODUCT_ID, "TEST-LIST-ROOT", ROOT_CATEGORY_ID, BRAND_A_ID,
                // 设置ON_SALE等结构化参数或证据字段。
                "Root product", "Root subtitle", "ON_SALE", false);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(CHILD_PRODUCT_ID, "TEST-LIST-CHILD", CHILD_CATEGORY_ID, BRAND_A_ID,
                // 设置ON_SALE等结构化参数或证据字段。
                "Child product", "Child subtitle", "ON_SALE", false);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(OTHER_PRODUCT_ID, "TEST-LIST-OTHER", OTHER_CATEGORY_ID, BRAND_B_ID,
                // 设置ON_SALE等结构化参数或证据字段。
                "Other product", null, "ON_SALE", false);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(OFF_SALE_PRODUCT_ID, "TEST-LIST-OFF", OTHER_CATEGORY_ID, BRAND_B_ID,
                // 设置OFF_SALE等结构化参数或证据字段。
                "Off-sale product", null, "OFF_SALE", false);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(DELETED_PRODUCT_ID, "TEST-LIST-DELETED", OTHER_CATEGORY_ID, BRAND_B_ID,
                // 设置ON_SALE等结构化参数或证据字段。
                "Deleted product", null, "ON_SALE", true);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(DISABLED_SKU_PRODUCT_ID, "TEST-LIST-NO-SKU", OTHER_CATEGORY_ID, BRAND_B_ID,
                // 设置ON_SALE等结构化参数或证据字段。
                "Disabled SKU product", null, "ON_SALE", false);
        // 插入指定分类、品牌、状态与软删除标记的商品夹具。
        insertProduct(DISABLED_CATEGORY_PRODUCT_ID, "TEST-LIST-HIDDEN-CATEGORY",
                // 绑定本次调用的参数：DISABLED_CATEGORY_ID, BRAND_B_ID, "Disabled category product", null；所属方、记录范围和预期值由当前场景明确给定。
                DISABLED_CATEGORY_ID, BRAND_B_ID, "Disabled category product", null,
                // 设置ON_SALE等结构化参数或证据字段。
                "ON_SALE", false);
    }

    // 插入指定分类、品牌、状态与软删除标记的商品夹具。
    // 参数 id：当前操作的业务主键；number：夹具或工作进程序号；categoryId：所属商品分类主键；brandId：所属品牌主键；title：用于版本冲突或投影核对的商品标题；subtitle：本场景传入的 String 类型参数；status：预期状态或记录的业务状态；deleted：是否构造软删除记录。
    private void insertProduct(long id, String number, long categoryId, long brandId,
            // 保存 title、subtitle、业务状态，供后续测试步骤使用。
            String title, String subtitle, String status, boolean deleted) {
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, subtitle, status,
                   created_by, updated_by, deleted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, number, categoryId, brandId, title, subtitle, status,
                // 绑定本次调用的参数：OPERATOR_ID, OPERATOR_ID；所属方、记录范围和预期值由当前场景明确给定。
                OPERATOR_ID, OPERATOR_ID,
                // 绑定本次调用的参数：deleted ? java.sql.Timestamp.valueOf("2026-01-01 00:00:00") : null；所属方、记录范围和预期值由当前场景明确给定。
                deleted ? java.sql.Timestamp.valueOf("2026-01-01 00:00:00") : null);
    }

    // 插入不同价格和状态的 SKU 组合，验证公开商品价格与资格筛选。
    private void insertSkuFixtures() {
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(ROOT_SKU_ID, ROOT_PRODUCT_ID, "TEST-LIST-ROOT-SKU", "root", "199.00", "ENABLED", 0);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(CHILD_SKU_ID, CHILD_PRODUCT_ID, "TEST-LIST-CHILD-SKU", "child-a", "899.00", "ENABLED", 0);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(CHILD_SECOND_SKU_ID, CHILD_PRODUCT_ID, "TEST-LIST-CHILD-SKU-B", "child-b",
                // 设置ENABLED等结构化参数或证据字段。
                "999.00", "ENABLED", 1);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(OTHER_SKU_ID, OTHER_PRODUCT_ID, "TEST-LIST-OTHER-SKU", "other", "499.00", "ENABLED", 0);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(9_740_024L, OFF_SALE_PRODUCT_ID, "TEST-LIST-OFF-SKU", "off", "50.00", "ENABLED", 0);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(9_740_025L, DELETED_PRODUCT_ID, "TEST-LIST-DELETED-SKU", "deleted", "60.00", "ENABLED", 0);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(9_740_026L, DISABLED_SKU_PRODUCT_ID, "TEST-LIST-DISABLED-SKU", "disabled",
                // 设置DISABLED等结构化参数或证据字段。
                "70.00", "DISABLED", 0);
        // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
        insertSku(9_740_027L, DISABLED_CATEGORY_PRODUCT_ID, "TEST-LIST-HIDDEN-CATEGORY-SKU",
                // 设置hidden-category、ENABLED等结构化参数或证据字段。
                "hidden-category", "80.00", "ENABLED", 0);
    }

    // 插入指定价格和启用状态的 SKU，供最低价与默认 SKU 选择验证。
    // 参数 id：当前操作的业务主键；productId：待测商品主键；code：预期业务错误码；hashSeed：用于区分 SKU 属性摘要的合成输入；price：SKU 的精确十进制价格；status：预期状态或记录的业务状态；sortOrder：本场景传入的 int 类型参数。
    private void insertSku(long id, long productId, String code, String hashSeed,
            // 保存 price、业务状态，供后续测试步骤使用。
            String price, String status, int sortOrder) {
        // 向SKU写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES (?, ?, ?, JSON_OBJECT(), UNHEX(SHA2(?, 256)), ?, ?, ?)
                """, id, productId, code, hashSeed, price, status, sortOrder);
    }

    // 插入有效及失败文件、媒体关联，覆盖封面与私有对象隐私边界。
    private void insertMediaFixtures() {
        // 向文件对象元数据写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES
                  (?, 'smart-mall-list-test', 'private/catalog/root.png', 'root.png',
                   'image/png', 128, UNHEX(SHA2('list-root', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?),
                  (?, 'smart-mall-list-test', 'private/catalog/child.png', 'child.png',
                   'image/png', 128, UNHEX(SHA2('list-child', 256)),
                   'PRODUCT_MEDIA', 'ACTIVE', ?),
                  (?, 'smart-mall-list-test', 'private/catalog/failed.png', 'failed.png',
                   'image/png', 128, UNHEX(SHA2('list-failed', 256)),
                   'PRODUCT_MEDIA', 'FAILED', ?)
                """, ROOT_FILE_ID, OPERATOR_ID, CHILD_FILE_ID, OPERATOR_ID,
                // 绑定本次调用的参数：FAILED_FILE_ID, OPERATOR_ID；所属方、记录范围和预期值由当前场景明确给定。
                FAILED_FILE_ID, OPERATOR_ID);
        // 向商品媒体关联写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES
                  (97400301, ?, ?, 'IMAGE', 0, 0),
                  (97400302, ?, ?, 'IMAGE', 1, 0),
                  (97400303, ?, ?, 'IMAGE', 1, 0)
                """, ROOT_PRODUCT_ID, ROOT_FILE_ID, CHILD_PRODUCT_ID, CHILD_FILE_ID,
                // 绑定本次调用的参数：OTHER_PRODUCT_ID, FAILED_FILE_ID；所属方、记录范围和预期值由当前场景明确给定。
                OTHER_PRODUCT_ID, FAILED_FILE_ID);
    }

    // 插入库存夹具，覆盖现货筛选与公开卡片补全。
    private void insertInventoryFixtures() {
        // 向仓库写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_LIST_WH', 'List warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        // 向库存写入合成前置记录，固定后续接口与事务断言的起点。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (97400401, ?, ?, 5, 1)
                """, WAREHOUSE_ID, CHILD_SKU_ID);
    }

    // 按外键依赖顺序移除本类固定主键段内的测试数据。
    private void deleteTestData() {
        // 移除库存中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id = 97400401");
        // 移除仓库中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        // 移除商品媒体关联中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id BETWEEN 97400301 AND 97400303");
        // 移除文件对象元数据中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id IN (?, ?, ?)",
                // 绑定本次调用的参数：ROOT_FILE_ID, CHILD_FILE_ID, FAILED_FILE_ID；所属方、记录范围和预期值由当前场景明确给定。
                ROOT_FILE_ID, CHILD_FILE_ID, FAILED_FILE_ID);
        // 移除SKU中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id BETWEEN 9740020 AND 9740027");
        // 移除商品中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_product WHERE id BETWEEN 9740010 AND 9740016");
        // 移除品牌中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id IN (?, ?)", BRAND_A_ID, BRAND_B_ID);
        // 移除商品分类中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CHILD_CATEGORY_ID);
        // 移除商品分类中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?, ?)",
                // 绑定本次调用的参数：ROOT_CATEGORY_ID, OTHER_CATEGORY_ID, DISABLED_CATEGORY_ID；所属方、记录范围和预期值由当前场景明确给定。
                ROOT_CATEGORY_ID, OTHER_CATEGORY_ID, DISABLED_CATEGORY_ID);
        // 移除用户账户中的测试记录，使当前场景从指定数据状态开始。
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    // 将合成测试值编码为 Base64 安全配置字符串。
    // 参数 value：本次设置或核对的目标值。
    private static String base64(String value) {
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
