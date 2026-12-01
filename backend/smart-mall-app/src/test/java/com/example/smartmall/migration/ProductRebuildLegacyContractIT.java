// 声明 com.example.smartmall.migration 包，归属数据库迁移测试。
package com.example.smartmall.migration;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 ProductRebuildLeaseService，用于项目内模块类型。
import com.example.smartmall.search.application.ProductRebuildLeaseService;
// 引入 JdbcProductRebuildRepository，用于项目内模块类型。
import com.example.smartmall.search.infrastructure.JdbcProductRebuildRepository;
// 引入 Clock，用于时间表示与可替换时钟。
import java.time.Clock;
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

/** A real pre-V18 queued job cannot silently acquire a current model contract on upgrade. */
// 启用 Testcontainers 生命周期管理，为集成测试提供隔离依赖。
@Testcontainers
// 验证 ProductRebuildLegacyContract 的实现、边界和失败处理；下方用例给出具体场景。
class ProductRebuildLegacyContractIT {
    // 声明由 Testcontainers 管理生命周期的测试容器。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("legacy_rebuild_it").withUsername("test").withPassword("synthetic-test");
    // 标记一个由 JUnit 执行的测试场景。
    @Test void preexistingV17JobUpgradesToNullContractAndFailsWithoutPaidReplay(){
        // 创建ds（var），初始化参数见当前表达式。
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());
        // 配置测试数据库迁移器，后续指定连接和迁移资源。
        Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).target("17").cleanDisabled(true).load().migrate();
        // 创建数据库查询模板（var），初始化参数见当前表达式。
        var jdbc=new JdbcTemplate(ds);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (990001,'legacy_rebuild_admin','synthetic-unused','Synthetic legacy','ACTIVE')");
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls) VALUES (990010,'PR-LEGACY','legacy-rebuild',990001,UNHEX('00000000000000000000000000000001'),UNHEX(REPEAT('ab',32)),1,2,2,1,3)");
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,building_job_id) VALUES ('legacy-rebuild',1,2,2,990010)");
        // 计算latest（var）：`Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisa…`。
        var latest=Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load();
        // 开始校验实际结果 latest.migrate().migrationsExecuted).isEqualTo(5);assertThat(latest.migrate().migrationsExecuted).i…，后续链式断言给出期望。
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(5);assertThat(latest.migrate().migrationsExecuted).isZero();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT contract_hash FROM ops_product_index_rebuild WHERE id=990010",byte[].class)).isNull();assertThat(jdbc.queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=990010",Long.class)).isNull();assertThat(jdbc.queryForObject("SELECT publish_attempts FROM ops_product_index_rebuild WHERE id=990010",Integer.class)).isZero();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT repair_product_id FROM ops_product_index_rebuild WHERE id=990010",Long.class)).isNull();
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(jdbc.queryForObject("SELECT repair_source_job_id FROM ops_product_index_rebuild WHERE id=990010",Long.class)).isNull();
        // 创建leases（var），初始化参数见当前表达式。
        var leases=new ProductRebuildLeaseService(new JdbcProductRebuildRepository(jdbc),Clock.systemUTC());
        // 创建claim（var），初始化参数见当前表达式。
        var claim=new TransactionTemplate(new DataSourceTransactionManager(ds)).execute(s->leases.claim("legacy-rebuild","new-contract-worker"));
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        assertThat(claim).isEmpty();assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=990010",String.class)).isEqualTo("FAILED");assertThat(jdbc.queryForObject("SELECT error_code FROM ops_product_index_rebuild WHERE id=990010",String.class)).isEqualTo("CONTRACT_CHANGED");assertThat(jdbc.queryForObject("SELECT embedding_call_count FROM ops_product_index_rebuild WHERE id=990010",Integer.class)).isZero();assertThat(jdbc.queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace='legacy-rebuild'",Long.class)).isNull();assertThat(jdbc.queryForObject("SELECT last_allocated_generation FROM ops_product_index_state WHERE namespace='legacy-rebuild'",Integer.class)).isEqualTo(2);
    }
}
