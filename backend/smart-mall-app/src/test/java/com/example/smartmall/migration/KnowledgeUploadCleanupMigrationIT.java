package com.example.smartmall.migration;

import static org.assertj.core.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class KnowledgeUploadCleanupMigrationIT {
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false)
            .withDatabaseName("knowledge_cleanup_migration_it").withUsername("test").withPassword("synthetic-test");
    @Test void v21FilesAndReferencesSurviveAdditiveCleanupMigrationWithEnforcedBounds()throws Exception {
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).target("21").cleanDisabled(true).load().migrate();
        var jdbc=new JdbcTemplate(ds);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998001,'cleanup_migration','synthetic-unused','Synthetic cleanup','ACTIVE')");
        int n=0;for(String status:List.of("UPLOADING","FAILED","ACTIVE"))jdbc.update("INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by) VALUES (?,'synthetic-cleanup',?,'guide.txt','text/plain',1,UNHEX(SHA2(?,256)),'KNOWLEDGE',?,998001)",998010+(n++),"synthetic/"+status,status,status);
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (998020,'CLEANUP-MIGRATION','MANUAL','Synthetic source',998001)");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status) VALUES (998021,998020,1,998012,UNHEX(SHA2('ACTIVE',256)),'UPLOADED')");
        var files=jdbc.queryForList("SELECT * FROM sys_file_object ORDER BY id");var versions=jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id");
        var latest=Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);assertThat(latest.info().current().getVersion().getVersion()).isEqualTo("22");
        assertThat(latest.migrate().migrationsExecuted).isZero();latest.validate();
        assertThat(jdbc.queryForList("SELECT * FROM sys_file_object ORDER BY id")).usingRecursiveComparison().isEqualTo(files);
        assertThat(jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id")).usingRecursiveComparison().isEqualTo(versions);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'",Integer.class)).isEqualTo(81);
        jdbc.update("INSERT INTO ops_knowledge_upload_cleanup(id,file_id,owner_user_id,file_fingerprint,status,created_at,updated_at) VALUES (998030,998011,998001,REPEAT('a',64),'PENDING',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))");
        assertThatThrownBy(()->jdbc.update("UPDATE ops_knowledge_upload_cleanup SET delete_attempt_count=4 WHERE id=998030")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(()->jdbc.update("UPDATE ops_knowledge_upload_cleanup SET status='COMPLETED',finished_at=UTC_TIMESTAMP(3),outcome=NULL WHERE id=998030")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(()->jdbc.update("UPDATE ops_knowledge_upload_cleanup SET status='RUNNING' WHERE id=998030")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(()->jdbc.update("INSERT INTO ops_knowledge_upload_cleanup(id,file_id,owner_user_id,file_fingerprint,status,created_at,updated_at) VALUES (998031,998011,998001,REPEAT('a',64),'PENDING',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        var plan=jdbc.queryForMap("EXPLAIN SELECT id FROM sys_file_object FORCE INDEX (idx_file_owned_upload_state) WHERE created_by=998001 AND biz_type='KNOWLEDGE' AND bucket='synthetic-cleanup' AND status IN ('FAILED','UPLOADING') ORDER BY id DESC LIMIT 10");
        assertThat(plan.get("key")).isEqualTo("idx_file_owned_upload_state");
        var path=Path.of("target/gates/knowledge-upload-cleanup-migration.json");Files.createDirectories(path.toAbsolutePath().getParent());
        new com.fasterxml.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("fromVersion",21,"toVersion",22,"newMigrations",1,"businessTables",81,"preservedFiles",3,"preservedReferencedVersions",1,"repeatedMigrations",0,"enforcedConstraints",List.of("delete-attempt-cap","completion-outcome-required","running-lease-required","one-intent-per-file"),"explainKey",plan.get("key"),"scope","Actual isolated MySQL V21-to-V22; no existing database or object storage changed; production-sized DDL lock/capacity acceptance pending"));
    }
}
