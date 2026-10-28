package com.example.smartmall.migration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.search.infrastructure.JdbcProductRebuildRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class ProductRepairHistoryMigrationIT {
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("repair_history_migration_it").withUsername("test").withPassword("synthetic-test");
    @Test void v20RepairAndFullHistorySurviveProductIndexAdditionAndKeysetRemainsScoped()throws Exception {
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).target("20").cleanDisabled(true).load().migrate();
        var jdbc=new JdbcTemplate(ds);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997001,'repair_history_fixture','synthetic-unused','Synthetic history','ACTIVE')");
        insert(jdbc,997010,1,2,"PUBLISHED",null);
        insert(jdbc,997011,2,3,"CANCELLED",55L);
        insert(jdbc,997012,2,4,"FAILED",null);
        insert(jdbc,997013,2,5,"CANCELLED",55L);
        var before=jdbc.queryForList("SELECT id,status,source_generation,target_generation,repair_product_id,repair_source_job_id,requested_by,embedding_call_count FROM ops_product_index_rebuild ORDER BY id");
        var latest=Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);
        assertThat(latest.info().current().getVersion().getVersion()).isEqualTo("21");
        assertThat(latest.migrate().migrationsExecuted).isZero();latest.validate();
        assertThat(jdbc.queryForList("SELECT id,status,source_generation,target_generation,repair_product_id,repair_source_job_id,requested_by,embedding_call_count FROM ops_product_index_rebuild ORDER BY id")).isEqualTo(before);
        var repo=new JdbcProductRebuildRepository(jdbc);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        assertThat(tx.execute(s->repo.listRepairs("repair-history-it",55,null,2)).stream().map(j->j.id())).containsExactly(997013L,997011L);
        assertThat(tx.execute(s->repo.listRepairs("repair-history-it",55,997013L,2)).stream().map(j->j.id())).containsExactly(997011L);
        var otherProduct=tx.execute(s->repo.listRepairs("repair-history-it",56,null,2));
        assertThat(otherProduct).isEmpty();
        var plan=jdbc.queryForMap("EXPLAIN SELECT id FROM ops_product_index_rebuild FORCE INDEX (idx_product_repair_product_history) WHERE namespace='repair-history-it' AND repair_product_id=55 AND id<997013 ORDER BY id DESC LIMIT 2");
        assertThat(plan.get("key")).isEqualTo("idx_product_repair_product_history");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'",Integer.class)).isEqualTo(80);
        var p=Path.of("target/gates/product-scoped-repair-migration.json");Files.createDirectories(p.toAbsolutePath().getParent());
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("fromVersion",20,"toVersion",21,"newMigrations",1,
                "businessTables",80,"preservedHistoryRows",4,"repairHistoryIds",List.of("997013","997011"),"beforeCursorIds",List.of("997011"),
                "explainKey",plan.get("key"),"repeatedMigrations",0,"scope","Actual isolated MySQL V20-to-V21 additive index migration; full/repair scope,status,source,requester,budget preserved"));
    }
    void insert(JdbcTemplate jdbc,long id,int source,int target,String status,Long product) {
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                  source_generation,target_generation,embedding_dimensions,contract_hash,max_products,max_embedding_calls,
                  status,repair_product_id,repair_source_job_id,finished_at)
                VALUES (?,?,'repair-history-it',997001,UNHEX(LPAD(HEX(?),32,'0')),UNHEX(REPEAT('ab',32)),?,?,2,
                  UNHEX(REPEAT('cd',32)),4,1,?,?,?,UTC_TIMESTAMP(3))
                """,id,"PR-HISTORY-"+id,id,source,target,status,product,product==null?null:997010L);
    }
}
