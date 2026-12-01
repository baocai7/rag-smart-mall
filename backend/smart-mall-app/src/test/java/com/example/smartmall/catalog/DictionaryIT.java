// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 GET 请求构造器，通过测试上下文调用 HTTP 接口。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 JSON 路径断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 HTTP 状态断言工具。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入固定测试 JWT 签名材料提供器。
import com.example.smartmall.test.JwtTestKeys;
// 引入明确 UTF-8 字节编码的常量。
import java.nio.charset.StandardCharsets;
// 引入编码固定测试配置值的工具。
import java.util.Base64;
// 引入标记逐测试初始化方法的注解。
import org.junit.jupiter.api.BeforeEach;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入从测试上下文注入依赖的注解。
import org.springframework.beans.factory.annotation.Autowired;
// 引入自动配置 HTTP 测试客户端的注解。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入加载 Spring Boot 测试上下文的注解。
import org.springframework.boot.test.context.SpringBootTest;
// 引入读写测试 Redis 字符串缓存的工具。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入读写隔离测试数据库的工具。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入注册容器连接与测试配置的工具。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入标记动态测试配置方法的注解。
import org.springframework.test.context.DynamicPropertySource;
// 引入无需真实端口即可调用控制器的测试客户端。
import org.springframework.test.web.servlet.MockMvc;
// 引入通用隔离容器。
import org.testcontainers.containers.GenericContainer;
// 引入隔离 MySQL 测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入声明受 Testcontainers 管理容器的注解。
import org.testcontainers.junit.jupiter.Container;
// 引入启用隔离容器生命周期的注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入指定容器镜像的类型。
import org.testcontainers.utility.DockerImageName;

// 加载实际 Spring Boot 应用上下文，验证控制器到数据库的完整调用。
@SpringBootTest
// 注入 MockMvc，在测试进程内执行 HTTP 请求与响应断言。
@AutoConfigureMockMvc
// 由 Testcontainers 管理本类测试容器的启动和释放。
@Testcontainers
// 验证公开字典和 Redis 缓存链路的业务行为、错误边界及返回数据。
class DictionaryIT {

    // 保存TYPE_ID 测试夹具标识或固定输入，供本组用例复用。
    private static final long TYPE_ID = 9_400_001L;
    // 保存本组固定字典类型码，供本组用例复用。
    private static final String TYPE_CODE = "TEST_CATALOG_STATUS";
    // 保存本字典的缓存键，供本组用例复用。
    private static final String CACHE_KEY = "smart-mall:catalog:dictionary:v1:" + TYPE_CODE;
    // 保存固定测试用个人信息加密配置，供本组用例复用。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 保存固定测试用个人信息 HMAC 配置，供本组用例复用。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 声明由测试框架管理的隔离容器实例。
    @Container
    // 创建本组独享的 MySQL 容器定义，避免访问开发数据库。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            // 固定测试容器镜像版本，保持数据库或缓存行为可重复。
            DockerImageName.parse("mysql:8.0.36"))
            // 为本组隔离测试指定独立数据库名称。
            .withDatabaseName("smart_mall_dictionary_it")
            // 设置隔离测试数据库账号。
            .withUsername("smart_mall_test")
            // 设置隔离容器专用的固定测试密码。
            .withPassword("smart_mall_test_password")
            // 允许测试数据库创建所需函数或触发器，供故障和迁移场景使用。
            .withCommand("--log-bin-trust-function-creators=1");

    // 声明由测试框架管理的隔离容器实例。
    @Container
    // 定义本组独享的 Redis 容器，验证真实缓存行为。
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            // 固定测试容器镜像版本，保持数据库或缓存行为可重复。
            DockerImageName.parse("redis:7.2.14-alpine"))
            // 公开 Redis 容器端口，由动态属性读取实际映射端口。
            .withExposedPorts(6379);

    // 注册在容器启动后取得的动态连接配置。
    @DynamicPropertySource
    // 将隔离测试容器的连接信息和本用例所需配置注入 Spring 测试上下文。
    static void registerProperties(DynamicPropertyRegistry registry) {
        // 将隔离 MySQL 容器的JDBC 地址提供给测试数据源。
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 将隔离 MySQL 容器的测试用户名提供给测试数据源。
        registry.add("spring.datasource.username", MYSQL::getUsername);
        // 将隔离 MySQL 容器的测试密码提供给测试数据源。
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // 配置测试 Redis 主机地址。
        registry.add("spring.data.redis.host", REDIS::getHost);
        // 配置测试 Redis 端口，使用容器映射到宿主机的实际端口。
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 使用无密码的隔离 Redis 测试实例。
        registry.add("spring.data.redis.password", () -> "");
        // 将字典缓存有效期设置为 10 分钟，供 TTL 断言检查。
        registry.add("smart-mall.catalog.dictionary.cache-ttl", () -> "10m");
        // 注入固定测试用的 个人信息加密配置值，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        // 注入固定测试用的 个人信息 HMAC 配置值，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        // 注入固定测试用的 JWT 签名私钥，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 注入固定测试用的 JWT 验签公钥，供测试上下文初始化。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        // 注册测试前端源地址，满足安全配置初始化要求。
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        // 关闭本组未使用的 Elasticsearch 健康探测。
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        // 关闭 Redis 仓储自动扫描，避免引入本组无关依赖。
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        // 关闭测试上下文的接口文档生成，缩小初始化范围。
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存Spring HTTP 测试客户端，供本组用例复用。
    private MockMvc mockMvc;

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存隔离数据库 JDBC 访问入口，供本组用例复用。
    private JdbcTemplate jdbcTemplate;

    // 从 Spring 测试上下文注入真实测试依赖。
    @Autowired
    // 保存隔离 Redis 字符串访问入口，供本组用例复用。
    private StringRedisTemplate redisTemplate;

    // 每个测试用例执行前调用初始化方法。
    @BeforeEach
    // 在每个测试前重建本组测试数据，避免其他用例的写入影响断言；此方法只由测试生命周期调用。
    void resetState() {
        // 清除本字典测试的缓存键，确保每个用例从明确缓存状态开始。
        redisTemplate.delete(CACHE_KEY);
        // 仅按本组测试条件清除字典项夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_dict_item WHERE dict_type_id = ?", TYPE_ID);
        // 仅按本组测试条件清除字典类型夹具，为测试初始化准备可重复状态。
        jdbcTemplate.update("DELETE FROM sys_dict_type WHERE id = ?", TYPE_ID);
        // 向隔离测试数据库写入字典类型夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_dict_type
                  (id, type_code, type_name, description, enabled)
                VALUES (?, ?, 'Test catalog status', 'Integration test dictionary', 1)
                """, TYPE_ID, TYPE_CODE);
        // 向隔离测试数据库写入字典项夹具，供当前场景读取或修改。
        jdbcTemplate.update("""
                INSERT INTO sys_dict_item
                  (id, dict_type_id, item_code, item_name, sort_order, enabled)
                VALUES
                  (?, ?, 'SECOND', 'Second item', 20, 1),
                  (?, ?, 'FIRST', 'First item', 10, 1),
                  (?, ?, 'HIDDEN', 'Hidden item', 5, 0)
                """, 9_400_011L, TYPE_ID, 9_400_012L, TYPE_ID, 9_400_013L, TYPE_ID);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证公开字典类型码规范化、启用项过滤、稳定排序及缓存有效期。
    void publicReadNormalizesCodeAndReturnsOnlyEnabledItemsInStableOrder() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/test_catalog_status/items"))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对字典类型码为 TYPE_CODE。
                .andExpect(jsonPath("$.data.typeCode").value(TYPE_CODE))
                // 核对字典类型名称为 "Test catalog status"。
                .andExpect(jsonPath("$.data.typeName").value("Test catalog status"))
                // 核对描述为 "Integration test dictionary"。
                .andExpect(jsonPath("$.data.description").value("Integration test dictionary"))
                // 核对items 的元素数量为 2。
                .andExpect(jsonPath("$.data.items.length()").value(2))
                // 核对items[0].code（编码）为 "FIRST"。
                .andExpect(jsonPath("$.data.items[0].code").value("FIRST"))
                // 核对items[0].sortOrder（排序值）为 10。
                .andExpect(jsonPath("$.data.items[0].sortOrder").value(10))
                // 核对items[1].code（编码）为 "SECOND"。
                .andExpect(jsonPath("$.data.items[1].code").value("SECOND"));

        // 读取实际 Redis 字典缓存文本，核对回填及过滤结果。
        String cached = redisTemplate.opsForValue().get(CACHE_KEY);
        // 确认结果没有包含应过滤的记录或内部内容。
        assertThat(cached).contains(TYPE_CODE, "FIRST").doesNotContain("HIDDEN");
        // 断言字典缓存剩余秒数位于预期范围。
        assertThat(redisTemplate.getExpire(CACHE_KEY)).isBetween(540L, 600L);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证缓存命中不读取数据库新值，缓存损坏后回源 MySQL 并修复缓存。
    void cacheHitAvoidsMysqlAndCorruptEntryFallsBackAndRepairsCache() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对items[0].name（名称）为 "First item"。
                .andExpect(jsonPath("$.data.items[0].name").value("First item"));

        // 更新测试字典项字段，构造缓存、并发或详情读取场景。
        jdbcTemplate.update("""
                UPDATE sys_dict_item SET item_name = 'Updated first item'
                WHERE dict_type_id = ? AND item_code = 'FIRST'
                """, TYPE_ID);
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对items[0].name（名称）为 "First item"。
                .andExpect(jsonPath("$.data.items[0].name").value("First item"));

        // 将字典缓存故意写成非法 JSON，验证读取失败时回源并修复缓存。
        redisTemplate.opsForValue().set(CACHE_KEY, "not-json");
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                // 断言 HTTP 响应为 200，业务成功。
                .andExpect(status().isOk())
                // 核对items[0].name（名称）为 "Updated first item"。
                .andExpect(jsonPath("$.data.items[0].name").value("Updated first item"));
        // 断言结果包含预期内容。
        assertThat(redisTemplate.opsForValue().get(CACHE_KEY)).contains("Updated first item");
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证停用或不存在的字典都不会向公开接口暴露。
    void disabledOrMissingDictionaryIsNotVisible() throws Exception {
        // 将测试字典类型的启用或业务状态设为 0，构造对应筛选或写入前提。
        jdbcTemplate.update("UPDATE sys_dict_type SET enabled = 0 WHERE id = ?", TYPE_ID);

        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/{typeCode}/items", TYPE_CODE))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/MISSING_TYPE/items"))
                // 断言 HTTP 响应为 404，资源不存在或不可见。
                .andExpect(status().isNotFound())
                // 核对统一响应码为 "ERR-005"。
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证不符合类型码规则的字典请求返回参数错误。
    void invalidDictionaryCodeReturnsValidationError() throws Exception {
        // 通过 MockMvc 执行GET 测试请求，随后核对接口响应。
        mockMvc.perform(get("/api/v1/dictionaries/bad-code/items"))
                // 断言 HTTP 响应为 400，请求参数无效。
                .andExpect(status().isBadRequest())
                // 核对统一响应码为 "ERR-001"。
                .andExpect(jsonPath("$.code").value("ERR-001"));
    }

    // 将固定测试字符串按 UTF-8 编码后转成 Base64，满足测试配置的密钥格式要求。
    private static String base64(String value) {
        // 返回固定输入的 UTF-8 Base64 编码，用于测试配置。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
