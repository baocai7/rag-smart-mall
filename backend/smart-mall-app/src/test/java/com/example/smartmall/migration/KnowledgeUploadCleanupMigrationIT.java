// 声明 com.example.smartmall.migration 包，归属数据库迁移测试。
package com.example.smartmall.migration;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 *，用于字节编码与文件路径处理。
import java.nio.file.*;
// 引入 *，用于集合、空值包装或通用工具。
import java.util.*;
// 引入 Flyway，用于当前实现所需的第三方类型。
import org.flywaydb.core.Flyway;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DriverManagerDataSource，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;

// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 验证 KnowledgeUploadCleanupMigration 的实现、边界和失败处理；下方用例给出具体场景。
class KnowledgeUploadCleanupMigrationIT {
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false)
            // 通过 `.withDatabaseName("knowledge_cleanup_migration_it").withUsername("test").withPassword("synthetic-test")` 配置或转换当前链中的结果。
            .withDatabaseName("knowledge_cleanup_migration_it").withUsername("test").withPassword("synthetic-test");
    // 标记一个由 JUnit 执行的测试场景。
    @Test void v21FilesAndReferencesSurviveAdditiveCleanupMigrationWithEnforcedBounds()throws Exception {
        // 创建ds（var），初始化参数见当前表达式。
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        // 配置测试数据库迁移器，后续指定连接和迁移资源。
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).target("21").cleanDisabled(true).load().migrate();
        // 创建数据库查询模板（var），初始化参数见当前表达式。
        var jdbc=new JdbcTemplate(ds);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (998001,'cleanup_migration','synthetic-unused','Synthetic cleanup','ACTIVE')");
        // 逐个处理 `List.of("UPLOADING", "FAILED", "ACTIVE")` 中的 状态。
        int n=0;for(String status:List.of("UPLOADING","FAILED","ACTIVE"))jdbc.update("INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by) VALUES (?,'synthetic-cleanup',?,'guide.txt','text/plain',1,UNHEX(SHA2(?,256)),'KNOWLEDGE',?,998001)",998010+(n++),"synthetic/"+status,status,status);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (998020,'CLEANUP-MIGRATION','MANUAL','Synthetic source',998001)");
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status) VALUES (998021,998020,1,998012,UNHEX(SHA2('ACTIVE',256)),'UPLOADED')");
        // 计算files（var）：`jdbc.queryForList("SELECT * FROM sys_file_object ORDER BY id")`。
        var files=jdbc.queryForList("SELECT * FROM sys_file_object ORDER BY id");var versions=jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id");
        // 计算latest（var）：`Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisa…`。
        var latest=Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load();
        // 开始校验实际结果 latest.migrate().migrationsExecuted).isEqualTo(1);assertThat(latest.info().current().getVersion().g…，后续链式断言给出期望。
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);assertThat(latest.info().current().getVersion().getVersion()).isEqualTo("22");
        // 开始校验实际结果 latest.migrate().migrationsExecuted).isZero();latest.validate()，后续链式断言给出期望。
        assertThat(latest.migrate().migrationsExecuted).isZero();latest.validate();
        // 开始校验实际结果 jdbc.queryForList("SELECT * FROM sys_file_object ORDER BY id")).usingRecursiveComparison().isEqualT…，后续链式断言给出期望。
        assertThat(jdbc.queryForList("SELECT * FROM sys_file_object ORDER BY id")).usingRecursiveComparison().isEqualTo(files);
        // 开始校验实际结果 jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id")).usingRecursiveComparison().isE…，后续链式断言给出期望。
        assertThat(jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id")).usingRecursiveComparison().isEqualTo(versions);
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup",Integer.class)).isZero();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'",Integer.class)).isEqualTo(81);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO ops_knowledge_upload_cleanup(id,file_id,owner_user_id,file_fingerprint,status,created_at,updated_at) VALUES (998030,998011,998001,REPEAT('a',64),'PENDING',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))");
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        assertThatThrownBy(()->jdbc.update("UPDATE ops_knowledge_upload_cleanup SET delete_attempt_count=4 WHERE id=998030")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        assertThatThrownBy(()->jdbc.update("UPDATE ops_knowledge_upload_cleanup SET status='COMPLETED',finished_at=UTC_TIMESTAMP(3),outcome=NULL WHERE id=998030")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        assertThatThrownBy(()->jdbc.update("UPDATE ops_knowledge_upload_cleanup SET status='RUNNING' WHERE id=998030")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        assertThatThrownBy(()->jdbc.update("INSERT INTO ops_knowledge_upload_cleanup(id,file_id,owner_user_id,file_fingerprint,status,created_at,updated_at) VALUES (998031,998011,998001,REPEAT('a',64),'PENDING',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))")).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 计算plan（var）：`jdbc.queryForMap("EXPLAIN SELECT id FROM sys_file_object FORCE INDEX (idx_file_owned_upload_state) WHERE crea…`。
        var plan=jdbc.queryForMap("EXPLAIN SELECT id FROM sys_file_object FORCE INDEX (idx_file_owned_upload_state) WHERE created_by=998001 AND biz_type='KNOWLEDGE' AND bucket='synthetic-cleanup' AND status IN ('FAILED','UPLOADING') ORDER BY id DESC LIMIT 10");
        // 开始校验实际结果 plan.get("key")).isEqualTo("idx_file_owned_upload_state")，后续链式断言给出期望。
        assertThat(plan.get("key")).isEqualTo("idx_file_owned_upload_state");
        // 计算路径（var）：`Path.of("target/gates/knowledge-upload-cleanup-migration.json")`。
        var path=Path.of("target/gates/knowledge-upload-cleanup-migration.json");Files.createDirectories(path.toAbsolutePath().getParent());
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        new com.fasterxml.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("fromVersion",21,"toVersion",22,"newMigrations",1,"businessTables",81,"preservedFiles",3,"preservedReferencedVersions",1,"repeatedMigrations",0,"enforcedConstraints",List.of("delete-attempt-cap","completion-outcome-required","running-lease-required","one-intent-per-file"),"explainKey",plan.get("key"),"scope","Actual isolated MySQL V21-to-V22; no existing database or object storage changed; production-sized DDL lock/capacity acceptance pending"));
    }
}
