// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 KnowledgeRetrievalScopePort：定义知识检索前从 MySQL 读取已启用、已生效且片段登记完整的版本范围。
import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
// 引入 JdbcKnowledgeRetrievalScopeRepository：以 MySQL 事实限定可检索版本，排除草稿、停用知识源和未完整登记的片段。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeRetrievalScopeRepository;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 Connection：Connection 提供的类型或方法支持。
import java.sql.Connection;
// 引入 DriverManager：DriverManager 提供的类型或方法支持。
import java.sql.DriverManager;
// 引入 Flyway：Flyway 提供的类型或方法支持。
import org.flywaydb.core.Flyway;
// 引入 BeforeAll：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeAll;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 FileSystemResource：FileSystemResource 提供的类型或方法支持。
import org.springframework.core.io.FileSystemResource;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DriverManagerDataSource：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入 ScriptUtils：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Verifies that MySQL, not an ES alias alone, owns ACTIVE retrieval eligibility. */
// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeRetrievalScopeRepository的正常路径、边界与失败保护。
class KnowledgeRetrievalScopeRepositoryIT {

    // 计算并保存 SOURCE_ID（SOURCE_ID）：88041001L。
    private static final long SOURCE_ID = 88041001L;
    // 计算并保存 ACTIVE_VERSION_ID（ACTIVE_VERSION_ID）：88042002L。
    private static final long ACTIVE_VERSION_ID = 88042002L;
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private static JdbcTemplate jdbc;
    // 声明或接收 repository：持久化访问接口。
    private static KnowledgeRetrievalScopePort repository;

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_knowledge_scope_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password");

    // 本测试类执行前准备共享容器或样本。
    @BeforeAll
    // 执行测试库迁移并装入业务断言所需样本。
    static void migrateAndSeed() throws Exception {
        // 使用 Flyway 的 configure 处理当前参数，结果用于本段业务约束校验。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 从项目迁移资源初始化测试库，并禁用清理或变量替换等非预期行为。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .load().migrate();
        // 计算并保存 backend（backend）：locateBackend()。
        Path backend = locateBackend();
        // 使用 backend 的 resolve 处理当前参数，结果用于本段业务约束校验。
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        // 使用 backend 的 resolve 处理当前参数，结果用于本段业务约束校验。
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        // 更新 jdbc（JDBC 数据库访问器）为JdbcTemplate 数据。
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        // 更新 repository（持久化访问接口）为JdbcKnowledgeRetrievalScopeRepository 数据。
        repository = new JdbcKnowledgeRetrievalScopeRepository(jdbc);
    }

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 还原已启用源、ACTIVE 版本及完整片段登记样本。
    void restoreActiveIndexedFixture() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED' WHERE id = ?", SOURCE_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET status = 'ACTIVE', chunk_count = 2 WHERE id = ?",
                // 传入或输出ACTIVE_VERSION_ID。
                ACTIVE_VERSION_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_chunk SET status = 'INDEXED' WHERE knowledge_version_id = ?",
                // 传入或输出ACTIVE_VERSION_ID。
                ACTIVE_VERSION_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证检索范围仅包含启用源下生效且片段来源完整登记的版本。
    void includesOnlyEnabledActiveVersionsWithCompleteIndexedChunkRegistration() {
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100))
                // 断言集合按顺序只包含 将标识转换为十进制文本。
                .containsExactly(Long.toString(ACTIVE_VERSION_ID));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsDisabledSourcesAndInactiveVersions：非法输入或不允许的状态不会进入后续写入。
    void rejectsDisabledSourcesAndInactiveVersions() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET status = 'DISABLED' WHERE id = ?", SOURCE_ID);
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();

        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET status = 'ENABLED' WHERE id = ?", SOURCE_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET status = 'DISABLED' WHERE id = ?", ACTIVE_VERSION_ID);
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsVersionWhenAnyChunkIsMissingOrNotIndexed：非法输入或不允许的状态不会进入后续写入。
    void rejectsVersionWhenAnyChunkIsMissingOrNotIndexed() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_chunk SET status = 'DELETED' "
                // 补充测试 SQL 的精确版本、片段或源标识条件，限定样本变更范围。
                + "WHERE knowledge_version_id = ? AND chunk_no = 2", ACTIVE_VERSION_ID);
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();

        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_chunk SET status = 'INDEXED' "
                // 补充测试 SQL 的精确版本、片段或源标识条件，限定样本变更范围。
                + "WHERE knowledge_version_id = ?", ACTIVE_VERSION_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_version SET chunk_count = 3 WHERE id = ?", ACTIVE_VERSION_ID);
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, null, 100)).isEmpty();
    }

    // 标记独立业务场景测试。
    @Test
    // 验证商品上下文检索只包含全局知识和当前商品知识，不包含其他商品源。
    void productContextIncludesGlobalAndMatchingSourcesButNoOtherProducts() {
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, "88010001", 100))
                // 断言集合按顺序只包含 将标识转换为十进制文本。
                .containsExactly(Long.toString(ACTIVE_VERSION_ID));
        // 检查只返回源已启用、版本已生效且索引片段登记完整的版本标识，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(null, "88010002", 100)).isEmpty();
        // 检查将标识转换为十进制文本，下方断言限定预期状态或数据。
        assertThat(repository.findVerifiedActiveVersionIds(Long.toString(SOURCE_ID), null, 100))
                // 断言集合按顺序只包含 将标识转换为十进制文本。
                .containsExactly(Long.toString(ACTIVE_VERSION_ID));
    }

    // 读取测试迁移或样本 SQL 资源。
    private static void load(Path seed) throws Exception {
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 使用 ScriptUtils 的 executeSqlScript 处理当前参数，结果用于本段业务约束校验。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(seed));
        }
    }

    // 从当前目录向上定位后端工程根目录。
    private static Path locateBackend() {
        // 计算并保存 workingDirectory（workingDirectory）：Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()。
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        // 计算并保存 fromModule（fromModule）：workingDirectory.resolve("../").normalize()。
        Path fromModule = workingDirectory.resolve("../").normalize();
        // 返回探测对象是否存在，仅明确的不存在结果返回 false。
        return Files.exists(fromModule.resolve("deploy/seed/knowledge-demo.sql")) ? fromModule : workingDirectory;
    }
}
