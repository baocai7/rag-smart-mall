package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.application.KnowledgeIndexingService;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeIndexStore;
import com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeSearchStore;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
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

/** Synthetic vectors validate the published knowledge read alias; no provider is called. */
@Testcontainers
class KnowledgeSearchStoreIT {

    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static RestClientTransport transport;
    private static ElasticsearchClient client;
    private static ElasticsearchTemplate operations;

    @BeforeAll
    static void connect() {
        transport = new RestClientTransport(RestClient.builder(
                new HttpHost(ES.getHost(), ES.getMappedPort(9200))).build(), new JacksonJsonpMapper());
        client = new ElasticsearchClient(transport);
        operations = new ElasticsearchTemplate(client);
    }

    @AfterAll
    static void close() throws Exception {
        if (transport != null) {
            transport.close();
        }
    }

    @Test
    void searchesPublishedAliasWithVersionAndProductFiltersOnBothRoutes() {
        KnowledgeSearchIndexProvisioner provisioner = provisioner();
        KnowledgeSearchIndexContract contract = provisioner.provision();
        var writer = new ElasticsearchKnowledgeIndexStore(client);
        var indexing = new KnowledgeIndexingService(provisioner, writer);
        indexing.writeAndVerify(List.of(
                document("2", "3", 1, "售后政策支持七天无理由", 0.9, 0.1),
                document("2", "3", 2, "连接方式支持蓝牙", 0.8, 0.2)));
        indexing.writeAndVerify(List.of(document("3", "4", 1, "另一商品说明", 0.1, 0.9)));
        indexing.writeAndVerify(List.of(document("4", null, 1, "通用退换货说明", 0.7, 0.3)));
        provisioner.switchReadAlias(null);

        var store = new ElasticsearchKnowledgeSearchStore(client);
        var keyword = store.search(contract, KnowledgeSearchQuery.keyword("售后", "1", "3",
                List.of("2"), 10));
        var vector = store.search(contract, KnowledgeSearchQuery.vector(List.of(0.9, 0.1), null, "3",
                List.of("2", "3", "4"), 10));

        assertThat(keyword.items()).extracting(item -> item.chunkId()).containsExactly("2:1");
        assertThat(vector.items()).extracting(item -> item.chunkId()).containsExactly("2:1", "2:2", "4:1");
        assertThat(keyword.items()).allMatch(item -> item.sourceId().equals("1")
                && item.productId().equals("3"));
        assertThat(vector.items()).allMatch(item -> item.retriever()
                == com.example.smartmall.search.domain.KnowledgeSearchRetriever.KNN);
    }

    @Test
    void activeVersionWhiteListCannotReadUnpublishedPhysicalDocuments() {
        KnowledgeSearchIndexProvisioner provisioner = provisioner();
        KnowledgeSearchIndexContract contract = provisioner.provision();
        new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client))
                .writeAndVerify(List.of(document("2", "3", 1, "只有版本二可见", 0.9, 0.1)));
        provisioner.switchReadAlias(null);

        var result = new ElasticsearchKnowledgeSearchStore(client).search(contract,
                KnowledgeSearchQuery.keyword("版本", "1", "3", List.of("999"), 10));

        assertThat(result.items()).isEmpty();
    }

    @Test
    void missingReadAliasFailsWithoutReadingPhysicalIndex() {
        KnowledgeSearchIndexProvisioner provisioner = provisioner();
        KnowledgeSearchIndexContract contract = provisioner.provision();
        new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client))
                .writeAndVerify(List.of(document("2", "3", 1, "尚未发布的物理索引", 0.9, 0.1)));

        assertThatThrownBy(() -> new ElasticsearchKnowledgeSearchStore(client).search(contract,
                KnowledgeSearchQuery.keyword("物理", "1", "3", List.of("2"), 10)))
                .isInstanceOf(KnowledgeSearchUnavailableException.class)
                .hasMessage("Knowledge search is temporarily unavailable.");
    }

    private static KnowledgeSearchIndexProvisioner provisioner() {
        return new KnowledgeSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test",
                        "knowledge-search-it-" + SEQUENCE.incrementAndGet()),
                new KnowledgeSearchIndexProperties(1, 2, "ik_smart"));
    }

    private static KnowledgeIndexDocument document(String version, String product, int chunk,
            String content, double first, double second) {
        return new KnowledgeIndexDocument("1", version, product, chunk, 1, 1,
                KnowledgeIndexDocument.sha256(content), content, List.of(first, second));
    }
}
