// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入部署资源隔离配置相关类型，供当前集成场景装配与验证。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.ProductSearchVersionService;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcBrandRepository;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcCategoryRepository;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcProductAdministrationRepository;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcProductIndexAttributeRepository;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcProductProjectionStateRepository;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.JdbcProductSearchVersionRepository;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductIndexAssembler;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductIndexingService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductOutboxCompletionService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductOutboxLeaseService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductOutboxWorkerService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.JdbcProductOutboxRepository;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.Path;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.DriverManager;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Map;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import org.apache.http.HttpHost;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import org.elasticsearch.client.RestClient;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.AfterAll;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeAll;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeEach;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring 事务代理构造支持。
import org.springframework.aop.framework.ProxyFactory;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.core.io.FileSystemResource;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.interceptor.TransactionInterceptor;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionSynchronizationManager;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 使用真实 MySQL 和带 IK 的 ES；向量为本地合成值，测试资源与开发索引、模型接口隔离。
/** Real MySQL + ES/IK; synthetic test vectors never reach developer indices or model APIs. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证商品 Outbox 写入搜索索引与回执的集成行为。
class ProductOutboxWorkerIT {
    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("product_worker_it").withUsername("worker_test").withPassword("test_password");
    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            // 设置单节点、测试认证或内存等容器环境参数。
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            // 将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数。
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            // 等待容器实际服务健康或端口就绪后再运行用例。
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    private static JdbcTemplate jdbc;
    // 保存 事务边界控制器，供本类场景共享。
    private static DataSourceTransactionManager tx;
    // 保存 Elasticsearch HTTP 传输层，供本类场景共享。
    private static RestClientTransport transport;
    // 保存 Elasticsearch 客户端，供本类场景共享。
    private static ElasticsearchClient es;
    // 保存 商品目录快照查询服务，供本类场景共享。
    private static CatalogProductIndexQueryService catalog;
    // 保存 任务租约服务，供本类场景共享。
    private static ProductOutboxLeaseService leases;
    // 保存 索引完成确认服务，供本类场景共享。
    private static ProductOutboxCompletionService completion;
    // 保存 搜索物理索引与契约初始化器，供本类场景共享。
    private static ProductSearchIndexProvisioner provisioner;

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 初始化共享测试依赖、数据库结构和客户端。
    static void setup() throws Exception {
        // 创建连接测试 MySQL 的数据源。
        var dataSource = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                // 关闭 SQL 占位替换并禁用迁移清库，避免误改脚本文本或数据库结构。
                .placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try (var connection = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            // 确定当前场景的验收证据或合成资源文件路径。
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));
        }
        // 创建直接核对数据库事实的 SQL 模板。
        jdbc = new JdbcTemplate(dataSource);
        // 创建数据库事务管理器。
        tx = new DataSourceTransactionManager(dataSource);
        // 组合商品、分类、品牌、属性与投影状态仓储，读取完整目录索引快照。
        catalog = transactional(new CatalogProductIndexQueryService(new JdbcProductAdministrationRepository(jdbc,
                // 创建 JSON 编解码器。
                new ObjectMapper()), new JdbcCategoryRepository(jdbc), new JdbcBrandRepository(jdbc),
                // 创建 JdbcProductIndexAttributeRepository，通过真实 SQL 读取或写入相应业务记录。
                new JdbcProductIndexAttributeRepository(jdbc), new JdbcProductProjectionStateRepository(jdbc)));
        // 创建 JdbcProductOutboxRepository，通过真实 SQL 读取或写入相应业务记录。
        var repository = new JdbcProductOutboxRepository(jdbc);
        // 装配事件领取和续租服务，以当前所有者、令牌与有效期约束并发工作线程。
        leases = transactional(new ProductOutboxLeaseService(repository));
        // 组合任务仓储与搜索确认服务，使事件、任务和商品确认版本在同一事务提交。
        completion = transactional(new ProductOutboxCompletionService(repository,
                // 装配搜索版本确认服务，只在索引结果被核对后推进 MySQL 确认版本。
                transactional(new ProductSearchVersionService(new JdbcProductSearchVersionRepository(jdbc)))));
        // 创建 ES HTTP 传输层与 JSON 映射。
        transport = new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(), ES.getMappedPort(9200)))
                // 完成不可变 HTTP 请求构造，供客户端发送。
                .build(), new JacksonJsonpMapper());
        // 创建真实 ES 客户端。
        es = new ElasticsearchClient(transport);
        // 按部署命名空间管理物理索引、映射契约与读别名。
        provisioner = new ProductSearchIndexProvisioner(new ElasticsearchTemplate(es),
                // 设置测试部署隔离的资源命名空间。
                new DeploymentResourceProperties("test", "test", "test", "product-worker-it"),
                // 构造 ProductSearchIndexProperties 的测试配置，固定功能开关、批量和超时等行为。
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
        // 按配置创建并验证物理索引契约。
        provisioner.provision();
    }

    // 在本类全部用例后释放共享资源。
    @AfterAll
    // 释放测试创建的连接、传输层或线程资源。
    static void close() throws Exception { if (transport != null) transport.close(); }

    // 在每个用例前准备隔离状态。
    @BeforeEach
    // 重置当前用例的数据库、故障开关或服务状态。
    void reset() throws Exception {
        // 移除索引任务中的测试记录，使当前场景从指定数据状态开始。
        jdbc.update("DELETE FROM ops_index_job");
        // 更新Outbox 事件的 status = 'PUBLISHED', retry_count = 0, lease_owner = NULL,，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET status = 'PUBLISHED', retry_count = 0, lease_owner = NULL, "
                // 保存 lease_token、NULL、lease_until、NULL、heartbeat_at，供后续测试步骤使用。
                + "lease_token = NULL, lease_until = NULL, heartbeat_at = NULL");
        // 更新Outbox 事件的 status = 'NEW', aggregate_version = 2, event_type = 'PRODUCT_UPSERT'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET status = 'NEW', aggregate_version = 2, event_type = 'PRODUCT_UPSERT' "
                // 保存 当前测试记录标识，供后续测试步骤使用。
                + "WHERE id = 88070001");
        // 更新商品的 version = 2, search_version = 0, status = 'ON_SALE'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE mall_product SET version = 2, search_version = 0, status = 'ON_SALE' WHERE id = 88010001");
        // delete_by_query 会保留 ES 外部版本墓碑，不能重置测试版本时钟。
        // delete_by_query leaves Elasticsearch external-version tombstones behind;
        // 因此每个用例重新建立测试索引，让版本比较从全新索引开始。
        // recreate the test index so each case starts with a genuinely fresh version clock.
        // 保存 物理索引名称，供后续测试步骤使用。
        var physicalIndex = provisioner.configuredContract().physicalIndexName();
        // 当 es.indices().exists(request -> request.index(physicalIndex)).value() 成立时进入该场景分支。
        if (es.indices().exists(request -> request.index(physicalIndex)).value()) {
            // 删除本用例指定的测试物理索引，模拟缺失实例或隔离版本时钟。
            es.indices().delete(request -> request.index(physicalIndex));
        }
        // 按配置创建并验证物理索引契约。
        provisioner.provision();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 领取商品更新事件，实际写入并读回 ES 后，才确认 MySQL 的搜索版本。
    void acquiredUpsertWritesAndReadsBackEsThenConfirmsMysql() throws Exception {
        // 组合实际目录、索引与租约服务，并注入可控的合成向量客户端。
        var result = worker(false).process(leases.claim("worker", 1).getFirst(), "worker");
        // 断言 调用返回结果等于 new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null)。
        assertThat(result).isEqualTo(new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null));
        // 按命名空间与代际计算测试物理索引名。
        var source = es.get(request -> request.index(provisioner.configuredContract().physicalIndexName())
                // 绑定商品文档主键并读回 ES 原始内容，核对实际投影。
                .id("88010001"), Map.class).source();
        // 断言 状态 字段值等于 "ON_SALE"。
        assertThat(source.get("status")).isEqualTo("ON_SALE");
        // 断言 版本 字段值等于 2。
        assertThat(((Number) source.get("version")).longValue()).isEqualTo(2);
        // 选取商品的 search_version 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class))
                // 断言 上一行选定的业务结果等于 2。
                .isEqualTo(2);
        // 选取Outbox 事件的 status 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                // 断言 上一行选定的业务结果等于 "PUBLISHED"。
                .isEqualTo("PUBLISHED");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证迟到更新事件读取当前下架事实，只写墓碑且不调用向量模型。
    void delayedUpsertAfterOffSaleProducesCurrentTombstoneWithoutEmbedding() throws Exception {
        // 更新商品的 status = 'OFF_SALE', version = 3，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE mall_product SET status = 'OFF_SALE', version = 3 WHERE id = 88010001");
        // 选取worker(true).process(leases.claim("worker", 1).getFirst(), "worker").status()作为断言对象，后续检查其值、状态或可见性。
        assertThat(worker(true).process(leases.claim("worker", 1).getFirst(), "worker").status())
                // 断言 上一行选定的业务结果等于 ProductOutboxWorkerService.Status.CONFIRMED。
                .isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        // 按命名空间与代际计算测试物理索引名。
        var source = es.get(request -> request.index(provisioner.configuredContract().physicalIndexName())
                // 绑定商品文档主键并读回 ES 原始内容，核对实际投影。
                .id("88010001"), Map.class).source();
        // 断言 状态 字段值等于 "OFF_SALE"。
        assertThat(source.get("status")).isEqualTo("OFF_SALE");
        // 断言 版本 字段值等于 3。
        assertThat(((Number) source.get("version")).longValue()).isEqualTo(3);
        // 对来源代际或来源数据排除指定字段，验证当前场景的数据约束。
        assertThat(source).doesNotContainKey("embedding");
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证迟到删除事件不能隐藏已重新上架的当前商品。
    void delayedDeleteAfterRepublishCannotHideCurrentProduct() throws Exception {
        // 更新Outbox 事件的 event_type = 'PRODUCT_DELETE', aggregate_version = 3，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET event_type = 'PRODUCT_DELETE', aggregate_version = 3 WHERE id = 88070001");
        // 更新商品的 status = 'ON_SALE', version = 4，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE mall_product SET status = 'ON_SALE', version = 4 WHERE id = 88010001");
        // 选取worker(false).process(leases.claim("worker", 1).getFirst(), "worker")作为断言对象，后续检查其值、状态或可见性。
        assertThat(worker(false).process(leases.claim("worker", 1).getFirst(), "worker"))
                // 断言 上一行选定的业务结果等于 new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null)。
                .isEqualTo(new ProductOutboxWorkerService.Result(ProductOutboxWorkerService.Status.CONFIRMED, null));
        // 按命名空间与代际计算测试物理索引名。
        var source = es.get(request -> request.index(provisioner.configuredContract().physicalIndexName())
                // 绑定商品文档主键并读回 ES 原始内容，核对实际投影。
                .id("88010001"), Map.class).source();
        // 断言 状态 字段值等于 "ON_SALE"。
        assertThat(source.get("status")).isEqualTo("ON_SALE");
        // 断言 版本 字段值等于 4。
        assertThat(((Number) source.get("version")).longValue()).isEqualTo(4);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证配额耗尽时不写向量，也不确认商品搜索版本。
    void quotaFailureNeverConfirmsOrWritesAVector() throws Exception {
        // 组合实际目录、索引与租约服务，并注入可控的合成向量客户端。
        var result = worker(true).process(leases.claim("worker", 1).getFirst(), "worker");
        // 断言 result.failure()等于 ProductIndexFailure.MODEL_QUOTA_EXHAUSTED。
        assertThat(result.failure()).isEqualTo(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED);
        // 选取Outbox 事件的 status 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                // 断言 上一行选定的业务结果等于 "DEAD"。
                .isEqualTo("DEAD");
        // 断言 商品的 search_version 查询值为零。
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class)).isZero();
        // 断言 es.count(request -> request.index(provisioner.configuredContract().physicalIndexName())).count…为零。
        assertThat(es.count(request -> request.index(provisioner.configuredContract().physicalIndexName())).count()).isZero();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证模型每日调用上限会终止任务，不自动重试也不写 ES。
    void dailyCallLimitMarksDeadWithoutAutomaticRetryOrEsWrite() throws Exception {
        // 模拟限流异常以验证终止和重试策略。
        var worker = worker(texts -> { throw new com.example.smartmall.shared.error.RateLimitException(3600); });
        // 选取worker.process(leases.claim("worker", 1).getFirst(), "worker").failure()作为断言对象，后续检查其值、状态或可见性。
        assertThat(worker.process(leases.claim("worker", 1).getFirst(), "worker").failure())
                // 断言 上一行选定的业务结果等于 ProductIndexFailure.MODEL_DAILY_CALL_LIMIT。
                .isEqualTo(ProductIndexFailure.MODEL_DAILY_CALL_LIMIT);
        // 选取Outbox 事件的 status 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                // 断言 上一行选定的业务结果等于 "DEAD"。
                .isEqualTo("DEAD");
        // 选取索引任务的 error_code 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE outbox_event_id = 88070001", String.class))
                // 断言 上一行选定的业务结果等于 "MODEL_DAILY_CALL_LIMIT"。
                .isEqualTo("MODEL_DAILY_CALL_LIMIT");
        // 断言 es.count(request -> request.index(provisioner.configuredContract().physicalIndexName())).count…为零。
        assertThat(es.count(request -> request.index(provisioner.configuredContract().physicalIndexName())).count()).isZero();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 通过实际轮询调度器处理事件并确认投影，过程中不执行全量索引发布。
    void scheduledPollRunsRealWorkerAndConfirmsProjectionWithoutPublishingAlias() {
        // 创建场景所需线程池，支持受控并发或心跳调度。
        var scheduler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        // 构造 ProductOutboxWorkerProperties 的测试配置，固定功能开关、批量和超时等行为。
        var properties = new com.example.smartmall.search.application.ProductOutboxWorkerProperties();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 装配实际工作执行器，在当前租约下运行商品投影并管理心跳。
            var executor = new com.example.smartmall.search.application.ProductOutboxJobExecutor(leases,
                    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                    worker(false), scheduler, properties, java.time.Clock.systemUTC());
            // 装配实际轮询入口，领取可处理事件并交给工作执行器。
            new com.example.smartmall.search.application.ProductOutboxJobScheduler(leases, executor, properties).poll();
            // 选取Outbox 事件的 status 查询值作为断言对象，后续检查其值、状态或可见性。
            assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id = 88070001", String.class))
                    // 断言 上一行选定的业务结果等于 "PUBLISHED"。
                    .isEqualTo("PUBLISHED");
            // 选取商品的 search_version 查询值作为断言对象，后续检查其值、状态或可见性。
            assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id = 88010001", Long.class))
                    // 断言 上一行选定的业务结果等于 2。
                    .isEqualTo(2);
        // 无论断言是否成功，都回收测试执行器。
        } finally { scheduler.shutdownNow(); }
    }

    // 组合实际目录、索引与租约服务，并注入可控的合成向量客户端。
    // 参数 quotaFailure：本场景传入的 boolean 类型参数。
    private ProductOutboxWorkerService worker(boolean quotaFailure) {
        // 返回worker(texts -> {，供场景后续操作或断言复用。
        return worker(texts -> {
            // 按 (quotaFailure) 条件决定是否处理当前请求或退出等待。
            if (quotaFailure) throw new EmbeddingQuotaExhaustedException();
            // 构造指定维度的合成向量，并返回该测试对象。
            return List.of(new EmbeddingVector(0, List.of(0.1, 0.2)));
        });
    }

    // 组合实际目录、索引与租约服务，并注入可控的合成向量客户端。
    // 参数 embeddings：向量生成请求计数器或客户端。
    private ProductOutboxWorkerService worker(com.example.smartmall.embedding.domain.EmbeddingClient embeddings) {
        // 把商品目录事实组装为索引文档，并接入本场景可控的向量客户端。
        var assembler = new ProductIndexAssembler(texts -> {
            // 断言 当前线程是否处于数据库事务中为假。
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 返回embeddings.embed(texts)，供场景后续操作或断言复用。
            return embeddings.embed(texts);
        });
        // 组合目录组装、代际路由、向量复用与 ES 写入端口，执行实际商品投影。
        var indexing = transactional(new ProductIndexingService(provisioner, assembler, new ElasticsearchProductIndexStore(es),
                // 装配从数据库读取活跃及构建代际的路由服务，避免依赖进程内状态。
                transactional(new com.example.smartmall.search.application.ProductIndexRoutingService(
                        // 创建 JdbcProductIndexRoutingRepository，通过真实 SQL 读取或写入相应业务记录。
                        new com.example.smartmall.search.infrastructure.JdbcProductIndexRoutingRepository(jdbc))), new com.example.smartmall.search.infrastructure.ElasticsearchProductIndexReuseReader(es)));
        // 组合当前目录、租约、索引写入及完成确认服务，执行真实投影全流程，并返回该测试对象。
        return transactional(new ProductOutboxWorkerService(catalog, leases, indexing, completion));
    }

    // 限制测试代理或泛型映射处的编译告警。
    @SuppressWarnings("unchecked")
    // 通过 Spring 代理添加生产事务拦截器，使直接构造的服务仍执行真实事务边界。
    // 参数 target：被附加事务边界的服务实例。
    private static <T> T transactional(T target) {
        // 创建服务代理工厂以安装生产事务拦截器。
        var factory = new ProxyFactory(target);
        // 使用类代理以保留被测服务类型。
        factory.setProxyTargetClass(true);
        // 创建读取事务注解的 Spring 拦截器。
        var interceptor = new TransactionInterceptor();
        // 指定代理使用的真实数据库事务管理器。
        interceptor.setTransactionManager(tx);
        // 读取服务上的实际事务注解。
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        // 把事务拦截器加入测试代理调用链。
        factory.addAdvice(interceptor);
        // 返回(T) factory.getProxy()，供场景后续操作或断言复用。
        return (T) factory.getProxy();
    }
}
