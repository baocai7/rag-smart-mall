package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.catalog.infrastructure.JdbcBrandRepository;
import com.example.smartmall.catalog.infrastructure.JdbcCategoryRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductAdministrationRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductIndexAttributeRepository;
import com.example.smartmall.catalog.infrastructure.JdbcProductProjectionStateRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises catalog facts in an isolated database; never uses the developer's MySQL volume. */
@Testcontainers
class CatalogProductIndexQueryIT {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("catalog_index_it").withUsername("index_test").withPassword("test_password");
    private static JdbcTemplate jdbc;
    private static CatalogProductIndexQueryService service;

    @BeforeAll
    static void setup() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)
                .load().migrate();
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(
                    Path.of("../deploy/seed/catalog-demo.sql")));
        }
        jdbc = new JdbcTemplate(new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        service = new CatalogProductIndexQueryService(new JdbcProductAdministrationRepository(jdbc, new ObjectMapper()),
                new JdbcCategoryRepository(jdbc), new JdbcBrandRepository(jdbc),
                new JdbcProductIndexAttributeRepository(jdbc), new JdbcProductProjectionStateRepository(jdbc));
    }

    @BeforeEach
    void restoreFacts() {
        jdbc.update("UPDATE mall_category SET status = 'ENABLED' WHERE id IN (88001001,88001011)");
        jdbc.update("UPDATE mall_brand SET status = 'ENABLED' WHERE id = 88002001");
        jdbc.update("UPDATE mall_sku SET status = 'ENABLED', deleted_at = NULL WHERE product_id = 88010001");
        jdbc.update("UPDATE mall_attribute SET status = 'ENABLED' WHERE id = 88003002");
    }

    @Test
    void exportsEnabledSkusCategoryAncestorsAndActualAttributes() {
        jdbc.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = 88020002");
        jdbc.update("UPDATE mall_sku SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = 88020003");
        var view = service.findIndexable(88010001).orElseThrow();
        assertThat(view.categoryPath()).containsExactly("88001001", "88001011");
        assertThat(view.skus()).extracting("id").containsExactly(88020001L);
        assertThat(view.attributes()).extracting("code").containsExactly("DEMO_FEATURE");
        assertThat(view.version()).isEqualTo(2);
    }

    @Test
    void unpublishedMissingOrAncestorDisabledProductsAreNotIndexable() {
        assertThat(service.findIndexable(88010009)).isEmpty();
        assertThat(service.findIndexable(88010010)).isEmpty();
        assertThat(service.findIndexable(999999)).isEmpty();
        jdbc.update("UPDATE mall_category SET status = 'DISABLED' WHERE id = 88001001");
        assertThat(service.findIndexable(88010001)).isEmpty();
    }

    @Test
    void allSkusDisabledMakesProductNonIndexable() {
        jdbc.update("UPDATE mall_sku SET status = 'DISABLED' WHERE product_id = 88010001");
        assertThat(service.findIndexable(88010001)).isEmpty();
    }

    @Test
    void disabledBrandAndAttributeDoNotLeakIntoReadModel() {
        jdbc.update("UPDATE mall_brand SET status = 'DISABLED' WHERE id = 88002001");
        jdbc.update("UPDATE mall_attribute SET status = 'DISABLED' WHERE id = 88003002");
        var view = service.findIndexable(88010001).orElseThrow();
        assertThat(view.brandId()).isNull();
        assertThat(view.brandName()).isEmpty();
        assertThat(view.attributes()).isEmpty();
    }

    @Test
    void projectionSnapshotPreservesCurrentVersionForUnsearchableAndDeletedProducts() {
        var visible = service.snapshot(88010001).orElseThrow();
        assertThat(visible.product()).isPresent();
        assertThat(visible.version()).isEqualTo(2);
        var unpublished = service.snapshot(88010009).orElseThrow();
        assertThat(unpublished.product()).isEmpty();
        jdbc.update("UPDATE mall_product SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = 88010001");
        try {
            var deleted = service.snapshot(88010001).orElseThrow();
            assertThat(deleted.product()).isEmpty();
            assertThat(deleted.version()).isEqualTo(2);
        } finally { jdbc.update("UPDATE mall_product SET deleted_at = NULL WHERE id = 88010001"); }
        assertThat(service.snapshot(999999)).isEmpty();
    }
}
