// 声明 com.example.smartmall.migration 包，归属数据库迁移测试。
package com.example.smartmall.migration;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 JdbcProductRebuildRepository，用于项目内模块类型。
import com.example.smartmall.search.infrastructure.JdbcProductRebuildRepository;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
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
// 引入 *，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.datasource.*;
// 引入 TransactionTemplate，用于Spring 框架组件与集成接口。
import org.springframework.transaction.support.TransactionTemplate;
// 引入 MySQLContainer，用于测试容器依赖。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers，用于测试容器依赖。
import org.testcontainers.junit.jupiter.Testcontainers;

// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 验证 ProductRepairHistoryMigration 的实现、边界和失败处理；下方用例给出具体场景。
class ProductRepairHistoryMigrationIT {
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            // 通过 `.withImagePullPolicy(n->false).withDatabaseName("repair_history_migration_it").withUsername("test").withPassword("synth…` 配置或转换当前链中的结果。
            .withImagePullPolicy(n->false).withDatabaseName("repair_history_migration_it").withUsername("test").withPassword("synthetic-test");
    // 标记一个由 JUnit 执行的测试场景。
    @Test void v20RepairAndFullHistorySurviveProductIndexAdditionAndKeysetRemainsScoped()throws Exception {
        // 创建ds（var），初始化参数见当前表达式。
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        // 配置测试数据库迁移器，后续指定连接和迁移资源。
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).target("20").cleanDisabled(true).load().migrate();
        // 创建数据库查询模板（var），初始化参数见当前表达式。
        var jdbc=new JdbcTemplate(ds);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (997001,'repair_history_fixture','synthetic-unused','Synthetic history','ACTIVE')");
        // 插入当前迁移兼容性测试所需的历史记录。
        insert(jdbc,997010,1,2,"PUBLISHED",null);
        // 插入当前迁移兼容性测试所需的历史记录。
        insert(jdbc,997011,2,3,"CANCELLED",55L);
        // 插入当前迁移兼容性测试所需的历史记录。
        insert(jdbc,997012,2,4,"FAILED",null);
        // 插入当前迁移兼容性测试所需的历史记录。
        insert(jdbc,997013,2,5,"CANCELLED",55L);
        // 计算before（var）：`jdbc.queryForList("SELECT id,status,source_generation,target_generation,repair_product_id,repair_source_job_i…`。
        var before=jdbc.queryForList("SELECT id,status,source_generation,target_generation,repair_product_id,repair_source_job_id,requested_by,embedding_call_count FROM ops_product_index_rebuild ORDER BY id");
        // 计算latest（var）：`Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisa…`。
        var latest=Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load();
        // 开始校验实际结果 latest.migrate().migrationsExecuted).isEqualTo(2)，后续链式断言给出期望。
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(2);
        // 开始校验实际结果 latest.info().current().getVersion().getVersion()).isEqualTo("22")，后续链式断言给出期望。
        assertThat(latest.info().current().getVersion().getVersion()).isEqualTo("22");
        // 开始校验实际结果 latest.migrate().migrationsExecuted).isZero();latest.validate()，后续链式断言给出期望。
        assertThat(latest.migrate().migrationsExecuted).isZero();latest.validate();
        // 开始校验实际结果 jdbc.queryForList("SELECT id,status,source_generation,target_generation,repair_product_id,repair_so…，后续链式断言给出期望。
        assertThat(jdbc.queryForList("SELECT id,status,source_generation,target_generation,repair_product_id,repair_source_job_id,requested_by,embedding_call_count FROM ops_product_index_rebuild ORDER BY id")).isEqualTo(before);
        // 创建repo（var），初始化参数见当前表达式。
        var repo=new JdbcProductRebuildRepository(jdbc);var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        // 开始校验实际结果 tx.execute(s->repo.listRepairs("repair-history-it",55,null,2)).stream().map(j->j.id())).containsExa…，后续链式断言给出期望。
        assertThat(tx.execute(s->repo.listRepairs("repair-history-it",55,null,2)).stream().map(j->j.id())).containsExactly(997013L,997011L);
        // 开始校验实际结果 tx.execute(s->repo.listRepairs("repair-history-it",55,997013L,2)).stream().map(j->j.id())).contains…，后续链式断言给出期望。
        assertThat(tx.execute(s->repo.listRepairs("repair-history-it",55,997013L,2)).stream().map(j->j.id())).containsExactly(997011L);
        // 计算otherProduct（var）：`tx.execute((s)->repo.listRepairs("repair-history-it", 56, null, 2))`。
        var otherProduct=tx.execute(s->repo.listRepairs("repair-history-it",56,null,2));
        // 开始校验实际结果 otherProduct).isEmpty()，后续链式断言给出期望。
        assertThat(otherProduct).isEmpty();
        // 计算plan（var）：`jdbc.queryForMap("EXPLAIN SELECT id FROM ops_product_index_rebuild FORCE INDEX (idx_product_repair_product_hi…`。
        var plan=jdbc.queryForMap("EXPLAIN SELECT id FROM ops_product_index_rebuild FORCE INDEX (idx_product_repair_product_history) WHERE namespace='repair-history-it' AND repair_product_id=55 AND id<997013 ORDER BY id DESC LIMIT 2");
        // 开始校验实际结果 plan.get("key")).isEqualTo("idx_product_repair_product_history")，后续链式断言给出期望。
        assertThat(plan.get("key")).isEqualTo("idx_product_repair_product_history");
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'",Integer.class)).isEqualTo(81);
        // 计算p（var）：`Path.of("target/gates/product-scoped-repair-migration.json")`。
        var p=Path.of("target/gates/product-scoped-repair-migration.json");Files.createDirectories(p.toAbsolutePath().getParent());
        // 使用 JSON 序列化器把统一响应结构写入输出流。
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("fromVersion",20,"toVersion",22,"newMigrations",2,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "businessTables",81,"preservedHistoryRows",4,"repairHistoryIds",List.of("997013","997011"),"beforeCursorIds",List.of("997011"),
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "explainKey",plan.get("key"),"repeatedMigrations",0,"scope","Actual isolated MySQL V20-to-V22 additive migrations; full/repair scope,status,source,requester,budget preserved"));
    }
    // 插入当前迁移兼容性测试所需的历史记录。
    void insert(JdbcTemplate jdbc,long id,int source,int target,String status,Long product) {
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：ops_product_index_rebuild。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                  source_generation,target_generation,embedding_dimensions,contract_hash,max_products,max_embedding_calls,
                  status,repair_product_id,repair_source_job_id,finished_at)
                VALUES (?,?,'repair-history-it',997001,UNHEX(LPAD(HEX(?),32,'0')),UNHEX(REPEAT('ab',32)),?,?,2,
                  UNHEX(REPEAT('cd',32)),4,1,?,?,?,UTC_TIMESTAMP(3))
                """,id,"PR-HISTORY-"+id,id,source,target,status,product,product==null?null:997010L);
    }
}
