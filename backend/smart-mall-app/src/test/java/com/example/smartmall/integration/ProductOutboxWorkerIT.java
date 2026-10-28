package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.catalog.application.ProductSearchVersionService;
import com.example.smartmall.catalog.infrastructure.JdbcBrandRepository;
import com.example.smartmall.catalog.infrastructure.JdbcCategoryRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductAdministrationRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductIndexAttributeRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductProjectionStateRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductSearchVersionRepository;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.application.ProductIndexAssembler;
import com.example.smartmall.search.application.ProductIndexingService;
import com.example.smartmall.search.application.ProductOutboxCompletionService;
import com.example.smartmall.search.application.ProductOutboxLeaseService;
import com.example.smartmall.search.application.ProductOutboxWorkerService;
import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
import com.example.smartmall.search.infrastructure.JdbcProductOutboxRepository;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real MySQL + ES/IK; synthetic test vectors never reach developer indices or model APIs. */
@Testcontainers
class ProductOutboxWorkerIT {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("product_worker_it").withUsername("worker_test").withPassword("test_password");
    @Container
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    private static JdbcTemplate jdbc;
    private static DataSourceTransactionManager tx;
    private static RestClientTransport transport;
    private static ElasticsearchClient es;
    private static CatalogProductIndexQueryService catalog;
    private static ProductOutboxLeaseService leases;
    private static ProductOutboxCompletionService completion;
    private static ProductSearchIndexProvisioner provisioner;

    @BeforeAll
    static void setup() throws Exception {
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .placeholderReplacement(false).cleanDisabled(true).load().migrate();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
        }
        jdbc = new JdbcTemplate(dataSource);
        tx = new DataSourceTransactionManager(dataSource);
        catalog = transactional(new CatalogProductIndexQueryService(new JdbcProductAdministrationRepository(jdbc,
                new ObjectMapper()), new JdbcCategoryRepository(jdbc), new JdbcBrandRepository(jdbc),
                new JdbcProductIndexAttributeRepository(jdbc), new JdbcProductProjectionStateRepository(jdbc)));
        var repository = new JdbcProductOutboxRepository(jdbc);
        leases = transactional(new ProductOutboxLeaseService(repository));
        completion = transactional(new ProductOutboxCompletionService(repository,
                transactional(new ProductSearchVersionService(new JdbcProductSearchVersionRepository(jdbc)))));
        transport = new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(), ES.getMappedPort(9200)))
                .build(), new JacksonJsonpMapper());
        es = new ElasticsearchClient(transport);
        provisioner = new ProductSearchIndexProvisioner(new ElasticsearchTemplate(es),
                new DeploymentResourceProperties("test", "test", "test", "product-worker-it"),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
        provisioner.provision();
    }

    @AfterAll
    static void close() throws Exception { if (transport != null) transport.close(); }

    @BeforeEach
    void reset() throws Exception {
        jdbc.update("DELETE FROM ops_index_job");
        jdbc.update("UPDATE ops_outbox_event SET status = 'PUBLISHED', retry_count = 0, lease_owner = NULL, "
                + "lease_token = NULL, lease_until = NULL, heartbeat_at = NULL");
        jdbc.update("UPDATE ops_outbox_event SET status = 'NEW', aggregate_version = 2, event_type = 'PRODUCT_UPSERT' "
                + "WHERE id = 88070001");
        jdbc.update("UPDATE mall_product SET version = 2, search_version = 0, status = 'ON_SALE' WHERE id = 88010001");
        // delete_by_query leaves Elasticsearch external-version tombstones behind;
        // recreate the test index so each case starts with a genuinely fresh version clock.
        var physicalIndex = provisioner.configuredContract().physicalIndexName();
        if (es.indices().exists(request -> request.index(physicalIndex)).value()) {
            es.indices().delete(request -> request.index(physicalIndex));
        }
        provisioner.provision();
    }

    @Test
    void acquiredUpsertWritesAndReadsBackEsThenConfirmsMysql() throws Exception {
        var result = worker(false).process(leases.claim("worker", 1).getFirst(), "worker");
        assertThat(result).isEqualTo(new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null));
        var source = es.get(request -> request.index(provisioner.configuredContract().physicalIndexName())
                .id("88010001"), Map.class).source();
        assertThat(source.get("status")).isEqualTo("ON_SALE");
        assertThat(((Number) source.get("version")).longValue()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                .isEqualTo("PUBLISHED");
    }

    @Test
    void delayedUpsertAfterOffSaleProducesCurrentTombstoneWithoutEmbedding() throws Exception {
        jdbc.update("UPDATE mall_product SET status = 'OFF_SALE', version = 3 WHERE id = 88010001");
        assertThat(worker(true).process(leases.claim("worker", 1).getFirst(), "worker").status())
                .isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        var source = es.get(request -> request.index(provisioner.configuredContract().physicalIndexName())
                .id("88010001"), Map.class).source();
        assertThat(source.get("status")).isEqualTo("OFF_SALE");
        assertThat(((Number) source.get("version")).longValue()).isEqualTo(3);
        assertThat(source).doesNotContainKey("embedding");
    }

    @Test
    void delayedDeleteAfterRepublishCannotHideCurrentProduct() throws Exception {
        jdbc.update("UPDATE ops_outbox_event SET event_type = 'PRODUCT_DELETE', aggregate_version = 3 WHERE id = 88070001");
        jdbc.update("UPDATE mall_product SET status = 'ON_SALE', version = 4 WHERE id = 88010001");
        assertThat(worker(false).process(leases.claim("worker", 1).getFirst(), "worker"))
                .isEqualTo(new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null));
        var source = es.get(request -> request.index(provisioner.configuredContract().physicalIndexName())
                .id("88010001"), Map.class).source();
        assertThat(source.get("status")).isEqualTo("ON_SALE");
        assertThat(((Number) source.get("version")).longValue()).isEqualTo(4);
    }

    @Test
    void quotaFailureNeverConfirmsOrWritesAVector() throws Exception {
        var result = worker(true).process(leases.claim("worker", 1).getFirst(), "worker");
        assertThat(result.failure()).isEqualTo(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                .isEqualTo("DEAD");
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class)).isZero();
        assertThat(es.count(request -> request.index(provisioner.configuredContract().physicalIndexName())).count()).isZero();
    }

    @Test
    void dailyCallLimitMarksDeadWithoutAutomaticRetryOrEsWrite() throws Exception {
        var worker = worker(texts -> { throw new com.example.smartmall.shared.error.RateLimitException(3600); });
        assertThat(worker.process(leases.claim("worker", 1).getFirst(), "worker").failure())
                .isEqualTo(ProductIndexFailure.MODEL_DAILY_CALL_LIMIT);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                .isEqualTo("DEAD");
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE outbox_event_id = 88070001", String.class))
                .isEqualTo("MODEL_DAILY_CALL_LIMIT");
        assertThat(es.count(request -> request.index(provisioner.configuredContract().physicalIndexName())).count()).isZero();
    }

    @Test
    void scheduledPollRunsRealWorkerAndConfirmsProjectionWithoutPublishingAlias() {
        var scheduler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        var properties = new com.example.smartmall.search.application.ProductOutboxWorkerProperties();
        try {
            var executor = new com.example.smartmall.search.application.ProductOutboxJobExecutor(leases,
                    worker(false), scheduler, properties, java.time.Clock.systemUTC());
            new com.example.smartmall.search.application.ProductOutboxJobScheduler(leases, executor, properties).poll();
            assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                    .isEqualTo("PUBLISHED");
            assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class))
                    .isEqualTo(2);
        } finally { scheduler.shutdownNow(); }
    }

    private ProductOutboxWorkerService worker(boolean quotaFailure) {
        return worker(texts -> {
            if (quotaFailure) throw new EmbeddingQuotaExhaustedException();
            return List.of(new EmbeddingVector(0, List.of(0.1, 0.2)));
        });
    }

    private ProductOutboxWorkerService worker(com.example.smartmall.embedding.domain.EmbeddingClient embeddings) {
        var assembler = new ProductIndexAssembler(texts -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return embeddings.embed(texts);
        });
        var indexing = transactional(new ProductIndexingService(provisioner, assembler, new ElasticsearchProductIndexStore(es),
                transactional(new com.example.smartmall.search.application.ProductIndexRoutingService(
                        new com.example.smartmall.search.infrastructure.JdbcProductIndexRoutingRepository(jdbc))), new com.example.smartmall.search.infrastructure.ElasticsearchProductIndexReuseReader(es)));
        return transactional(new ProductOutboxWorkerService(catalog, leases, indexing, completion));
    }

    @SuppressWarnings("unchecked")
    private static <T> T transactional(T target) {
        var factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(tx);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        factory.addAdvice(interceptor);
        return (T) factory.getProxy();
    }
}
