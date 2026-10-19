package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import java.time.Duration;
import java.util.Map;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** All indices live in a disposable container, never the developer's existing ES volume. */
@Testcontainers
class KnowledgeSearchIndexProvisionerIT {

    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>(
            "docker.elastic.co/elasticsearch/elasticsearch:8.15.3")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    private static RestClientTransport transport;
    private static ElasticsearchTemplate operations;

    @BeforeAll
    static void connect() {
        RestClient rest = RestClient.builder(new HttpHost(ES.getHost(), ES.getMappedPort(9200))).build();
        transport = new RestClientTransport(rest, new JacksonJsonpMapper());
        operations = new ElasticsearchTemplate(new ElasticsearchClient(transport));
    }

    @AfterAll
    static void close() throws Exception {
        if (transport != null) {
            transport.close();
        }
    }

    @Test
    void createsAndReusesRealMappingWithoutPublishingAlias() throws Exception {
        var provisioner = provisioner("mapping-valid", 1, 2, "standard");
        var contract = provisioner.provision();
        assertEquals(contract, provisioner.provision());
        var indices = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        assertTrue(indices.exists());
        assertTrue(!new ElasticsearchClient(transport).indices()
                .existsAlias(request -> request.name(contract.readAlias())).value());
    }

    @Test
    void rejectsDimensionChangeAndAllowsNewPhysicalVersion() {
        var first = provisioner("mapping-dims", 1, 2, "standard").provision();
        assertThrows(IllegalStateException.class,
                () -> provisioner("mapping-dims", 1, 3, "standard").provision());
        var second = provisioner("mapping-dims", 2, 3, "standard").provision();
        assertTrue(operations.indexOps(IndexCoordinates.of(first.physicalIndexName())).exists());
        assertEquals(2, second.version());
    }

    @Test
    void rejectsDifferentConfiguredAnalyzer() {
        provisioner("mapping-analyzer", 1, 2, "standard").provision();
        assertThrows(IllegalStateException.class,
                () -> provisioner("mapping-analyzer", 1, 2, "whitespace").provision());
    }

    @Test
    void initializesMissingAliasAndRefusesPerDocumentGenerationReplacement() {
        var first = provisioner("worker-alias", 1, 2, "standard");
        var contract = first.provision();
        assertEquals(contract, first.ensureReadAlias(contract.physicalIndexName()));
        assertEquals(contract, first.ensureReadAlias(contract.physicalIndexName()));
        var next = provisioner("worker-alias", 2, 2, "standard");
        var nextContract = next.provision();
        assertThrows(IllegalStateException.class,
                () -> next.ensureReadAlias(nextContract.physicalIndexName()));
        assertEquals(java.util.Set.of(contract.physicalIndexName()),
                operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()))
                        .getAliases(contract.readAlias()).keySet());
    }

    @Test
    void publicationReadBackValidatesProvenanceAndRejectsTamperedContent() throws Exception {
        var provisioner = provisioner("publication-gate", 1, 2, "standard");
        var contract = provisioner.provision();
        var client = new ElasticsearchClient(transport);
        var store = new com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeIndexStore(client);
        String content = "test knowledge content";
        String hash = com.example.smartmall.search.domain.KnowledgeIndexDocument.sha256(content);
        var document = new com.example.smartmall.search.domain.KnowledgeIndexDocument("11", "22", null,
                1, 1, 1, hash, content, java.util.List.of(0.1, 0.2));
        var snapshot = new com.example.smartmall.search.domain.KnowledgeIndexSnapshot(java.util.List.of(document));
        store.write(contract, snapshot);
        store.verify(contract, snapshot);
        provisioner.ensureReadAlias(contract.physicalIndexName());
        var verifier = new com.example.smartmall.search.application.KnowledgeVersionIndexVerificationAdapter(client, operations, provisioner);
        var facts = java.util.List.of(new com.example.smartmall.shared.indexing.KnowledgeChunkProvenance(1, "22:1", hash, 1, 1));
        assertTrue(verifier.verify("11", "22", 1, facts));
        org.junit.jupiter.api.Assertions.assertFalse(verifier.verify("wrong-source", "22", 1, facts));
        org.junit.jupiter.api.Assertions.assertFalse(verifier.verify("11", "22", 2, facts));
        client.index(request -> request.index(contract.physicalIndexName()).id("22:1").document(Map.of(
                "chunkId", "22:1", "sourceId", "11", "versionId", "22", "contentHash", hash,
                "pageFrom", 1, "pageTo", 1, "content", "tampered", "embedding", java.util.List.of(0.1, 0.2))));
        org.junit.jupiter.api.Assertions.assertFalse(verifier.verify("11", "22", 1, facts));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "dynamic", "similarity", "hnsw", "metadata", "search-analyzer"})
    void rejectsMalformedExistingMappingAndRetainsIt(String defect) {
        String prefix = "mapping-defect-" + defect;
        var contract = provisioner(prefix, 1, 2, "standard").provision();
        Map<String, Object> original = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()))
                .getMapping();
        Document broken = Document.from(original);
        @SuppressWarnings("unchecked")
        Map<String, Object> fields = (Map<String, Object>) broken.get("properties");
        switch (defect) {
            case "missing" -> fields.remove("contentHash");
            case "dynamic" -> broken.put("dynamic", "true");
            case "similarity" -> fields.put("embedding", Map.of("type", "dense_vector", "dims", 2,
                    "index", true, "similarity", "dot_product"));
            case "hnsw" -> fields.put("embedding", Map.of("type", "dense_vector", "dims", 2,
                    "index", true, "similarity", "cosine", "index_options",
                    Map.of("type", "hnsw", "m", 32, "ef_construction", 100)));
            case "metadata" -> fields.put("sourceId", Map.of("type", "text"));
            case "search-analyzer" -> fields.put("content", Map.of("type", "text",
                    "analyzer", "standard", "search_analyzer", "whitespace"));
            default -> throw new IllegalArgumentException("Unknown test defect");
        }
        // A separate index version represents an incompatible index already on the server.
        String badIndex = prefix + "_knowledge_chunk_v2";
        assertTrue(operations.indexOps(IndexCoordinates.of(badIndex)).create(Map.of(
                "number_of_shards", 1, "number_of_replicas", 0), broken));
        assertThrows(IllegalStateException.class,
                () -> provisioner(prefix, 2, 2, "standard").provision());
        assertTrue(operations.indexOps(IndexCoordinates.of(badIndex)).exists());
    }

    private static KnowledgeSearchIndexProvisioner provisioner(String prefix, int version,
            int dimensions, String analyzer) {
        return new KnowledgeSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", prefix),
                new KnowledgeSearchIndexProperties(version, dimensions, analyzer));
    }
}
