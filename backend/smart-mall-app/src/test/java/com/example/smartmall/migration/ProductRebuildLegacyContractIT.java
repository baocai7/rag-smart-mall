package com.example.smartmall.migration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.search.application.ProductRebuildLeaseService;
import com.example.smartmall.search.infrastructure.JdbcProductRebuildRepository;
import java.time.Clock;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** A real pre-V18 queued job cannot silently acquire a current model contract on upgrade. */
@Testcontainers
class ProductRebuildLegacyContractIT {
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("legacy_rebuild_it").withUsername("test").withPassword("synthetic-test");
    @Test void preexistingV17JobUpgradesToNullContractAndFailsWithoutPaidReplay(){
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).target("17").cleanDisabled(true).load().migrate();
        var jdbc=new JdbcTemplate(ds);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (990001,'legacy_rebuild_admin','synthetic-unused','Synthetic legacy','ACTIVE')");
        jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls) VALUES (990010,'PR-LEGACY','legacy-rebuild',990001,UNHEX('00000000000000000000000000000001'),UNHEX(REPEAT('ab',32)),1,2,2,1,3)");
        jdbc.update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,building_job_id) VALUES ('legacy-rebuild',1,2,2,990010)");
        var latest=Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(4);assertThat(latest.migrate().migrationsExecuted).isZero();
        assertThat(jdbc.queryForObject("SELECT contract_hash FROM ops_product_index_rebuild WHERE id=990010",byte[].class)).isNull();assertThat(jdbc.queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=990010",Long.class)).isNull();assertThat(jdbc.queryForObject("SELECT publish_attempts FROM ops_product_index_rebuild WHERE id=990010",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT repair_product_id FROM ops_product_index_rebuild WHERE id=990010",Long.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT repair_source_job_id FROM ops_product_index_rebuild WHERE id=990010",Long.class)).isNull();
        var leases=new ProductRebuildLeaseService(new JdbcProductRebuildRepository(jdbc),Clock.systemUTC());
        var claim=new TransactionTemplate(new DataSourceTransactionManager(ds)).execute(s->leases.claim("legacy-rebuild","new-contract-worker"));
        assertThat(claim).isEmpty();assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=990010",String.class)).isEqualTo("FAILED");assertThat(jdbc.queryForObject("SELECT error_code FROM ops_product_index_rebuild WHERE id=990010",String.class)).isEqualTo("CONTRACT_CHANGED");assertThat(jdbc.queryForObject("SELECT embedding_call_count FROM ops_product_index_rebuild WHERE id=990010",Integer.class)).isZero();assertThat(jdbc.queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace='legacy-rebuild'",Long.class)).isNull();assertThat(jdbc.queryForObject("SELECT last_allocated_generation FROM ops_product_index_state WHERE namespace='legacy-rebuild'",Integer.class)).isEqualTo(2);
    }
}
