// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 KnowledgeSourcePage：封装KnowledgeSource查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
// 引入 KnowledgeSourceQuery：承载KnowledgeSource经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
// 引入 JdbcKnowledgeSourceRepository：读取知识源及版本摘要，使用乐观锁更新源数据，并把业务变更前后值写入审计。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeSourceRepository;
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
// 引入 AfterEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.AfterEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 FileSystemResource：FileSystemResource 提供的类型或方法支持。
import org.springframework.core.io.FileSystemResource;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 ScriptUtils：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入 Container：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 DockerImageName：隔离数据库或对象存储测试容器。
import org.testcontainers.utility.DockerImageName;

// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeSourceRepository的正常路径、边界与失败保护。
class KnowledgeSourceRepositoryIT {

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("mysql:8.0.36"))
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_knowledge_source_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password");

    // 声明或接收 repository：持久化访问接口。
    private static JdbcKnowledgeSourceRepository repository;

    // 本测试类执行前准备共享容器或样本。
    @BeforeAll
    // 执行测试库迁移并装入业务断言所需样本。
    static void migrateAndSeed() throws Exception {
        // 使用 Flyway 的 configure 处理当前参数，结果用于本段业务约束校验。
        Flyway.configure()
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 从项目迁移资源初始化测试库，并禁用清理或变量替换等非预期行为。
                .locations("classpath:db/migration")
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .placeholderReplacement(false)
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .cleanDisabled(true)
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .load()
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .migrate();
        // 计算并保存 backend（backend）：locateFromBackend(".")。
        Path backend = locateFromBackend(".");
        // 使用 backend 的 resolve 处理当前参数，结果用于本段业务约束校验。
        load(backend.resolve("deploy/seed/catalog-demo.sql"));
        // 使用 backend 的 resolve 处理当前参数，结果用于本段业务约束校验。
        load(backend.resolve("deploy/seed/knowledge-demo.sql"));
        // 更新 repository（持久化访问接口）为JdbcKnowledgeSourceRepository 数据。
        repository = new JdbcKnowledgeSourceRepository(new JdbcTemplate(
                // 提供当前测试或业务映射需要的具体数据样本：DriverManagerDataSource 数据。
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                        // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())));
    }

    // 每个测试后恢复本用例改动的状态。
    @AfterEach
    // 还原知识源样本状态。
    void restoreSource() throws Exception {
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 使用 connection 的 createStatement 处理当前参数，结果用于本段业务约束校验。
            connection.createStatement().executeUpdate(
                    "UPDATE ai_knowledge_source SET deleted_at = NULL WHERE id = 88041001");
        }
    }

    // 标记独立业务场景测试。
    @Test
    // 验证知识源查询返回历史版本统计及当前生效版本事实。
    void returnsVersionSummaryAndActiveVersionForSource() {
        // 计算并保存 page（页码）：根据业务可见性与可选条件查询总数和一页数据。
        KnowledgeSourcePage page = repository.findPage(
                // 提供当前测试或业务映射需要的具体数据样本：KnowledgeSourceQuery 数据。
                new KnowledgeSourceQuery(null, "ENABLED", 1, 20));

        // 检查页码的总量；要求精确等于 1。
        assertThat(page.total()).isEqualTo(1);
        // 检查页码的本页返回条目；要求数量为 1。
        assertThat(page.items()).hasSize(1);
        // 检查页码中的本页返回条目；要求精确等于 "DEMO-KNOWLEDGE-HEADPHONES"。
        assertThat(page.items().getFirst().sourceCode()).isEqualTo("DEMO-KNOWLEDGE-HEADPHONES");
        // 检查页码中的本页返回条目；要求精确等于 2。
        assertThat(page.items().getFirst().versionCount()).isEqualTo(2);
        // 检查页码中的本页返回条目；要求精确等于 2。
        assertThat(page.items().getFirst().activeVersionNo()).isEqualTo(2);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证商品筛选只返回目标关联知识源，并排除已逻辑删除的源。
    void filtersByProductAndKeepsDeletedSourcesOutOfResults() throws Exception {
        // 计算并保存 filtered（filtered）：根据业务可见性与可选条件查询总数和一页数据。
        KnowledgeSourcePage filtered = repository.findPage(
                // 提供当前测试或业务映射需要的具体数据样本：KnowledgeSourceQuery 数据。
                new KnowledgeSourceQuery(88010001L, null, 1, 20));
        // 检查filtered的总量；要求精确等于 1。
        assertThat(filtered.total()).isEqualTo(1);

        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 使用 connection 的 createStatement 处理当前参数，结果用于本段业务约束校验。
            connection.createStatement().executeUpdate(
                    "UPDATE ai_knowledge_source SET deleted_at = CURRENT_TIMESTAMP(3) "
                            // 补充测试 SQL 的精确版本、片段或源标识条件，限定样本变更范围。
                            + "WHERE id = 88041001");
        }
        // 计算并保存 afterDelete（afterDelete）：根据业务可见性与可选条件查询总数和一页数据。
        KnowledgeSourcePage afterDelete = repository.findPage(
                // 提供当前测试或业务映射需要的具体数据样本：KnowledgeSourceQuery 数据。
                new KnowledgeSourceQuery(null, null, 1, 20));
        // 检查afterDelete的总量，下方断言限定预期状态或数据。
        assertThat(afterDelete.total()).isZero();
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

    // 从当前目录向上定位后端工程根目录，读取项目迁移与测试资源。
    private static Path locateFromBackend(String relativePath) {
        // 计算并保存 workingDirectory（workingDirectory）：Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()。
        Path workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        // 计算并保存 fromModule（fromModule）：workingDirectory.resolve("../").resolve(relativePath).normalize()。
        Path fromModule = workingDirectory.resolve("../").resolve(relativePath).normalize();
        // 计算并保存 fromBackend（fromBackend）：workingDirectory.resolve(relativePath).normalize()。
        Path fromBackend = workingDirectory.resolve(relativePath).normalize();
        // 返回探测对象是否存在，仅明确的不存在结果返回 false。
        return Files.exists(fromModule) ? fromModule : fromBackend;
    }
}
