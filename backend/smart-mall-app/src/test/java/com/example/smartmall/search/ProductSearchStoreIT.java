package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.application.HybridProductSearchService;
import com.example.smartmall.search.domain.HybridProductSearchQuery;
import com.example.smartmall.search.domain.HybridProductSearchResult;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchSort;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
import com.example.smartmall.search.infrastructure.ElasticsearchProductSearchStore;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Executors;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Synthetic vectors validate the search read model; no external model is called. */
@Testcontainers
class ProductSearchStoreIT {
    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static RestClientTransport transport;
    private static ElasticsearchClient client;

    @BeforeAll
    static void connect() {
        transport = new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(), ES.getMappedPort(9200)))
                .build(), new JacksonJsonpMapper());
        client = new ElasticsearchClient(transport);
    }

    @AfterAll
    static void close() throws Exception {
        if (transport != null) {
            transport.close();
        }
    }

    @Test
    void bm25SearchAppliesPublishedAliasAndStructuredFilters() {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var writer = new ElasticsearchProductIndexStore(client);
        writer.upsert(contract, document("100", "无线耳机", "7", "9", true, 0.1, 0.2));
        writer.upsert(contract, document("101", "有线耳机", "8", "9", false, 0.2, 0.1));
        provisioner.switchReadAlias(null);
        var result = new ElasticsearchProductSearchStore(client).search(contract,
                new ProductSearchQuery("耳机", "1", "9", new BigDecimal("50"), new BigDecimal("120"), true,
                        1, 20, List.of()));
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.totalIsExact()).isTrue();
        assertThat(result.items()).extracting(item -> item.productId()).containsExactly("100");
        var search = new ElasticsearchProductSearchStore(client);
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, new BigDecimal("98"), false, 1, 20, List.of())).items()).isEmpty();
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, "8",
                null, null, false, 1, 20, List.of())).items()).isEmpty();
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 1, 20, List.of(), ProductSearchSort.RELEVANCE, "品牌")).total()).isEqualTo(2);
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 1, 20, List.of(), ProductSearchSort.RELEVANCE, "不存在的品牌")).items()).isEmpty();
        writer.delete(contract, "100", 2);
        assertThat(search.search(contract, new ProductSearchQuery("耳机", "1", null,
                null, null, true, 1, 20, List.of())).items()).isEmpty();
    }

    @Test
    void knnSearchUsesTheSameOnSaleAndStockFilters() {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var writer = new ElasticsearchProductIndexStore(client);
        writer.upsert(contract, document("200", "蓝牙音箱", "10", "11", true, 0.9, 0.1));
        writer.upsert(contract, document("201", "蓝牙音箱停产", "10", "11", false, 0.1, 0.9));
        provisioner.switchReadAlias(null);
        var result = new ElasticsearchProductSearchStore(client).search(contract,
                new ProductSearchQuery("", "1", "11", new BigDecimal("99"), new BigDecimal("99"), true,
                        1, 20, List.of(0.9, 0.1)));
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.totalIsExact()).isFalse();
        assertThat(result.items()).extracting(item -> item.productId()).containsExactly("200");
    }

    @Test
    void keywordAndVectorPagesKeepStableTotalsAndDistinctItems() {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var writer = new ElasticsearchProductIndexStore(client);
        for (int id = 300; id < 303; id++) {
            writer.upsert(contract, document(Integer.toString(id), "无线耳机", "7", "9", true, 0.1, 0.2));
        }
        provisioner.switchReadAlias(null);
        var search = new ElasticsearchProductSearchStore(client);
        var first = search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 1, 1, List.of()));
        var second = search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 2, 1, List.of()));
        assertThat(first.total()).isEqualTo(3);
        assertThat(second.total()).isEqualTo(3);
        assertThat(first.items().getFirst().productId()).isEqualTo("300");
        assertThat(second.items().getFirst().productId()).isEqualTo("301");
        var vectors = search.search(contract, new ProductSearchQuery("", null, null,
                null, null, false, 2, 1, List.of(0.1, 0.2)));
        assertThat(vectors.total()).isEqualTo(3);
        assertThat(vectors.items().getFirst().productId()).isEqualTo("301");
    }

    @Test
    void hybridOrchestrationFusesRealKeywordAndKnnResultsFromThePublishedAlias() throws Exception {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var writer = new ElasticsearchProductIndexStore(client);
        writer.upsert(contract, document("500", "无线耳机", "7", "9", true, 0.9, 0.1));
        writer.upsert(contract, document("501", "有线耳机", "7", "9", true, 0.1, 0.9));
        writer.upsert(contract, document("502", "降噪头戴设备", "7", "9", true, 0.8, 0.2));
        writer.upsert(contract, document("503", "无线耳机无货", "7", "9", false, 0.9, 0.1));
        provisioner.switchReadAlias(null);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var service = new HybridProductSearchService(new ElasticsearchProductSearchStore(client),
                    texts -> List.of(new EmbeddingVector(0, List.of(0.9, 0.1))), executor,
                    new ProductSearchExecutionProperties(Duration.ofSeconds(4), 2, 2));
            var result = service.search(contract, new HybridProductSearchQuery("耳机", "1", "9",
                    new BigDecimal("99"), new BigDecimal("99"), true, 1, 20));
            assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.HYBRID);
            assertThat(result.bm25Total()).isEqualTo(2);
            assertThat(result.candidateTotal()).isEqualTo(3);
            assertThat(result.items()).extracting(hit -> hit.product().productId())
                    .containsExactlyInAnyOrder("500", "501", "502");
            assertThat(result.items().getFirst().product().productId()).isEqualTo("500");
            assertThat(result.items().getFirst().contributions()).hasSize(2);
            assertThat(result.totalIsExact()).isFalse();
        }
    }

    @Test
    void keywordPriceOrderUsesMinimumPriceOverTheWholeMatchSetBeforePagination() {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var writer = new ElasticsearchProductIndexStore(client);
        writer.upsert(contract, document("600", "无线耳机", "7", "9", true, 0.9, 0.1,
                new BigDecimal("120.00")));
        writer.upsert(contract, document("601", "无线耳机", "7", "9", true, 0.9, 0.1,
                new BigDecimal("50.00")));
        writer.upsert(contract, document("602", "无线耳机", "7", "9", true, 0.9, 0.1,
                new BigDecimal("50.00")));
        provisioner.switchReadAlias(null);
        var store = new ElasticsearchProductSearchStore(client);
        var first = store.search(contract, new ProductSearchQuery("耳机", null, null, null, null,
                false, 1, 1, List.of(), ProductSearchSort.PRICE_ASC));
        var second = store.search(contract, new ProductSearchQuery("耳机", null, null, null, null,
                false, 2, 1, List.of(), ProductSearchSort.PRICE_ASC));
        var descending = store.search(contract, new ProductSearchQuery("耳机", null, null, null, null,
                false, 1, 20, List.of(), ProductSearchSort.PRICE_DESC));
        assertThat(first.total()).isEqualTo(3).isEqualTo(second.total());
        assertThat(first.totalIsExact()).isTrue();
        assertThat(first.items().getFirst().productId()).isEqualTo("601");
        assertThat(second.items().getFirst().productId()).isEqualTo("602");
        assertThat(first.items().getFirst().priceMin()).isEqualByComparingTo("50.00");
        assertThat(descending.items()).extracting(item -> item.productId()).containsExactly("600", "601", "602");
    }

    @Test
    void missingReadAliasFailsWithoutReadingUnpublishedPhysicalIndex() {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        new ElasticsearchProductIndexStore(client).upsert(contract,
                document("400", "无线耳机", "7", "9", true, 0.1, 0.2));
        assertThatThrownBy(() -> new ElasticsearchProductSearchStore(client).search(contract,
                new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20, List.of())))
                .isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.");
    }

    private static ProductSearchIndexProvisioner provisioner() {
        return new ProductSearchIndexProvisioner(new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-search-it-" + SEQUENCE.incrementAndGet()),
                new ProductSearchIndexProperties(1, 2, null));
    }

    private static ProductIndexDocument document(String id, String title, String category, String brand,
            boolean stock, double first, double second) {
        return document(id, title, category, brand, stock, first, second, new BigDecimal("99.00"));
    }

    private static ProductIndexDocument document(String id, String title, String category, String brand,
            boolean stock, double first, double second, BigDecimal price) {
        return new ProductIndexDocument(id, "P-" + id, title, "副标题", List.of("高品质"), "商品说明",
                brand, "品牌", category, List.of("1", category), List.of(), List.of(new ProductIndexDocument.SkuSummary(
                        id, "SKU-" + id, price, Map.of())), price,
                price, stock, "ON_SALE", 1, LocalDateTime.of(2026, 10, 12, 12, 0),
                List.of(first, second));
    }
}
