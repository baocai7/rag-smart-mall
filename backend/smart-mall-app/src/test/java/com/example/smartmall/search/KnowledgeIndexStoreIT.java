package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.Refresh;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.application.KnowledgeIndexingService;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeIndexStore;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Synthetic vectors verify the ES pipeline only; these are not real provider acceptance tests. */
@Testcontainers
class KnowledgeIndexStoreIT {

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
        transport = new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(),
                ES.getMappedPort(9200))).build(), new JacksonJsonpMapper());
        client = new ElasticsearchClient(transport);
        operations = new ElasticsearchTemplate(client);
    }

    @AfterAll
    static void close() throws Exception { if (transport != null) { transport.close(); } }

    @Test
    void writesMultipleBatchesAndReplaysWithoutDuplicatesOrPublishing() throws Exception {
        var provisioner = provisioner();
        var service = new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client));
        var documents = IntStream.rangeClosed(1, 205).mapToObj(KnowledgeIndexStoreIT::document).toList();
        var first = service.writeAndVerify(documents);
        assertEquals(first, service.writeAndVerify(documents));
        assertEquals(205, client.count(request -> request.index(first.physicalIndex())).count());
        assertFalse(client.indices().existsAlias(request -> request.name(provisioner.configuredContract().readAlias())).value());
    }

    @Test
    void chineseBm25AndKnnCanReadVerifiedPhysicalIndex() throws Exception {
        var provisioner = provisioner();
        var store = new ElasticsearchKnowledgeIndexStore(client);
        var write = new KnowledgeIndexingService(provisioner, store).writeAndVerify(List.of(document(1)));
        var keywords = client.search(request -> request.index(write.physicalIndex())
                .query(query -> query.match(match -> match.field("content").query("售后"))), JsonNode.class);
        assertEquals(1, keywords.hits().hits().size());
        var vectors = client.search(request -> request.index(write.physicalIndex()).knn(knn -> knn
                .field("embedding").queryVector(List.of(0.1f, 0.2f)).k(1).numCandidates(10)), JsonNode.class);
        assertEquals("2:1", vectors.hits().hits().getFirst().id());
    }

    @Test
    void immutableIdConflictWithDifferentContentFailsVerificationWithoutOverwriting() throws Exception {
        var provisioner = provisioner();
        var service = new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client));
        var write = service.writeAndVerify(List.of(document(1)));
        String replacement = "不应该覆盖原始知识";
        var changed = new KnowledgeIndexDocument("1", "2", "3", 1, 1, 1,
                KnowledgeIndexDocument.sha256(replacement), replacement, List.of(0.1, 0.2));
        assertThrows(IllegalStateException.class, () -> service.writeAndVerify(List.of(changed)));
        assertEquals(document(1).content(), client.get(request -> request.index(write.physicalIndex())
                .id("2:1"), JsonNode.class).source().path("content").textValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"contentHash", "content", "pageFrom", "sourceId", "embedding"})
    void rejectsReadBackCorruption(String field) throws Exception {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var store = new ElasticsearchKnowledgeIndexStore(client);
        var snapshot = new KnowledgeIndexSnapshot(List.of(document(1)));
        store.write(contract, snapshot);
        Object value = switch (field) {
            case "pageFrom" -> 9;
            case "embedding" -> List.of(0.3, 0.4);
            default -> "tampered";
        };
        client.update(request -> request.index(contract.physicalIndexName()).id("2:1")
                .doc(Map.of(field, value)).refresh(Refresh.True), JsonNode.class);
        assertThrows(IllegalStateException.class, () -> store.verify(contract, snapshot));
    }

    @Test
    void rejectsMissingAndExtraVersionChunks() throws Exception {
        var provisioner = provisioner();
        var contract = provisioner.provision();
        var store = new ElasticsearchKnowledgeIndexStore(client);
        store.write(contract, new KnowledgeIndexSnapshot(List.of(document(1), document(2))));
        assertThrows(IllegalStateException.class,
                () -> store.verify(contract, new KnowledgeIndexSnapshot(List.of(document(1)))));
        client.delete(request -> request.index(contract.physicalIndexName()).id("2:2").refresh(Refresh.True));
        assertThrows(IllegalStateException.class, () -> store.verify(contract,
                new KnowledgeIndexSnapshot(List.of(document(1), document(2)))));
    }

    @Test
    void wrongDimensionFailsBeforeCreatingIndex() throws Exception {
        var provisioner = provisioner();
        String content = "商品说明";
        var invalid = new KnowledgeIndexDocument("1", "2", null, 1, null, null,
                KnowledgeIndexDocument.sha256(content), content, List.of(0.1));
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexingService(provisioner,
                new ElasticsearchKnowledgeIndexStore(client)).writeAndVerify(List.of(invalid)));
        assertFalse(client.indices().exists(request -> request.index(provisioner.configuredContract()
                .physicalIndexName())).value());
    }

    @Test
    void optionalProductAndPagesAreSupported() {
        var provisioner = provisioner();
        var original = document(1);
        var doc = new KnowledgeIndexDocument("1", "2", null, 1, null, null,
                original.contentHash(), original.content(), original.embedding());
        assertEquals(1, new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client))
                .writeAndVerify(List.of(doc)).chunkCount());
    }

    private static KnowledgeSearchIndexProvisioner provisioner() {
        return new KnowledgeSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "bulk-it-" + SEQUENCE.incrementAndGet()),
                new KnowledgeSearchIndexProperties(1, 2, "ik_smart"));
    }

    private static KnowledgeIndexDocument document(int no) {
        String content = "智能商城商品售后政策说明 " + no;
        return new KnowledgeIndexDocument("1", "2", "3", no, 1, 1,
                KnowledgeIndexDocument.sha256(content), content, List.of(0.1, 0.2));
    }
}
