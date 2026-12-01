// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;

// 引入目录应用层CatalogProductIndexQueryService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入 JdbcBrandRepository，在隔离数据库上验证真实 JDBC 查询。
import com.example.smartmall.catalog.infrastructure.JdbcBrandRepository;
// 引入 JdbcCategoryRepository，在隔离数据库上验证真实 JDBC 查询。
import com.example.smartmall.catalog.infrastructure.JdbcCategoryRepository;
// 引入 JdbcProductAdministrationRepository，在隔离数据库上验证真实 JDBC 查询。
import com.example.smartmall.catalog.infrastructure.JdbcProductAdministrationRepository;
// 引入 JdbcProductIndexAttributeRepository，在隔离数据库上验证真实 JDBC 查询。
import com.example.smartmall.catalog.infrastructure.JdbcProductIndexAttributeRepository;
// 引入 JdbcProductProjectionStateRepository，在隔离数据库上验证真实 JDBC 查询。
import com.example.smartmall.catalog.infrastructure.JdbcProductProjectionStateRepository;
// 引入JSON 序列化与解析器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入定位测试种子 SQL 的文件路径类型。
import java.nio.file.Path;
// 引入建立测试 JDBC 连接的工具。
import java.sql.DriverManager;
// 引入执行测试数据库结构迁移的工具。
import org.flywaydb.core.Flyway;
// 引入标记整组测试初始化方法的注解。
import org.junit.jupiter.api.BeforeAll;
// 引入标记逐测试初始化方法的注解。
import org.junit.jupiter.api.BeforeEach;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入包装种子 SQL 文件路径的资源类型。
import org.springframework.core.io.FileSystemResource;
// 引入读写隔离测试数据库的工具。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入为测试 JDBC 工具提供数据源的类型。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入执行测试种子 SQL 的工具。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入隔离 MySQL 测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入声明受 Testcontainers 管理容器的注解。
import org.testcontainers.junit.jupiter.Container;
// 引入启用隔离容器生命周期的注解。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Exercises catalog facts in an isolated database; never uses the developer's MySQL volume. */
// 由 Testcontainers 管理本类测试容器的启动和释放。
@Testcontainers
// 验证基于数据库事实的商品索引投影的业务行为、错误边界及返回数据。
class CatalogProductIndexQueryIT {
    // 声明由测试框架管理的隔离容器实例。
    @Container
    // 创建本组独享的 MySQL 容器定义，避免访问开发数据库。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 为本组隔离测试指定独立数据库名称。
            .withDatabaseName("catalog_index_it").withUsername("index_test").withPassword("test_password");
    // 保存隔离数据库 JDBC 访问入口，供本组用例复用。
    private static JdbcTemplate jdbc;
    private static CatalogProductIndexQueryService service;

    // 整组测试开始前准备共享的隔离数据库与服务。
    @BeforeAll
    // 为每个测试准备默认登录身份、数据库授权和仓储返回值，个别用例再覆盖异常场景。
    static void setup() throws Exception {
        // 为隔离容器配置 Flyway 迁移，建立与应用一致的测试数据库结构。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 指定正式迁移脚本位置、关闭占位符替换并禁止 Flyway clean。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true)
                // 执行数据库结构迁移，为目录事实测试准备表和约束。
                .load().migrate();
        // 打开隔离数据库连接，并在初始化种子数据后自动关闭连接。
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 仅向隔离 MySQL 容器导入目录演示种子 SQL，供投影用例使用。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(
                    // 定位部署目录中的固定商品目录种子 SQL。
                    Path.of("../deploy/seed/catalog-demo.sql")));
        }
        // 将隔离 MySQL 连接包装成 JDBC 数据源，供真实仓储测试使用。
        jdbc = new JdbcTemplate(new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()));
        // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
        service = new CatalogProductIndexQueryService(new JdbcProductAdministrationRepository(jdbc, new ObjectMapper()),
                // 构造 JdbcCategoryRepository，作为本场景的确定输入或依赖。
                new JdbcCategoryRepository(jdbc), new JdbcBrandRepository(jdbc),
                // 构造 JdbcProductIndexAttributeRepository，作为本场景的确定输入或依赖。
                new JdbcProductIndexAttributeRepository(jdbc), new JdbcProductProjectionStateRepository(jdbc));
    }

    // 每个测试用例执行前调用初始化方法。
    @BeforeEach
    // 在每次索引投影用例前恢复分类、品牌、SKU 和属性的启用状态。
    void restoreFacts() {
        // 将测试分类的启用或业务状态设为 'ENABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_category SET status = 'ENABLED' WHERE id IN (88001001,88001011)");
        // 将测试品牌的启用或业务状态设为 'ENABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_brand SET status = 'ENABLED' WHERE id = 88002001");
        // 修改SKU的软删除标记，模拟删除或恢复后的可见性。
        jdbc.update("UPDATE mall_sku SET status = 'ENABLED', deleted_at = NULL WHERE product_id = 88010001");
        // 将测试属性的启用或业务状态设为 'ENABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_attribute SET status = 'ENABLED' WHERE id = 88003002");
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证索引投影只包含启用且未删除的 SKU、完整分类祖先路径和真实商品属性。
    void exportsEnabledSkusCategoryAncestorsAndActualAttributes() {
        // 将测试SKU的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_sku SET status = 'DISABLED' WHERE id = 88020002");
        // 修改SKU的软删除标记，模拟删除或恢复后的可见性。
        jdbc.update("UPDATE mall_sku SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = 88020003");
        var view = service.findIndexable(88010001).orElseThrow();
        // 核对结果与预期数据完全一致，并保留预期顺序。
        assertThat(view.categoryPath()).containsExactly("88001001", "88001011");
        // 提取结果中的指定业务字段，继续核对内容及顺序。
        assertThat(view.skus()).extracting("id").containsExactly(88020001L);
        // 提取结果中的指定业务字段，继续核对内容及顺序。
        assertThat(view.attributes()).extracting("code").containsExactly("DEMO_FEATURE");
        // 断言乐观锁版本等于预期值。
        assertThat(view.version()).isEqualTo(2);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证未发布、不存在或祖先分类被停用的商品不会生成可索引视图。
    void unpublishedMissingOrAncestorDisabledProductsAreNotIndexable() {
        // 断言结果为空。
        assertThat(service.findIndexable(88010009)).isEmpty();
        // 断言结果为空。
        assertThat(service.findIndexable(88010010)).isEmpty();
        // 断言结果为空。
        assertThat(service.findIndexable(999999)).isEmpty();
        // 将测试分类的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_category SET status = 'DISABLED' WHERE id = 88001001");
        // 断言结果为空。
        assertThat(service.findIndexable(88010001)).isEmpty();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证所有 SKU 均被停用时，即使商品存在也不向搜索索引输出视图。
    void allSkusDisabledMakesProductNonIndexable() {
        // 将测试SKU的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_sku SET status = 'DISABLED' WHERE product_id = 88010001");
        // 断言结果为空。
        assertThat(service.findIndexable(88010001)).isEmpty();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证被停用的品牌和属性从索引读模型中剔除。
    void disabledBrandAndAttributeDoNotLeakIntoReadModel() {
        // 将测试品牌的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_brand SET status = 'DISABLED' WHERE id = 88002001");
        // 将测试属性的启用或业务状态设为 'DISABLED'，构造对应筛选或写入前提。
        jdbc.update("UPDATE mall_attribute SET status = 'DISABLED' WHERE id = 88003002");
        var view = service.findIndexable(88010001).orElseThrow();
        // 断言品牌 ID为空值。
        assertThat(view.brandId()).isNull();
        // 断言结果为空。
        assertThat(view.brandName()).isEmpty();
        // 断言商品属性为空。
        assertThat(view.attributes()).isEmpty();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证不可搜索和软删除商品的投影快照仍保留当前版本，供索引同步判断新旧状态。
    void projectionSnapshotPreservesCurrentVersionForUnsearchableAndDeletedProducts() {
        var visible = service.snapshot(88010001).orElseThrow();
        // 断言可索引商品视图存在。
        assertThat(visible.product()).isPresent();
        // 断言乐观锁版本等于预期值。
        assertThat(visible.version()).isEqualTo(2);
        var unpublished = service.snapshot(88010009).orElseThrow();
        // 断言可索引商品视图为空。
        assertThat(unpublished.product()).isEmpty();
        // 修改商品的软删除标记，模拟删除或恢复后的可见性。
        jdbc.update("UPDATE mall_product SET deleted_at = CURRENT_TIMESTAMP(3) WHERE id = 88010001");
        // 在临时改变数据库事实后执行断言，并由 finally 恢复测试数据。
        try {
            var deleted = service.snapshot(88010001).orElseThrow();
            // 断言可索引商品视图为空。
            assertThat(deleted.product()).isEmpty();
            // 断言乐观锁版本等于预期值。
            assertThat(deleted.version()).isEqualTo(2);
        // 修改商品的软删除标记，模拟删除或恢复后的可见性。
        } finally { jdbc.update("UPDATE mall_product SET deleted_at = NULL WHERE id = 88010001"); }
        // 断言结果为空。
        assertThat(service.snapshot(999999)).isEmpty();
    }
}
