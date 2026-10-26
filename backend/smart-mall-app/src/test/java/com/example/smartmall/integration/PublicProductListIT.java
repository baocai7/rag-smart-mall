package com.example.smartmall.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Refresh;
import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class PublicProductListIT {

    private static final long ROOT_CATEGORY_ID = 9_740_001L;
    private static final long CHILD_CATEGORY_ID = 9_740_002L;
    private static final long OTHER_CATEGORY_ID = 9_740_003L;
    private static final long DISABLED_CATEGORY_ID = 9_740_004L;
    private static final long BRAND_A_ID = 9_740_005L;
    private static final long BRAND_B_ID = 9_740_006L;
    private static final long OPERATOR_ID = 9_740_007L;
    private static final long ROOT_PRODUCT_ID = 9_740_010L;
    private static final long CHILD_PRODUCT_ID = 9_740_011L;
    private static final long OTHER_PRODUCT_ID = 9_740_012L;
    private static final long OFF_SALE_PRODUCT_ID = 9_740_013L;
    private static final long DELETED_PRODUCT_ID = 9_740_014L;
    private static final long DISABLED_SKU_PRODUCT_ID = 9_740_015L;
    private static final long DISABLED_CATEGORY_PRODUCT_ID = 9_740_016L;
    private static final long ROOT_SKU_ID = 9_740_020L;
    private static final long CHILD_SKU_ID = 9_740_021L;
    private static final long CHILD_SECOND_SKU_ID = 9_740_022L;
    private static final long OTHER_SKU_ID = 9_740_023L;
    private static final long ROOT_FILE_ID = 9_740_030L;
    private static final long CHILD_FILE_ID = 9_740_031L;
    private static final long FAILED_FILE_ID = 9_740_032L;
    private static final long WAREHOUSE_ID = 9_740_040L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_product_list_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.elasticsearch.uris", () -> "http://" + ES.getHost() + ":" + ES.getMappedPort(9200));
        registry.add("smart-mall.deployment.elasticsearch-index-prefix", () -> "public-product-api-it");
        registry.add("smart-mall.search.product.embedding-dimensions", () -> "2");
        registry.add("smart-mall.search.public-api.hybrid-enabled", () -> "false");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("management.health.redis.enabled", () -> "false");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PublicProductCardQueryService cardQueries;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProductSearchIndexProvisioner searchIndices;

    @Autowired
    private ElasticsearchProductIndexStore searchWriter;

    @Autowired
    private ElasticsearchClient searchClient;

    @MockitoBean
    private EmbeddingClient embedding;

    @BeforeEach
    void resetState() {
        deleteTestData();
        insertCatalogFixtures();
        insertSkuFixtures();
        insertMediaFixtures();
        insertInventoryFixtures();
    }

    @Test
    void anonymousListReturnsOnlyDisplayableProductsInFrontendShape() throws Exception {
        mockMvc.perform(get("/api/v1/products")
                        .param("sort", "price_asc")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.items.length()").value(3))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[0].price").value("199.00"))
                .andExpect(jsonPath("$.data.items[0].cover").value(
                        "/api/v1/files/" + ROOT_FILE_ID + "/content"))
                .andExpect(jsonPath("$.data.items[0].onSale").value(true))
                .andExpect(jsonPath("$.data.items[0].defaultSkuId").doesNotExist())
                .andExpect(jsonPath("$.data.items[1].id").value(Long.toString(OTHER_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[1].cover").value(""))
                .andExpect(jsonPath("$.data.items[2].id").value(Long.toString(CHILD_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[2].defaultSkuId")
                        .value(Long.toString(CHILD_SKU_ID)))
                .andExpect(content().string(not(containsString(Long.toString(OFF_SALE_PRODUCT_ID)))))
                .andExpect(content().string(not(containsString(Long.toString(DELETED_PRODUCT_ID)))))
                .andExpect(content().string(not(containsString(
                        Long.toString(DISABLED_SKU_PRODUCT_ID)))))
                .andExpect(content().string(not(containsString(
                        Long.toString(DISABLED_CATEGORY_PRODUCT_ID)))))
                .andExpect(content().string(not(containsString("private/catalog/"))))
                .andExpect(content().string(not(containsString("smart-mall-list-test"))));
    }

    @Test
    void searchCardEnrichmentReadsOnlySelectedIdsAndRejectsInactiveCatalogFacts() {
        var cards = cardQueries.findByIds(List.of(CHILD_PRODUCT_ID, ROOT_PRODUCT_ID, OFF_SALE_PRODUCT_ID,
                DELETED_PRODUCT_ID, DISABLED_SKU_PRODUCT_ID, DISABLED_CATEGORY_PRODUCT_ID, 9_999_999L));
        assertThat(cards).extracting(item -> item.id()).containsExactlyInAnyOrder(
                Long.toString(CHILD_PRODUCT_ID), Long.toString(ROOT_PRODUCT_ID));
        var child = cards.stream().filter(item -> item.id().equals(Long.toString(CHILD_PRODUCT_ID))).findFirst().orElseThrow();
        assertThat(child.cover()).isEqualTo("/api/v1/files/" + CHILD_FILE_ID + "/content");
        assertThat(child.defaultSkuId()).isEqualTo(Long.toString(CHILD_SKU_ID));
        assertThat(child.categoryName()).isEqualTo("Child category");
        assertThat(cardQueries.findByIds(List.of())).isEmpty();
        assertThatThrownBy(() -> cardQueries.findByIds(java.util.Collections.nCopies(101, CHILD_PRODUCT_ID)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anonymousSearchUsesRealEsAndMysqlWithExplicitDegradationAndSanitizedFailures() throws Exception {
        // Catalog fixtures already exist, but no published alias: never substitute a SQL keyword search.
        assertSearchUnavailable();
        var contract = searchIndices.provision();
        searchWriter.upsert(contract, searchDocument(ROOT_PRODUCT_ID, ROOT_CATEGORY_ID, BRAND_A_ID,
                ROOT_SKU_ID, "Root product", "Alpha brand", "199.00", false));
        searchWriter.upsert(contract, searchDocument(CHILD_PRODUCT_ID, CHILD_CATEGORY_ID, BRAND_A_ID,
                CHILD_SKU_ID, "Child product", "Alpha brand", "899.00", true));
        searchWriter.upsert(contract, searchDocument(OTHER_PRODUCT_ID, OTHER_CATEGORY_ID, BRAND_B_ID,
                OTHER_SKU_ID, "Other product", "Beta brand", "499.00", false));
        searchIndices.switchReadAlias(null);

        mockMvc.perform(get("/api/v1/search/products").param("q", "product").param("sort", "price_asc"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.mode").value("BM25"))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.totalIsExact").value(true))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[0].price").value("199.00"))
                .andExpect(jsonPath("$.data.items[0].cover").value("/api/v1/files/" + ROOT_FILE_ID + "/content"))
                .andExpect(jsonPath("$.data.items[1].id").value(Long.toString(OTHER_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[2].defaultSkuId").value(Long.toString(CHILD_SKU_ID)))
                .andExpect(content().string(not(containsString("embedding"))))
                .andExpect(content().string(not(containsString("private/catalog/"))));
        var telemetry = jdbcTemplate.queryForMap("""
                SELECT query_text, normalized_query, filters_json, result_snapshot_json, hit_count, latency_ms, trace_id
                FROM mall_search_log ORDER BY id DESC LIMIT 1
                """);
        assertThat(telemetry.get("query_text").toString()).matches("hmac:v1:[0-9a-f]{64}");
        assertThat(telemetry.get("normalized_query")).isEqualTo(telemetry.get("query_text"));
        assertThat(telemetry.get("filters_json").toString()).contains("PRICE_ASC", "SUCCESS");
        assertThat(telemetry.get("result_snapshot_json").toString()).contains(Long.toString(ROOT_PRODUCT_ID))
                .doesNotContain("embedding");
        assertThat(((Number) telemetry.get("hit_count")).intValue()).isEqualTo(3);
        assertThat(((Number) telemetry.get("latency_ms")).longValue()).isGreaterThanOrEqualTo(0);
        assertThat(telemetry.get("trace_id").toString()).hasSize(26);

        mockMvc.perform(get("/api/v1/search/products").param("q", "product")
                        .param("mode", "hybrid").param("brand", "Alpha brand")
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID)).param("onlyInStock", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(CHILD_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.mode").value("BM25_FALLBACK"))
                .andExpect(jsonPath("$.data.degraded").value(true))
                .andExpect(jsonPath("$.data.degradationReason").value("EMBEDDING_UNAVAILABLE"));

        mockMvc.perform(get("/api/v1/search/products").param("q", "联系 me@example.com 13800138000 某小区")
                        .param("brand", "秘密品牌-me@example.com"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(0));
        var privateTelemetry = jdbcTemplate.queryForMap("""
                SELECT query_text, normalized_query, filters_json, result_snapshot_json
                FROM mall_search_log ORDER BY id DESC LIMIT 1
                """);
        assertThat(privateTelemetry.toString()).doesNotContain("me@example.com", "13800138000", "某小区", "秘密品牌");
        assertThat(privateTelemetry.get("filters_json").toString()).contains("NO_RESULTS", "hmac:v1:");

        jdbcTemplate.update("UPDATE mall_product SET status = 'OFF_SALE' WHERE id = ?", OTHER_PRODUCT_ID);
        mockMvc.perform(get("/api/v1/search/products").param("q", "product"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.totalIsExact").value(false))
                .andExpect(jsonPath("$.data.indexStale").value(true))
                .andExpect(content().string(not(containsString(Long.toString(OTHER_PRODUCT_ID)))));

        // ES scaled_float retains original source: reject invalid currency rather than failing DTO mapping with 500.
        searchClient.update(update -> update.index(contract.physicalIndexName()).id(Long.toString(ROOT_PRODUCT_ID))
                .doc(Map.of("priceMin", new BigDecimal("199.001"))).refresh(Refresh.WaitFor), Map.class);
        assertSearchUnavailable();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT JSON_UNQUOTE(JSON_EXTRACT(filters_json, '$.outcome'))
                FROM mall_search_log ORDER BY id DESC LIMIT 1
                """, String.class)).isEqualTo("SEARCH_UNAVAILABLE");
        verifyNoInteractions(embedding);
    }

    @Test
    void searchHttpRejectsInvalidQueryAndFiltersBeforeAccessingDependencies() throws Exception {
        mockMvc.perform(get("/api/v1/search/products"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ERR-001"));
        for (var filter : Map.of("page", "0", "size", "101", "sort", "_script", "categoryId", "9223372036854775808",
                "minPrice", "1e3", "mode", "unknown", "onSaleOnly", "false").entrySet()) {
            mockMvc.perform(get("/api/v1/search/products").param("q", "product")
                            .param(filter.getKey(), filter.getValue()))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ERR-001"));
        }
        verifyNoInteractions(embedding);
    }

    private void assertSearchUnavailable() throws Exception {
        mockMvc.perform(get("/api/v1/search/products").param("q", "product"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                .andExpect(header().string("Retry-After", "5"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(content().string(not(containsString("public-product-api-it"))));
    }

    private static ProductIndexDocument searchDocument(long id, long category, long brand, long sku,
            String title, String brandName, String price, boolean inStock) {
        var amount = new BigDecimal(price);
        return new ProductIndexDocument(Long.toString(id), "SEARCH-" + id, title, "subtitle", List.of(), "description",
                Long.toString(brand), brandName, Long.toString(category),
                category == CHILD_CATEGORY_ID ? List.of(Long.toString(ROOT_CATEGORY_ID), Long.toString(category))
                        : List.of(Long.toString(category)), List.of(),
                List.of(new ProductIndexDocument.SkuSummary(Long.toString(sku), "SKU-" + sku, amount, Map.of())),
                amount, amount, inStock, "ON_SALE", 1, LocalDateTime.of(2026, 10, 13, 10, 0), List.of(0.9, 0.1));
    }

    @Test
    void listFiltersCategoryDescendantsBrandPriceAndPaginates() throws Exception {
        mockMvc.perform(get("/api/v1/products")
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID))
                        .param("brand", "Alpha brand")
                        .param("sort", "price_desc")
                        .param("page", "2")
                        .param("size", "1")
                        .param("onSaleOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)));

        mockMvc.perform(get("/api/v1/products")
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID))
                        .param("brand", "Alpha brand")
                        .param("minPrice", "200.00")
                        .param("maxPrice", "900.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(CHILD_PRODUCT_ID)));
    }

    @Test
    void catalogPagingPreservesEligibilityFiltersMinimumPriceAndStableOrder() throws Exception {
        jdbcTemplate.update("UPDATE mall_product SET updated_at = '2026-10-01 00:00:00.000' WHERE id = ?", ROOT_PRODUCT_ID);
        jdbcTemplate.update("UPDATE mall_product SET updated_at = '2026-10-02 00:00:00.000' WHERE id = ?", CHILD_PRODUCT_ID);
        jdbcTemplate.update("UPDATE mall_product SET updated_at = '2026-10-03 00:00:00.000' WHERE id = ?", OTHER_PRODUCT_ID);
        mockMvc.perform(get("/api/v1/products").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(OTHER_PRODUCT_ID)));
        mockMvc.perform(get("/api/v1/products")
                        .param("categoryId", Long.toString(ROOT_CATEGORY_ID)).param("brand", "Alpha brand")
                        .param("page", "2").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(ROOT_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[0].price").value("199.00"));
        mockMvc.perform(get("/api/v1/products")
                        .param("minPrice", "200.00").param("maxPrice", "900.00")
                        .param("page", "2").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(CHILD_PRODUCT_ID)))
                .andExpect(jsonPath("$.data.items[0].price").value("899.00"));
        mockMvc.perform(get("/api/v1/products").param("page", "5").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void listRejectsSearchAndInvalidFilters() throws Exception {
        assertBadRequest("q", "headphones");
        assertBadRequest("categoryId", "not-an-id");
        assertBadRequest("minPrice", "-1");
        mockMvc.perform(get("/api/v1/products")
                        .param("minPrice", "10.00")
                        .param("maxPrice", "9.99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
        assertBadRequest("sort", "newest");
        assertBadRequest("page", "0");
        assertBadRequest("size", "101");
        assertBadRequest("onSaleOnly", "false");
    }

    private void assertBadRequest(String name, String value) throws Exception {
        mockMvc.perform(get("/api/v1/products").param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    private void insertCatalogFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES
                  (?, NULL, 'TEST_LIST_ROOT', 'Root category', 1, '/', 'ENABLED'),
                  (?, ?, 'TEST_LIST_CHILD', 'Child category', 2, ?, 'ENABLED'),
                  (?, NULL, 'TEST_LIST_OTHER', 'Other category', 1, '/', 'ENABLED'),
                  (?, NULL, 'TEST_LIST_DISABLED', 'Disabled category', 1, '/', 'DISABLED')
                """, ROOT_CATEGORY_ID, CHILD_CATEGORY_ID, ROOT_CATEGORY_ID,
                "/" + ROOT_CATEGORY_ID + "/", OTHER_CATEGORY_ID, DISABLED_CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_brand (id, brand_code, name, status)
                VALUES
                  (?, 'TEST_LIST_BRAND_A', 'Alpha brand', 'ENABLED'),
                  (?, 'TEST_LIST_BRAND_B', 'Beta brand', 'ENABLED')
                """, BRAND_A_ID, BRAND_B_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, 'product_list_operator', '$2a$12$test-only-unused-hash',
                        'Product list operator', 'ACTIVE')
                """, OPERATOR_ID);
        insertProduct(ROOT_PRODUCT_ID, "TEST-LIST-ROOT", ROOT_CATEGORY_ID, BRAND_A_ID,
                "Root product", "Root subtitle", "ON_SALE", false);
        insertProduct(CHILD_PRODUCT_ID, "TEST-LIST-CHILD", CHILD_CATEGORY_ID, BRAND_A_ID,
                "Child product", "Child subtitle", "ON_SALE", false);
        insertProduct(OTHER_PRODUCT_ID, "TEST-LIST-OTHER", OTHER_CATEGORY_ID, BRAND_B_ID,
                "Other product", null, "ON_SALE", false);
        insertProduct(OFF_SALE_PRODUCT_ID, "TEST-LIST-OFF", OTHER_CATEGORY_ID, BRAND_B_ID,
                "Off-sale product", null, "OFF_SALE", false);
        insertProduct(DELETED_PRODUCT_ID, "TEST-LIST-DELETED", OTHER_CATEGORY_ID, BRAND_B_ID,
                "Deleted product", null, "ON_SALE", true);
        insertProduct(DISABLED_SKU_PRODUCT_ID, "TEST-LIST-NO-SKU", OTHER_CATEGORY_ID, BRAND_B_ID,
                "Disabled SKU product", null, "ON_SALE", false);
        insertProduct(DISABLED_CATEGORY_PRODUCT_ID, "TEST-LIST-HIDDEN-CATEGORY",
                DISABLED_CATEGORY_ID, BRAND_B_ID, "Disabled category product", null,
                "ON_SALE", false);
    }

    private void insertProduct(long id, String number, long categoryId, long brandId,
            String title, String subtitle, String status, boolean deleted) {
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, brand_id, title, subtitle, status,
                   created_by, updated_by, deleted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, number, categoryId, brandId, title, subtitle, status,
                OPERATOR_ID, OPERATOR_ID,
                deleted ? java.sql.Timestamp.valueOf("2026-01-01 00:00:00") : null);
    }

    private void insertSkuFixtures() {
        insertSku(ROOT_SKU_ID, ROOT_PRODUCT_ID, "TEST-LIST-ROOT-SKU", "root", "199.00", "ENABLED", 0);
        insertSku(CHILD_SKU_ID, CHILD_PRODUCT_ID, "TEST-LIST-CHILD-SKU", "child-a", "899.00", "ENABLED", 0);
        insertSku(CHILD_SECOND_SKU_ID, CHILD_PRODUCT_ID, "TEST-LIST-CHILD-SKU-B", "child-b",
                "999.00", "ENABLED", 1);
        insertSku(OTHER_SKU_ID, OTHER_PRODUCT_ID, "TEST-LIST-OTHER-SKU", "other", "499.00", "ENABLED", 0);
        insertSku(9_740_024L, OFF_SALE_PRODUCT_ID, "TEST-LIST-OFF-SKU", "off", "50.00", "ENABLED", 0);
        insertSku(9_740_025L, DELETED_PRODUCT_ID, "TEST-LIST-DELETED-SKU", "deleted", "60.00", "ENABLED", 0);
        insertSku(9_740_026L, DISABLED_SKU_PRODUCT_ID, "TEST-LIST-DISABLED-SKU", "disabled",
                "70.00", "DISABLED", 0);
        insertSku(9_740_027L, DISABLED_CATEGORY_PRODUCT_ID, "TEST-LIST-HIDDEN-CATEGORY-SKU",
                "hidden-category", "80.00", "ENABLED", 0);
    }

    private void insertSku(long id, long productId, String code, String hashSeed,
            String price, String status, int sortOrder) {
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES (?, ?, ?, JSON_OBJECT(), UNHEX(SHA2(?, 256)), ?, ?, ?)
                """, id, productId, code, hashSeed, price, status, sortOrder);
    }

    private void insertMediaFixtures() {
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
                FAILED_FILE_ID, OPERATOR_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order)
                VALUES
                  (97400301, ?, ?, 'IMAGE', 0, 0),
                  (97400302, ?, ?, 'IMAGE', 1, 0),
                  (97400303, ?, ?, 'IMAGE', 1, 0)
                """, ROOT_PRODUCT_ID, ROOT_FILE_ID, CHILD_PRODUCT_ID, CHILD_FILE_ID,
                OTHER_PRODUCT_ID, FAILED_FILE_ID);
    }

    private void insertInventoryFixtures() {
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES (?, 'TEST_LIST_WH', 'List warehouse', 'ENABLED')
                """, WAREHOUSE_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty)
                VALUES (97400401, ?, ?, 5, 1)
                """, WAREHOUSE_ID, CHILD_SKU_ID);
    }

    private void deleteTestData() {
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id = 97400401");
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id = ?", WAREHOUSE_ID);
        jdbcTemplate.update("DELETE FROM mall_product_media WHERE id BETWEEN 97400301 AND 97400303");
        jdbcTemplate.update("DELETE FROM sys_file_object WHERE id IN (?, ?, ?)",
                ROOT_FILE_ID, CHILD_FILE_ID, FAILED_FILE_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id BETWEEN 9740020 AND 9740027");
        jdbcTemplate.update("DELETE FROM mall_product WHERE id BETWEEN 9740010 AND 9740016");
        jdbcTemplate.update("DELETE FROM mall_brand WHERE id IN (?, ?)", BRAND_A_ID, BRAND_B_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CHILD_CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id IN (?, ?, ?)",
                ROOT_CATEGORY_ID, OTHER_CATEGORY_ID, DISABLED_CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", OPERATOR_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
