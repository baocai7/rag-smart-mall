package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ElasticsearchProductSearchStore;
import java.time.Duration;
import java.util.List;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

class ElasticsearchProcessOutageIT {

    @Test
    void processUnavailableFailsClosedWithoutFallingBackToMySql() throws Exception {
        try (GenericContainer<?> es = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
                .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
                .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
                .waitingFor(Wait.forHttp("/").forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(2)))) {
            es.start();
            try (RestClientTransport transport = new RestClientTransport(
                    RestClient.builder(new HttpHost(es.getHost(), es.getMappedPort(9200))).build(),
                    new JacksonJsonpMapper())) {
                ElasticsearchClient client = new ElasticsearchClient(transport);
                client.info();
                es.stop();
                assertThatThrownBy(() -> new ElasticsearchProductSearchStore(client).search(
                        new ProductSearchIndexContract("unavailable-it", 1, 2),
                        new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20, List.of())))
                        .isInstanceOf(ProductSearchUnavailableException.class)
                        .hasMessage("Product search is temporarily unavailable.");
            }
        }
    }
}
