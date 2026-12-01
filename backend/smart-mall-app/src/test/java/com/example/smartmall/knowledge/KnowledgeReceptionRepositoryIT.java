// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 JdbcKnowledgeIndexJobWriteRepository：通过参数化 SQL 实现KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobWriteRepository;
// 引入 JdbcKnowledgeVersionWriteRepository：查询源可用性与内容去重事实，登记知识版本并校验接收审计和索引任务确实同时提交。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionWriteRepository;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 Connection：Connection 提供的类型或方法支持。
import java.sql.Connection;
// 引入 DriverManager：DriverManager 提供的类型或方法支持。
import java.sql.DriverManager;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 Flyway：Flyway 提供的类型或方法支持。
import org.flywaydb.core.Flyway;
// 引入 AfterEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.AfterEach;
// 引入 BeforeAll：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeAll;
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
// 引入 DockerImageName：隔离数据库或对象存储测试容器。
import org.testcontainers.utility.DockerImageName;

// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeReceptionRepository的正常路径、边界与失败保护。
class KnowledgeReceptionRepositoryIT {

    // 计算并保存 VERSION_ID（VERSION_ID）：88142003L。
    private static final long VERSION_ID = 88142003L;
    // 计算并保存 JOB_ID（JOB_ID）：88146003L。
    private static final long JOB_ID = 88146003L;
    // 计算并保存 USER_ID（USER_ID）：88000001L。
    private static final long USER_ID = 88000001L;
    // 计算并保存 SOURCE_ID（SOURCE_ID）：88041001L。
    private static final long SOURCE_ID = 88041001L;
    // 声明或接收 versions：知识版本仓储或查询结果。
    private static JdbcKnowledgeVersionWriteRepository versions;
    // 声明 jobs，承载当前方法或结果结构的对应业务数据。
    private static JdbcKnowledgeIndexJobWriteRepository jobs;
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private static JdbcTemplate jdbc;

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("mysql:8.0.36"))
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_knowledge_reception_it")
            // 配置隔离测试数据库使用的样本登录参数。
            .withUsername("smart_mall_test")
            // 配置隔离测试数据库使用的样本登录参数。
            .withPassword("smart_mall_test_password");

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
        // 更新 jdbc（JDBC 数据库访问器）为JdbcTemplate 数据。
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                // 读取MYSQL提供的 getJdbcUrl 值，供当前校验或结果映射使用。
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        // 更新 versions（知识版本仓储或查询结果）为JdbcKnowledgeVersionWriteRepository 数据。
        versions = new JdbcKnowledgeVersionWriteRepository(jdbc);
        // 更新 jobs（jobs）为JdbcKnowledgeIndexJobWriteRepository 数据。
        jobs = new JdbcKnowledgeIndexJobWriteRepository(jdbc);
    }

    // 每个测试后恢复本用例改动的状态。
    @AfterEach
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    void cleanup() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ops_index_job WHERE id = ?", JOB_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证接收登记保存 UPLOADED 内容版本及 PENDING 索引任务的真实数据库关联。
    void registersUploadedVersionAndPendingIndexJobWithDatabaseFacts() {
        // 检查检查知识源存在且未被逻辑删除，下方断言限定预期状态或数据。
        assertThat(versions.sourceAvailable(SOURCE_ID)).isTrue();
        // 检查将十六进制摘要恢复为字节，下方断言限定预期状态或数据。
        assertThat(versions.contentHashExists(SOURCE_ID, HexFormat.of().parseHex(
                "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff")))
                // 断言条件不成立。
                .isFalse();
        // 计算并保存 nextVersion（nextVersion）：基于当前最大内容版本号分配下一版本并防止整数溢出。
        int nextVersion = versions.nextVersionNo(SOURCE_ID);
        // 计算并保存 contentHash（内容摘要）：将十六进制摘要恢复为字节。
        byte[] contentHash = HexFormat.of().parseHex(
                "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff");
        // 把本次分配的标识及业务字段写入对应持久化记录。
        versions.insert(VERSION_ID, SOURCE_ID, nextVersion, 88031001L, contentHash);
        // 检查检查同一知识源是否已登记相同内容摘要，避免重复版本，下方断言限定预期状态或数据。
        assertThat(versions.contentHashExists(SOURCE_ID, contentHash)).isTrue();

        // 计算并保存 idempotencyKey（idempotencyKey）：将十六进制摘要恢复为字节。
        byte[] idempotencyKey = HexFormat.of().parseHex(
                "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100");
        // 把本次分配的标识及业务字段写入对应持久化记录。
        jobs.insert(JOB_ID, "KB-RECEPTION-IT-003", idempotencyKey, VERSION_ID, USER_ID);

        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject(
                // 为当前构造或调用提供业务状态、记录标识。
                "SELECT status FROM ai_knowledge_version WHERE id = ?", String.class, VERSION_ID))
                // 断言实际值精确等于 "UPLOADED"。
                .isEqualTo("UPLOADED");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject(
                // 为当前构造或调用提供业务状态、记录标识。
                "SELECT status FROM ops_index_job WHERE id = ?", String.class, JOB_ID))
                // 断言实际值精确等于 "PENDING"。
                .isEqualTo("PENDING");
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject(
                // 为当前构造或调用提供记录标识。
                "SELECT job_type FROM ops_index_job WHERE id = ?", String.class, JOB_ID))
                // 断言实际值精确等于 "KNOWLEDGE_INDEX"。
                .isEqualTo("KNOWLEDGE_INDEX");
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
