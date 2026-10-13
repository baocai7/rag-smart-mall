package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.time.Duration;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Verifies the product mapping and alias contract against a disposable ES container. */
@Testcontainers
class ProductSearchIndexProvisionerIT {

    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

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
    void createsIkMappingAndPublishesReadAlias() throws Exception {
        ProductSearchIndexProvisioner provisioner = provisioner("product-contract");
        var contract = provisioner.provision();
        var mapping = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName())).getMapping();
        assertEquals("strict", mapping.get("dynamic"));
        @SuppressWarnings("unchecked")
        var fields = (java.util.Map<String, Object>) mapping.get("properties");
        @SuppressWarnings("unchecked")
        var embedding = (java.util.Map<String, Object>) fields.get("embedding");
        assertEquals(2, embedding.get("dims"));
        @SuppressWarnings("unchecked")
        var title = (java.util.Map<String, Object>) fields.get("title");
        assertEquals("ik_smart", title.get("analyzer"));

        provisioner.switchReadAlias(null);
        assertTrue(client.indices().existsAlias(request -> request.name(contract.readAlias())).value());
        var analyzed = client.indices().analyze(request -> request.index(contract.physicalIndexName())
                .analyzer("ik_smart").text("智能购物商城商品"));
        assertTrue(analyzed.tokens().stream().anyMatch(token -> "购物".equals(token.token())));
    }

    private static ProductSearchIndexProvisioner provisioner(String prefix) {
        return new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", prefix),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
    }

    @Test
    void immutableMappingRequiresNewVersionAndAliasSwitchRetainsOldIndex() throws Exception {
        var first = provisioner("product-rebuild");
        var old = first.switchReadAlias(null);
        assertThrows(IllegalStateException.class, () -> new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "product-rebuild"),
                new ProductSearchIndexProperties(1, 3, "ik_smart")).provision());
        var second = new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "product-rebuild"),
                new ProductSearchIndexProperties(2, 3, "ik_smart"));
        var next = second.switchReadAlias(old.physicalIndexName());
        assertTrue(client.indices().exists(request -> request.index(old.physicalIndexName())).value());
        assertFalse(client.indices().existsAlias(request -> request.index(old.physicalIndexName())
                .name(old.readAlias())).value());
        assertTrue(client.indices().existsAlias(request -> request.index(next.physicalIndexName())
                .name(next.readAlias())).value());
    }

    @Test
    void changingTokenizerRequiresNewPhysicalIndexAndRetainsTheOldOne() throws Exception {
        var deployment = new DeploymentResourceProperties("test", "test", "test", "product-tokenizer-it");
        var old = new ProductSearchIndexProvisioner(operations, deployment,
                new ProductSearchIndexProperties(1, 2, "ik_smart")).switchReadAlias(null);
        assertThrows(IllegalStateException.class, () -> new ProductSearchIndexProvisioner(operations, deployment,
                new ProductSearchIndexProperties(1, 2, null)).provision());
        var next = new ProductSearchIndexProvisioner(operations, deployment,
                new ProductSearchIndexProperties(2, 2, null)).provision();
        var fields = client.indices().getMapping(request -> request.index(next.physicalIndexName()))
                .result().get(next.physicalIndexName()).mappings().properties();
        assertEquals("ik_max_word", fields.get("title").text().analyzer());
        assertEquals("ik_smart", fields.get("title").text().searchAnalyzer());
        assertTrue(client.indices().exists(request -> request.index(old.physicalIndexName())).value());
        assertFalse(client.indices().existsAlias(request -> request.index(next.physicalIndexName())
                .name(next.readAlias())).value());
    }
}
