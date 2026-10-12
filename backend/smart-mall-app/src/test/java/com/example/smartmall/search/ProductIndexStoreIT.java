package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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

/** Verifies durable tombstones and strict version protection against delayed events. */
@Testcontainers
class ProductIndexStoreIT {

    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    private static RestClientTransport transport;
    private static ElasticsearchClient client;

    @BeforeAll
    static void connect() {
        transport = new RestClientTransport(RestClient.builder(
                new HttpHost(ES.getHost(), ES.getMappedPort(9200))).build(), new JacksonJsonpMapper());
        client = new ElasticsearchClient(transport);
    }

    @AfterAll
    static void close() throws Exception {
        if (transport != null) {
            transport.close();
        }
    }

    @Test
    void delayedOlderUpsertAndDeleteCannotOverwriteNewerVersion() throws Exception {
        ProductSearchIndexProvisioner provisioner = new ProductSearchIndexProvisioner(
                new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-store-it"),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
        var contract = provisioner.provision();
        var store = new ElasticsearchProductIndexStore(client);

        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(5, "新标题")));
        assertEquals(WriteOutcome.REPLAYED, store.upsert(contract, document(5, "新标题")));
        assertThrows(IllegalStateException.class, () -> store.upsert(contract, document(5, "同版本被篡改")));
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(6, "更新标题")));
        assertEquals(WriteOutcome.STALE, store.upsert(contract, document(5, "旧标题")));
        assertEquals("更新标题", client.get(request -> request.index(contract.physicalIndexName())
                .id("100"), Map.class).source().get("title"));

        assertEquals(WriteOutcome.APPLIED, store.delete(contract, "100", 7));
        assertEquals(WriteOutcome.STALE, store.upsert(contract, document(6, "再次旧标题")));
        assertEquals(WriteOutcome.REPLAYED, store.delete(contract, "100", 7));
        assertEquals("OFF_SALE", client.get(request -> request.index(contract.physicalIndexName()).id("100"),
                Map.class).source().get("status"));
        assertEquals(0, client.count(request -> request.index(contract.physicalIndexName())
                .query(query -> query.term(term -> term.field("status").value("ON_SALE")))).count());
        provisioner.switchReadAlias(null);
        assertEquals(0, client.count(request -> request.index(contract.readAlias())).count());
        assertTrue(client.indices().exists(request -> request.index(contract.physicalIndexName())).value());
    }

    @Test
    void mapsInitialMysqlVersionAndAllowsLaterRepublish() throws Exception {
        var provisioner = new ProductSearchIndexProvisioner(new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-zero-it"),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
        var contract = provisioner.provision();
        var store = new ElasticsearchProductIndexStore(client);
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(0, "首次上架")));
        assertEquals(WriteOutcome.REPLAYED, store.upsert(contract, document(0, "首次上架")));
        assertEquals(WriteOutcome.APPLIED, store.delete(contract, "100", 1));
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(2, "重新上架")));
        assertEquals(WriteOutcome.STALE, store.delete(contract, "100", 1));
        provisioner.switchReadAlias(null);
        assertEquals(1, client.count(request -> request.index(contract.readAlias())).count());
    }

    @Test
    void invalidDimensionFailsBeforeWriting() throws Exception {
        var provisioner = new ProductSearchIndexProvisioner(new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-dims-it"),
                new ProductSearchIndexProperties(1, 3, "ik_smart"));
        var contract = provisioner.provision();
        assertThrows(IllegalArgumentException.class,
                () -> new ElasticsearchProductIndexStore(client).upsert(contract, document(1, "非法维度")));
        assertEquals(0, client.count(request -> request.index(contract.physicalIndexName())).count());
    }

    private static ProductIndexDocument document(long version, String title) {
        return new ProductIndexDocument("100", "P-100", title, "副标题", List.of("卖点"), "说明",
                "9", "品牌", "7", List.of("7"), List.of(), List.of(
                new ProductIndexDocument.SkuSummary("200", "SKU-200", new BigDecimal("99.00"), Map.of())),
                new BigDecimal("99.00"), new BigDecimal("99.00"), true, "ON_SALE", version,
                LocalDateTime.of(2026, 10, 12, 12, 0), List.of(0.1, 0.2));
    }
}
