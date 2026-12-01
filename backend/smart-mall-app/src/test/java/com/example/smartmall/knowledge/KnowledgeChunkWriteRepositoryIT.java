// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 KnowledgeChunkWriteRepository：定义含原始页码、正文和摘要的分块结果的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
// 引入 KnowledgeIndexedChunk：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
// 引入 JdbcKnowledgeChunkWriteRepository：在 ES 回读通过后幂等登记 MySQL 片段来源；已有记录必须和已验证内容完全一致。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeChunkWriteRepository;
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
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Flyway：Flyway 提供的类型或方法支持。
import org.flywaydb.core.Flyway;
// 引入 AfterEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.AfterEach;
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
// 引入 DockerImageName：隔离数据库或对象存储测试容器。
import org.testcontainers.utility.DockerImageName;

// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeChunkWriteRepository的正常路径、边界与失败保护。
class KnowledgeChunkWriteRepositoryIT {

    // 计算并保存 VERSION_ID（VERSION_ID）：88142004L。
    private static final long VERSION_ID = 88142004L;
    // 计算并保存 SOURCE_ID（SOURCE_ID）：88041001L。
    private static final long SOURCE_ID = 88041001L;
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private static JdbcTemplate jdbc;
    // 声明或接收 repository：持久化访问接口。
    private static KnowledgeChunkWriteRepository repository;

    // 声明当前集成测试使用的隔离容器。
    @Container
    // 建立 MYSQL（MYSQL）：MySQLContainer 数据。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 校验请求或文件内容并转换为业务可用的数据结构。
            DockerImageName.parse("mysql:8.0.36"))
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("smart_mall_knowledge_chunk_write_it")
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
        // 更新 repository（持久化访问接口）为JdbcKnowledgeChunkWriteRepository 数据。
        repository = new JdbcKnowledgeChunkWriteRepository(jdbc);
    }

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 插入知识版本样本。
    void insertVersion() {
        // 提供当前测试或业务映射需要的具体数据样本：JdbcKnowledgeVersionWriteRepository 数据。
        new JdbcKnowledgeVersionWriteRepository(jdbc).insert(VERSION_ID, SOURCE_ID, 99,
                // 使用 HexFormat 的 of 处理当前参数，结果用于本段业务约束校验。
                88031001L, HexFormat.of().parseHex(
                        "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"));
    }

    // 每个测试后恢复本用例改动的状态。
    @AfterEach
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    void cleanup() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ai_knowledge_chunk WHERE knowledge_version_id = ?", VERSION_ID);
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("DELETE FROM ai_knowledge_version WHERE id = ?", VERSION_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 registersVerifiedRowsAndAllowsIdenticalRetry：重试幂等性、退避时刻或允许条件符合约定。
    void registersVerifiedRowsAndAllowsIdenticalRetry() {
        // 计算并保存 chunks（ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合）：chunks()（ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合）。
        List<KnowledgeIndexedChunk> chunks = chunks();
        // 计算并保存 indexedAt（索引登记时间）：LocalDateTime.of(2026, 10, 12, 10, 0)。
        LocalDateTime indexedAt = LocalDateTime.of(2026, 10, 12, 10, 0);

        // 幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
        repository.registerIndexed(SOURCE_ID, VERSION_ID, chunks, indexedAt);
        // 幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
        repository.registerIndexed(SOURCE_ID, VERSION_ID, chunks, indexedAt.plusSeconds(1));

        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id = ?",
                // 声明 VERSION_ID，承载当前方法或结果结构的对应业务数据。
                Integer.class, VERSION_ID)).isEqualTo(2);
        // 检查参数化 SQL 查询所得业务记录，下方断言限定预期状态或数据。
        assertThat(jdbc.queryForObject(
                // 为当前构造或调用提供记录标识。
                "SELECT chunk_count FROM ai_knowledge_version WHERE id = ?", Integer.class, VERSION_ID))
                // 断言实际值精确等于 2。
                .isEqualTo(2);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsExistingRowWhenVerifiedPayloadDiffers：非法输入或不允许的状态不会进入后续写入。
    void rejectsExistingRowWhenVerifiedPayloadDiffers() {
        // 计算并保存 chunks（ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合）：chunks()（ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合）。
        List<KnowledgeIndexedChunk> chunks = chunks();
        // 幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
        repository.registerIndexed(SOURCE_ID, VERSION_ID, chunks, LocalDateTime.now());
        // 建立 changed（changed）：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
        KnowledgeIndexedChunk changed = new KnowledgeIndexedChunk(1, 1, 1, 4,
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "22:1");

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> repository.registerIndexed(SOURCE_ID, VERSION_ID,
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(changed, chunks.get(1)), LocalDateTime.now()))
                // 断言异常或对象类型为 IllegalStateException.class。
                .isInstanceOf(IllegalStateException.class)
                // 断言安全错误消息包含 "provenance"。
                .hasMessageContaining("provenance");
    }

    // 构造稳定片段序号、页码、正文和摘要样本。
    private static List<KnowledgeIndexedChunk> chunks() {
        // 返回固定样本或只读集合。
        return List.of(
                // 提供当前测试或业务映射需要的具体数据样本：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
                new KnowledgeIndexedChunk(1, 1, 1, 5,
                        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                        "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff", "22:1"),
                // 提供当前测试或业务映射需要的具体数据样本：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
                new KnowledgeIndexedChunk(2, 2, 2, 6,
                        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                        "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100", "22:2"));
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
