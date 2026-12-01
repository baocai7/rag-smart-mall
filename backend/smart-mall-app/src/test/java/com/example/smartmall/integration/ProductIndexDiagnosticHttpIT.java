// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.*;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch._types.VersionType;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.*;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicInteger;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 认证与权限支持。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.test.context.*;
// 引入 Spring 真实 Bean 的故障注入支持。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 // 关闭测试启动横幅；限制测试日志级别；启用springdoc.api-docs.enabled；关闭商品索引清理。
 "spring.main.banner-mode=off","logging.level.root=WARN","springdoc.api-docs.enabled=true","smart-mall.search.product-cleanup.enabled=false",
 // 关闭商品索引重建；关闭商品增量工作线程。
 "smart-mall.search.product-rebuild.enabled=false","smart-mall.search.product-worker.enabled=false",
 // 关闭知识索引工作线程；关闭RAG 恢复任务。
 "smart-mall.knowledge.index-worker.enabled=false","smart-mall.rag.recovery.enabled=false",
 // 关闭订单超时任务；关闭审计导出任务。
 "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 // 关闭对象存储集成；为测试对象存储提供合成认证值。
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 // 为测试对象存储提供合成认证值；指定本地测试上游或空地址；配置合成上游标识或空值。
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 // 指定本地测试上游或空地址；配置合成上游标识或空值；固定测试向量维度以匹配索引契约。
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 // 固定测试向量维度以匹配索引契约。
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 // 隔离测试索引命名空间。
 "smart-mall.deployment.elasticsearch-index-prefix=index-diagnostic-http-it",
 // 限定测试浏览器来源以验证 CORS。
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 // 配置合成的个人信息加密密钥。
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 // 配置合成的个人信息摘要密钥。
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 // 关闭ES 健康检查；关闭Redis 仓储扫描。
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 验证商品索引诊断快照的集成行为。
class ProductIndexDiagnosticHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 保存 PREFIX、测试登录口令，供本类场景共享。
    static final String PREFIX="index-diagnostic-http-it",PASSWORD="SyntheticDiagnostic123!";
    // 保存 商品主键起点，供本类场景共享。
    static final long PRODUCT=996200;
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            // 只使用本地已有镜像；隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withImagePullPolicy(n->false).withDatabaseName("product_diagnostic_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            // 只使用本地已有镜像；将容器服务端口映射到宿主随机端口。
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            // 只使用本地已有镜像；设置单节点、测试认证或内存等容器环境参数。
            .withImagePullPolicy(n->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            // 设置单节点、测试认证或内存等容器环境参数。
            .withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            // 将容器服务端口映射到宿主随机端口；等待真实依赖就绪后再开始用例。
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 把容器实际地址和合成 JWT 密钥注册为 Spring 测试配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        // 使用容器合成数据库口令；使用 Redis 容器实际宿主地址。
        // 使用容器合成数据库口令。
        // 使用 Redis 容器实际宿主地址。
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 设置测试 Elasticsearch 地址。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 使用测试专用 JWT 私钥进行签名。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder encoder;
    // 从测试上下文注入商品物理索引与别名管理器。
    @Autowired ProductSearchIndexProvisioner indexes;
    // 从测试上下文注入Elasticsearch 客户端。
    @Autowired ElasticsearchClient es;
    // 从测试上下文注入测试应用上下文。
    @Autowired org.springframework.context.ApplicationContext context;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean ElasticsearchProductIndexMetadataReader metadata;
    // 保存 真实 HTTP 客户端，供本类场景共享。
    final HttpClient http=HttpClient.newHttpClient();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> requests=new ArrayList<>();
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建线程安全调用计数器。
    final AtomicInteger remoteReads=new AtomicInteger();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 验证运营和管理员可比较实时索引版本，诊断权限不会授予索引维护能力。
    @Test void operatorAndAdminCanCompareLiveVersionsWithoutGrantingMaintenanceActions()throws Exception {
        // 准备用户、角色与业务记录的合成夹具。
        seed();
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String admin=login("diagnostic_admin"),operator=login("diagnostic_operator"),customer=login("diagnostic_customer");
        // 读取操作审计的实际数据库事实，作为接口返回值之外的核对依据。
        int auditBefore=jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log",Integer.class);
        // 初始化指定代际的物理索引。
        // 设置测试索引读别名的目标代际。
        var one=indexes.provisionVersion(1);indexes.switchReadAlias(null);
        // 初始化指定代际的物理索引。
        var three=indexes.provisionVersion(3);
        // 将当前商品事实写入索引代际。
        write(one,PRODUCT,4,5,"ON_SALE",Long.toString(PRODUCT));
        // 将当前商品事实写入索引代际。
        write(one,996202,4,5,"OFF_SALE","996202");
        // 将当前商品事实写入索引代际。
        write(one,996204,4,5,"ON_SALE","other-source-id");
        // 将当前商品事实写入索引代际。
        write(one,996205,4,9,"ON_SALE","996205");
        // 将当前商品事实写入索引代际。
        write(one,996206,3,4,"ON_SALE","996206");
        // 将当前商品事实写入索引代际。
        write(one,996207,5,6,"ON_SALE","996207");
        // 将当前商品事实写入索引代际。
        write(one,996208,4,5,"ON_SALE","996208");
        // 将当前商品事实写入索引代际。
        write(three,PRODUCT,4,5,"ON_SALE",Long.toString(PRODUCT));
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(this::readMetadata).when(metadata).read(any(),anyLong());

        // 场景 anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        diagnostic("anonymous",PRODUCT,null,401);
        // 场景 wrong-role-with-both-grants：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        diagnostic("wrong-role-with-both-grants",PRODUCT,customer,403);
        // 场景 operator-current-live-version：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var current=diagnostic("operator-current-live-version",PRODUCT,operator,200);
        // 断言 当前状态中的 businessVersion等于 "4"。
        assertThat(current.path("businessVersion").asText()).isEqualTo("4");
        // 断言 当前状态中的 confirmedProjectionVersion等于 "2"。
        assertThat(current.path("confirmedProjectionVersion").asText()).isEqualTo("2");
        // 断言 当前状态中的 esSourceVersion等于 "4"。
        assertThat(current.path("esSourceVersion").asText()).isEqualTo("4");
        // 断言 当前状态中的 esExternalVersion等于 "5"。
        assertThat(current.path("esExternalVersion").asText()).isEqualTo("5");
        // 选取当前状态中的 lastIncrementalSuccessAt作为断言对象，后续检查其值、状态或可见性。
        assertThat(current.path("lastIncrementalSuccessAt").asText()).startsWith("2026-10-27T01:02:03");
        // 断言 当前状态中的 comparison等于 "VERSION_MATCH"。
        assertThat(current.path("comparison").asText()).isEqualTo("VERSION_MATCH");
        // 断言 diagnostic("admin-current",PRODUCT,admin,200)中的 comparison等于 "VERSION_MATCH"。
        assertThat(diagnostic("admin-current",PRODUCT,admin,200).path("comparison").asText()).isEqualTo("VERSION_MATCH");
        // 场景 scope-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("scope-query","GET",path(PRODUCT)+"?namespace=other",operator,400);
        // 场景 duplicate-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("duplicate-query","GET",path(PRODUCT)+"?limit=1&limit=1",operator,400);
        // 场景 noncanonical-id：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("noncanonical-id","GET","/admin/catalog/products/0996200/index-diagnostic",operator,400);
        // 场景 missing-sql-product：核对缺失资源场景的可见性和错误优先级，预期 404（资源不存在或不可见）。
        diagnostic("missing-sql-product",999999,operator,404);
        // 场景 missing-document：核对缺失资源场景的可见性和错误优先级。
        check("missing-document",996201,operator,"MISSING_DOCUMENT");
        // 场景 tombstone-current：发送该步骤的真实业务请求并保留响应供后续核对。
        check("tombstone-current",996202,operator,"VERSION_MATCH");
        // 断言 diagnostic("draft-absent",996203,operator,200)中的 comparison等于 "ABSENT_NOT_INDEXABLE"。
        assertThat(diagnostic("draft-absent",996203,operator,200).path("comparison").asText()).isEqualTo("ABSENT_NOT_INDEXABLE");
        // 场景 malformed-document：发送该步骤的真实业务请求并保留响应供后续核对。
        check("malformed-document",996204,operator,"INVALID_DOCUMENT");
        // 场景 external-version-conflict：发送该步骤的真实业务请求并保留响应供后续核对。
        check("external-version-conflict",996205,operator,"VERSION_CONFLICT");
        // 场景 es-behind：发送该步骤的真实业务请求并保留响应供后续核对。
        check("es-behind",996206,operator,"ES_BEHIND");
        // 场景 es-ahead：发送该步骤的真实业务请求并保留响应供后续核对。
        check("es-ahead",996207,operator,"ES_AHEAD");
        // 场景 off-sale-live-document：发送该步骤的真实业务请求并保留响应供后续核对。
        check("off-sale-live-document",996208,operator,"STATE_MISMATCH");

        // 撤销角色的当前权限关联，检验缓存或令牌不能替代数据库授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='index-job:manage'");
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { diagnostic("warm-jwt-permission-revoked",PRODUCT,operator,403); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally { jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='index-job:manage' WHERE r.role_code='PRODUCT_OPERATOR'"); }
        // 更新角色的 status='DISABLED'，构造当前测试需要的状态或故障条件。
        doAnswer(inv->{var result=readMetadata(inv);jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");return result;})
                // 把故障回调绑定到指定的监视方法。
                .when(metadata).read(any(),anyLong());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { diagnostic("role-revoked-after-es-read",PRODUCT,operator,403); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        // 更新角色的 status='ACTIVE'，构造当前测试需要的状态或故障条件。
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");doAnswer(this::readMetadata).when(metadata).read(any(),anyLong()); }
        // 更新商品的 version=5，构造当前测试需要的状态或故障条件。
        doAnswer(inv->{var result=readMetadata(inv);jdbc.update("UPDATE mall_product SET version=5 WHERE id=?",PRODUCT);return result;})
                // 把故障回调绑定到指定的监视方法。
                .when(metadata).read(any(),anyLong());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { diagnostic("product-changed-after-es-read",PRODUCT,operator,409); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        // 更新商品的 version=4，构造当前测试需要的状态或故障条件。
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        finally { jdbc.update("UPDATE mall_product SET version=4 WHERE id=?",PRODUCT);doAnswer(this::readMetadata).when(metadata).read(any(),anyLong()); }
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{var result=readMetadata(inv);switchAlias(one,three);return result;}).when(metadata).read(any(),anyLong());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { diagnostic("alias-changed-after-es-read",PRODUCT,operator,409); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        // 修改测试读别名指向，构造诊断所需实时索引状态。
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        finally { switchAlias(three,one);doAnswer(this::readMetadata).when(metadata).read(any(),anyLong()); }

        // 向商品索引代际路由状态写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,revision,updated_at) VALUES (?,3,3,2,5,UTC_TIMESTAMP(3))",PREFIX);
        // 场景 sql-route-alias-disagreement：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        diagnostic("sql-route-alias-disagreement",PRODUCT,operator,409);
        // 修改测试读别名指向，构造诊断所需实时索引状态。
        switchAlias(one,three);
        // 场景 persisted-generation-three：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var routed=diagnostic("persisted-generation-three",PRODUCT,operator,200);
        // 断言 routed中的 活跃索引代际等于 3。
        assertThat(routed.path("activeGeneration").asInt()).isEqualTo(3);
        // 断言 routed中的 routingRevision等于 5。
        assertThat(routed.path("routingRevision").asLong()).isEqualTo(5);
        // 断言 routed中的 物理索引名称等于 three.physicalIndexName()。
        assertThat(routed.path("physicalIndex").asText()).isEqualTo(three.physicalIndexName());
        // 断言 routed中的 comparison等于 "VERSION_MATCH"。
        assertThat(routed.path("comparison").asText()).isEqualTo("VERSION_MATCH");
        // 关闭当前资源或释放并发许可证。
        es.indices().close(r->r.index(three.physicalIndexName()));
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try { diagnostic("closed-active-index-unavailable",PRODUCT,operator,503); }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally { es.indices().open(r->r.index(three.physicalIndexName())); }
        // 场景 dependency-restored：发送该步骤的真实业务请求并保留响应供后续核对。
        check("dependency-restored",PRODUCT,operator,"VERSION_MATCH");
        // 场景 openapi：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var api=call("openapi","GET","/v3/api-docs/admin",null,200);
        // 断言 api中的 paths为真。
        assertThat(api.path("paths").has("/api/v1/admin/catalog/products/{productId}/index-diagnostic")).isTrue();
        // 断言 api中的 components、schemas为真。
        assertThat(api.path("components").path("schemas").has("ProductIndexDiagnostic")).isTrue();
        // 断言 context.getBeansOfType(ProductCleanupExecutor.class)为空集合或空值。
        assertThat(context.getBeansOfType(ProductCleanupExecutor.class)).isEmpty();
        // 断言 context.getBeansOfType(ProductRebuildExecutor.class)为空集合或空值。
        assertThat(context.getBeansOfType(ProductRebuildExecutor.class)).isEmpty();
        // 断言 Outbox 事件记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event",Integer.class)).isZero();
        // 断言 商品索引重建任务记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class)).isZero();
        // 断言 商品索引清理任务记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup",Integer.class)).isZero();
        // 断言 操作审计记录数等于 auditBefore。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log",Integer.class)).isEqualTo(auditBefore);
        // 断言 商品的 search_version 查询值等于 2。
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Long.class,PRODUCT)).isEqualTo(2);
        // 断言 es.indices().exists(r->r.index(target.physicalIndexName())).value()为真。
        for(var target:List.of(one,three))assertThat(es.indices().exists(r->r.index(target.physicalIndexName())).value()).isTrue();
        // 记录活跃索引代际、businessVersion、confirmedProjectionVersion、esSourceVersion，供最终验收证据核对。
        facts.putAll(Map.of("activeGeneration",3,"businessVersion",4,"confirmedProjectionVersion",2,"esSourceVersion",4,
                // 设置esExternalVersion、metadataPortReadsOutsideSqlTransaction、modelProvidersConfigured等结构化参数或证据字段。
                "esExternalVersion",5,"metadataPortReadsOutsideSqlTransaction",remoteReads.get(),"modelProvidersConfigured",false,
                // 设置outboxWrites、maintenanceIntents、diagnosticAuditWrites等结构化参数或证据字段。
                "outboxWrites",0,"maintenanceIntents",0,"diagnosticAuditWrites",0));
        // 记录fixtures，供最终验收证据核对。
        facts.put("fixtures",List.of("synthetic users/catalog and successful incremental history","explicit metadata-only documents, not a search quality dataset",
                // 补充当前合成请求、断言或证据的文本参数。
                "role/grant revoke-restore and catalog-version mutation after read","read alias1-to3 switch barriers and persisted route3",
                // 补充当前合成请求、断言或证据的文本参数。
                "close/reopen exact isolated generation3; no index deletion","all workers disabled, model endpoints blank"));
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed=true;
    }

    // 执行真实索引元数据读取，并在指定阶段注入撤权以验证最终授权复查。
    // 参数 inv：Mockito 真实方法调用上下文。
    Object readMetadata(org.mockito.invocation.InvocationOnMock inv)throws Throwable {
        // 断言 当前线程是否处于数据库事务中为假。
        // 原子累计一次调用或已完成事件。
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();remoteReads.incrementAndGet();
        // 返回inv.callRealMethod()，供场景后续操作或断言复用。
        return inv.callRealMethod();
    }
    // 写入当前场景的合成用户、角色与业务记录，为请求和 SQL 断言建立前置状态。
    void seed() {
        // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
        String hash=encoder.encode(PASSWORD);
        // 逐个处理 Map.of(996001L,"diagnostic_admin",996002L,"diagnostic_operator",996003L,"diagnostic_customer")…，验证每条记录或等待每个并发结果。
        for(var item:Map.of(996001L,"diagnostic_admin",996002L,"diagnostic_operator",996003L,"diagnostic_customer").entrySet())
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic diagnostic','ACTIVE')",item.getKey(),item.getValue(),hash);
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996002,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 向用户角色关联授予 CUSTOMER，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996003,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 向角色写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (996010,'DIAGNOSTIC_FIXTURE','Synthetic wrong role','ACTIVE')");
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (996003,996010)");
        // 补入角色权限关联，建立本场景需要的当前权限。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 996010,id FROM sys_permission WHERE permission_code IN ('catalog:manage','index-job:manage')");
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (996100,'DIAGNOSTIC','Synthetic category')");
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for(int n=0;n<9;n++) {
            // 保存 当前测试记录标识、n、业务状态、n、n，供后续测试步骤使用。
            // 保存 当前测试记录标识、n，供后续测试步骤使用。
            // 保存 业务状态、n、n、n，供后续测试步骤使用。
            long id=PRODUCT+n;String status=n==2||n==8?"OFF_SALE":n==3?"DRAFT":"ON_SALE";
            // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,search_version,created_by,updated_by) VALUES (?,?,996100,'Synthetic product',?,?,?,996001,996001)",id,"DIAG-"+n,status,n==3?0:4,n==0?2:n==3?0:4);
            // 向SKU写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT(),UNHEX(REPEAT('ab',32)),10,'ENABLED')",996300+n,id,"DIAG-SKU-"+n);
        }
        // 向索引任务写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,stage,status,progress_percent,target_version,started_at,finished_at) VALUES (996400,'DIAG-SUCCESS',UNHEX(REPEAT('ac',32)),'PRODUCT_UPSERT',996200,'DONE','SUCCEEDED',100,2,'2026-10-27 01:02:00','2026-10-27 01:02:03')");
    }
    // 向指定代际写入受控测试文档。
    // 参数 index：目标物理索引名；id：当前操作的业务主键；version：预期业务版本或配置版本；external：本场景传入的 long 类型参数；status：预期状态或记录的业务状态；sourceId：索引文档中的商品标识。
    void write(ProductSearchIndexContract index,long id,long version,long external,String status,String sourceId)throws Exception {
        // 按命名空间与代际计算测试物理索引名。
        es.index(r->r.index(index.physicalIndexName()).id(Long.toString(id)).version(external).versionType(VersionType.External)
                // 写入指定商品标识、版本与状态的合成索引文档，构造诊断对照。
                .document(Map.of("productId",sourceId,"version",version,"status",status)));
    }
    // 修改测试读别名指向，构造诊断所需实时索引状态。
    // 参数 from：历史发布来源代际；to：历史发布目标代际。
    void switchAlias(ProductSearchIndexContract from,ProductSearchIndexContract to)throws Exception {
        // 通过实际 ES 别名 API 原子调整读别名，构造指定活跃代际或别名保护状态。
        es.indices().updateAliases(r->r.actions(a->a.remove(v->v.index(from.physicalIndexName()).alias(from.readAlias()).mustExist(true)))
                // 将本次观察结果加入集合。
                .actions(a->a.add(v->v.index(to.physicalIndexName()).alias(to.readAlias()).isWriteIndex(false)
                        // 为当前测试依赖提供回调，在实际调用时按本场景设定处理参数和结果。
                        .filter(q->q.term(t->t.field("status").value("ON_SALE"))))));
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 account：合成登录账号。
    String login(String account)throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login"))
                // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                .header("Origin","http://localhost:5173").header("Content-Type","application/json")
                // 设置实际 HTTP 方法与请求体，保持测试通过真实协议入口执行。
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","login","status",response.statusCode()));
        // 断言 HTTP 响应状态码等于 200。
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        assertThat(response.statusCode()).isEqualTo(200);return JSON.readTree(response.body()).path("data").path("accessToken").asText();
    }
    // 计算当前配置项对应的接口路径。
    // 参数 id：当前操作的业务主键。
    String path(long id) {return "/admin/catalog/products/"+id+"/index-diagnostic";}
    // 调用商品索引诊断接口并提取业务数据。
    // 参数 name：验收步骤名称；id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期 HTTP 状态码。
    JsonNode diagnostic(String name,long id,String token,int expected)throws Exception {return call(name,"GET",path(id),token,expected).path("data");}
    // 核对指定诊断或业务结果的预期字段。
    // 参数 name：验收步骤名称；id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名；comparison：本场景传入的 String 类型参数。
    void check(String name,long id,String token,String comparison)throws Exception {assertThat(diagnostic(name,id,token,200).path("comparison").asText()).isEqualTo(comparison);}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期 HTTP 状态码。
    JsonNode call(String name,String method,String path,String token,int expected)throws Exception {
        // 保存 本次实际资源地址、请求资源路径，供后续测试步骤使用。
        String uri="http://127.0.0.1:"+port+(path.startsWith("/v3/")?"":"/api/v1")+path;
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder=HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(20));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if(token!=null)builder.header("Authorization","Bearer "+token);
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(builder.method(method,HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case",name,"status",response.statusCode()));
        // 断言 HTTP 响应状态码等于 expected。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);
        // 仅对成功或受理响应继续核对缓存策略和业务内容。
        if(expected==200&&!path.startsWith("/v3/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 按 (expected==503) 条件决定是否处理当前请求或退出等待。
        if(expected==503)assertThat(response.body()).doesNotContain("index_closed_exception","stack_trace","SyntheticDiagnostic");
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        return JSON.readTree(response.body());
    }
    // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
    @AfterEach void save()throws Exception {
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        var p=Path.of("target/gates/product-index-diagnostic-http.json");Files.createDirectories(p.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                // 设置验证范围等结构化参数或证据字段。
                "scope","Actual JWT/SQL/ES point diagnostic of current read-generation document metadata; no models or mutation from diagnostic endpoint",
                // 设置验证边界等结构化参数或证据字段。
                "limitations","Synthetic catalog/metadata documents and explicit SQL/alias barriers; version equality is not content/vector/search quality or a distributed snapshot. Last incremental success is history across generations, not last publication time."));
    }
}
