// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入知识附件与索引业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.knowledge.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入模型调用预算与状态相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.*;
// 引入本地 HTTP 服务，模拟可控模型响应或远程响应丢失。
import com.sun.net.httpserver.HttpServer;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.*;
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
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.*;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 使用真实登录、严格重建 HTTP 和自动工作线程；商品、媒体、SKU 与状态修改都通过实际 HTTP。
/** Real login, strict rebuild HTTP and automatic workers; product/media/SKU/status use production HTTP. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        // 关闭测试启动横幅；限制测试日志级别；启用springdoc.api-docs.enabled。
        "spring.main.banner-mode=off","logging.level.root=WARN","springdoc.api-docs.enabled=true",
        // 固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
        "spring.datasource.hikari.maximum-pool-size=2","spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
        // 启用商品索引重建；延后自动轮询，避免与手动故障交错争抢任务；固定 smart-mall.search.product-rebuild.scan-interval-ms 的测试值为 1000。
        "smart-mall.search.product-rebuild.enabled=true","smart-mall.search.product-rebuild.initial-delay-ms=0","smart-mall.search.product-rebuild.scan-interval-ms=1000",
        // 固定 smart-mall.search.product-rebuild.heartbeat-interval-ms 的测试值为 1000；固定 smart-mall.search.product-rebuild.batch-size 的测试值为 5；固定 smart-mall.search.product-rebuild.max-batch-run-time 的测试值为 30s；关闭RAG 恢复任务。
        "smart-mall.search.product-rebuild.heartbeat-interval-ms=1000","smart-mall.search.product-rebuild.batch-size=5","smart-mall.search.product-rebuild.max-batch-run-time=30s","smart-mall.rag.recovery.enabled=false",
        // 关闭知识索引工作线程；延后自动轮询，避免与手动故障交错争抢任务。
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.knowledge.index-worker.initial-delay-ms=0",
        // 固定 smart-mall.knowledge.index-worker.scan-interval-ms 的测试值为 1000；固定 smart-mall.knowledge.index-worker.heartbeat-interval-ms 的测试值为 1000；固定 smart-mall.knowledge.index-worker.max-run-time 的测试值为 30s。
        "smart-mall.knowledge.index-worker.scan-interval-ms=1000","smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000","smart-mall.knowledge.index-worker.max-run-time=30s",
        // 启用商品增量工作线程；延后自动轮询，避免与手动故障交错争抢任务。
        "smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initial-delay-ms=0",
        // 固定 smart-mall.search.product-worker.scan-interval-ms 的测试值为 1000；固定 smart-mall.search.product-worker.heartbeat-interval-ms 的测试值为 1000；固定 smart-mall.search.product-worker.max-run-time 的测试值为 30s；关闭订单超时任务；关闭审计导出任务。
        "smart-mall.search.product-worker.scan-interval-ms=1000","smart-mall.search.product-worker.heartbeat-interval-ms=1000","smart-mall.search.product-worker.max-run-time=30s","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        // 启用对象存储集成；固定 smart-mall.infrastructure.minio.connect-timeout 的测试值为 2s；固定 smart-mall.infrastructure.minio.read-timeout 的测试值为 3s；固定 smart-mall.infrastructure.minio.write-timeout 的测试值为 3s。
        "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.connect-timeout=2s","smart-mall.infrastructure.minio.read-timeout=3s","smart-mall.infrastructure.minio.write-timeout=3s",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 隔离测试索引命名空间。
        "smart-mall.deployment.elasticsearch-index-prefix=rebuild-workflow-http-it",
        // 固定测试向量维度以匹配索引契约；固定 smart-mall.search.knowledge.analyzer 的测试值为 ik_smart。
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        // 固定测试向量维度以匹配索引契约；固定 smart-mall.search.product.analyzer 的测试值为 ik_smart。
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        // 固定测试向量维度以匹配索引契约；固定合成向量模型名称；配置合成上游标识或空值。
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        // 固定 smart-mall.embedding.max-retries 的测试值为 0；固定 smart-mall.embedding.request-timeout 的测试值为 20s。
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        // 固定 smart-mall.chat.model-name 的测试值为 synthetic-chat；配置合成上游标识或空值；固定 smart-mall.chat.max-retries 的测试值为 0；固定 smart-mall.chat.request-timeout 的测试值为 3s。
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        // 固定 spring.elasticsearch.socket-timeout 的测试值为 5s；关闭ES 健康检查；关闭Redis 仓储扫描。
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 验证后台 HTTP 发起重建、发布和导购验收的集成行为。
class ProductRebuildWorkflowHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 保存 测试浏览器来源、测试登录口令，供本类场景共享。
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-rebuild-http",SECRET="synthetic-rebuild-http-secret",BUCKET="synthetic-rebuild-http";
    // 保存 抽取当前显式购物偏好的合成提示词、限定导购审核主题的合成提示词，供本类场景共享。
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    // 保存 包含预算与使用场景的合成用户提问，供本类场景共享。
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    // 保存 用于检索和引用的合成知识正文，供本类场景共享。
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。";
    // 创建线程安全调用计数器。
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    // 创建原子故障开关。
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    // 创建原子故障开关。
    // 创建线程安全调用计数器。
    static final AtomicBoolean BLOCK_NEXT=new AtomicBoolean();static final AtomicInteger BLOCKED=new AtomicInteger(),RELEASED=new AtomicInteger();
    // 创建并发信号闩以固定测试交错顺序。
    static volatile CountDownLatch entered=new CountDownLatch(0),release=new CountDownLatch(0);
    // 创建场景所需线程池，支持受控并发或心跳调度。
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("rebuild_workflow_http_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    // 声明真实 MinIO 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z").withImagePullPolicy(n->false)
            // 设置容器启动参数；将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数。
            .withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            // 等待容器实际服务健康或端口就绪后再运行用例。
            .waitingFor(Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false)
            // 设置单节点、测试认证或内存等容器环境参数。
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false")
            // 将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数；等待真实依赖就绪后再开始用例。
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名；使用容器合成数据库口令。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        // 使用容器合成数据库口令。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址；使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 容器实际宿主地址。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 设置测试 Elasticsearch 地址。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 固定 smart-mall.infrastructure.minio.endpoint 的测试值。
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 为测试对象存储提供合成认证值；固定 smart-mall.infrastructure.minio.bucket 的测试值。
        // 为测试对象存储提供合成认证值。
        // 固定 smart-mall.infrastructure.minio.bucket 的测试值。
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        // 指定本地测试上游或空地址。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用测试专用 JWT 私钥进行签名；使用测试专用 JWT 公钥验证令牌。
        // 使用测试专用 JWT 私钥进行签名。
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 保存 被测接口基础路径，供本类场景共享。
    static final String BASE="/admin/catalog/index-rebuilds";
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    // 从测试上下文注入测试用户密码编码器。
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;
    // 从测试上下文注入MinIO 对象存储客户端、商品物理索引初始化器、知识物理索引与契约初始化器。
    // 从测试上下文注入MinIO 对象存储客户端。
    // 从测试上下文注入商品物理索引初始化器。
    // 从测试上下文注入知识物理索引与契约初始化器。
    @Autowired io.minio.MinioClient minio;@Autowired ProductSearchIndexProvisioner productIndexes;@Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    // 从测试上下文注入Elasticsearch 客户端、模型调用预算状态端口、用于独立连接和连接池耗尽场景的数据源。
    // 从测试上下文注入Elasticsearch 客户端。
    // 从测试上下文注入模型调用预算状态端口。
    // 从测试上下文注入用于独立连接和连接池耗尽场景的数据源。
    @Autowired ElasticsearchClient es;@Autowired ModelCallBudgetStatusPort budget;@Autowired javax.sql.DataSource dataSource;
    // 从测试上下文注入测试应用上下文。
    @Autowired org.springframework.context.ApplicationContext context;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    // 创建可追加的场景结果集合。
    // 创建保留插入顺序的验收事实映射。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());final Map<String,Object> facts=new LinkedHashMap<>();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Guest(String id,String cookie) { }
    // 释放测试创建的连接、传输层或线程资源。
    // 释放对应信号闩，让等待线程继续处理。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void close(){release.countDown();MODEL.stop(0);THREADS.shutdownNow();}

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(360)
    // 通过真实管理员 HTTP 和自动工作线程验证取消、重建、发布及导购可见性。
    void realAdministratorHttpAndAutomaticWorkersCompleteCancelRebuildPublishAndGuide()throws Exception{
        // 断言 context.getBeansOfType(ProductRebuildScheduler.class)的数量为 1。
        // 断言 context.getBeansOfType(ProductPublicationScheduler.class)的数量为 1。
        // 断言 context.getBeansOfType(ProductOutboxJobScheduler.class)的数量为 1。
        assertThat(context.getBeansOfType(ProductRebuildScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(ProductPublicationScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);
        // 通过实际业务入口建立后续购物或索引场景的基础资源。
        // 建立当前场景专用存储桶。
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 这里仅初始化部署夹具；之后由实际流程运行，不再直接切换商品别名或调用工作线程。
        // Deployment fixtures only. No product alias switch or direct worker invocation after this point.
        // 设置测试索引读别名的目标代际。
        // 按配置创建并验证物理索引契约。
        productIndexes.switchReadAlias(null);knowledgeIndexes.provision();
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String admin=login(0),operator=login(1),customer=login(2);
        // 场景 operator-maintenance-grant-without-platform-role：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var operatorIdentity=json("operator-maintenance-grant-without-platform-role","GET","/auth/me",operator,null,null,200);
        // 断言 operatorIdentity中的 permissions包含 "maintenance:manage"。
        // 断言 operatorIdentity中的 roles不泄露或不包含 "PLATFORM_ADMIN"。
        assertThat(operatorIdentity.path("permissions").toString()).contains("maintenance:manage");assertThat(operatorIdentity.path("roles").toString()).doesNotContain("PLATFORM_ADMIN");
        // 场景 anonymous-preview：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 invalid-jwt-preview：核对非法路径、查询或请求体的输入边界，预期 401（未认证拒绝）。
        call("anonymous-preview","GET",BASE+"/preview",null,null,null,401);call("invalid-jwt-preview","GET",BASE+"/preview","synthetic-invalid-jwt",null,null,401);
        // 场景 operator-permission-is-not-platform-role：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 场景 customer-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("operator-permission-is-not-platform-role","GET",BASE+"/preview",operator,null,null,403);call("customer-preview","GET",BASE+"/preview",customer,null,null,403);
        // 场景 initial-empty-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("initial-empty-preview","GET",BASE+"/preview",admin,null,null,200);
        // 当前授权检查必须拒绝缓存中过期授权，并在数据库不可用时失败关闭。
        // Current authorization must survive stale cached grants and fail closed on DB unavailability.
        // 撤销角色的当前权限关联，检验缓存或令牌不能替代数据库授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
        // 场景 current-maintenance-revocation：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        // 场景 current-maintenance-revocation：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{call("current-maintenance-revocation","GET",BASE+"/preview",admin,null,null,403);}finally{jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
        // 场景 restored-maintenance-same-jwt：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("restored-maintenance-same-jwt","GET",BASE+"/preview",admin,null,null,200);
        // 持有连接池中的连接直到本块结束，模拟权限数据库无法再取得连接的场景。
        try(var first=dataSource.getConnection();var second=dataSource.getConnection()){
            // 选取unavailable.headers().firstValue("Retry-After")作为断言对象，后续检查其值、状态或可见性。
            // 场景 authorization-database-pool-unavailable：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
            var unavailable=call("authorization-database-pool-unavailable","GET",BASE+"/preview",admin,null,null,503);assertThat(unavailable.headers().firstValue("Retry-After")).isPresent();
        }
        // 断言 商品索引重建任务记录数为零。
        // 场景 database-recovered-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("database-recovered-preview","GET",BASE+"/preview",admin,null,null,200);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class)).isZero();
        // 核对公开接口文档契约。
        verifyOpenApi();
        // 场景 create-main-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 计算当前配置项对应的接口路径。
        var created=json("create-main-product","POST","/admin/products",operator,null,Map.of("productNo","REBUILD-HTTP-MAIN","categoryId",955101,"title","CreatedGuide headphones","description","Synthetic rebuild workflow","servicePolicy","Synthetic policy"),201);String product=created.path("id").asText();
        // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
        // 组装或发送含实际文件字节的 multipart 上传请求。
        byte[] image=png();String file=upload(operator,image).path("fileId").asText();
        // 场景 bind-main-cover：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        json("bind-main-cover","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        // 场景 create-main-sku：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String sku=json("create-main-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","REBUILD-HTTP-SKU","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        // 场景 submit-main-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 在指定超时内等待并发屏障或业务条件成立。
        json("submit-main-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);await("review-worker-completion",()->version(product)==3);
        // 场景 publish-main-catalog-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 在指定超时内等待并发屏障或业务条件成立。
        json("publish-main-catalog-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);await("catalog-published-worker-completion",()->version(product)==4);
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for(int n=1;n<=22;n++)json("create-draft-"+n,"POST","/admin/products",operator,null,Map.of("productNo","REBUILD-HTTP-DRAFT-"+n,"categoryId",955101,"title","Synthetic rebuild draft "+n,"description","Synthetic draft"),201);
        // 断言 操作前的预览快照中的 products等于 23。
        // 场景 preview-all-23-rows：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 操作前的预览快照中的 maximumCallReservation等于 1。
        var preview=json("preview-all-23-rows","GET",BASE+"/preview",admin,null,null,200);assertThat(preview.path("products").asInt()).isEqualTo(23);assertThat(preview.path("maximumCallReservation").asInt()).isEqualTo(1);
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        var request=admission(preview);String encoded=JSON.writeValueAsString(request);
        // 场景 duplicate-confirmation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        raw("duplicate-confirmation","POST",BASE,admin,encoded.replace("\"confirmation\":\"REBUILD\"","\"confirmation\":\"REBUILD\",\"confirmation\":\"REBUILD\""),400);
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        // 场景 client-index-scope-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        var unknown=new LinkedHashMap<>(request);unknown.put("namespace","arbitrary");call("client-index-scope-rejected","POST",BASE,admin,null,unknown,400);
        // 场景 query-scope-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("query-scope-rejected","POST",BASE+"?namespace=arbitrary",admin,null,request,400);
        // 场景 cursor-duplicate-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 场景 noncanonical-detail-id：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 场景 missing-job：核对缺失资源场景的可见性和错误优先级，预期 404（资源不存在或不可见）。
        call("cursor-duplicate-rejected","GET",BASE+"?limit=1&limit=2",admin,null,null,400);call("noncanonical-detail-id","GET",BASE+"/01",admin,null,null,400);call("missing-job","GET",BASE+"/1",admin,null,null,404);
        // 设置下一次调用要触发的故障或阻塞点。
        // 保存 取消成功的返回对象，供后续测试步骤使用。
        arm();String cancelled;
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 断言 entered.await(15,TimeUnit.SECONDS)为真。
            // 场景 request-cancellable-rebuild：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
            cancelled=json("request-cancellable-rebuild","POST",BASE,admin,null,request,202).path("id").asText();assertThat(entered.await(15,TimeUnit.SECONDS)).isTrue();
            // 断言 detail中的 状态等于 "BUILDING"。
            // 场景 building-job-http-responsive：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            // 断言 detail中的 reservedEmbeddingCalls等于 1。
            var detail=json("building-job-http-responsive","GET",BASE+"/"+cancelled,admin,null,null,200);assertThat(detail.path("status").asText()).isEqualTo("BUILDING");assertThat(detail.path("reservedEmbeddingCalls").asInt()).isEqualTo(1);
            // 选取会话或媒体所属方作为断言对象，后续检查其值、状态或可见性。
            // 读取商品索引重建任务的实际数据库事实，作为接口返回值之外的核对依据。
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_product_index_rebuild WHERE id=?",String.class,cancelled);assertThat(owner).startsWith("rebuild-");
            // 读取商品索引重建任务的实际数据库事实，作为接口返回值之外的核对依据。
            var heartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_product_index_rebuild WHERE id=?",java.sql.Timestamp.class,cancelled);
            // 读取商品索引重建任务的实际数据库事实，作为接口返回值之外的核对依据。
            await("rebuild-scheduler-heartbeat",()->jdbc.queryForObject("SELECT heartbeat_at FROM ops_product_index_rebuild WHERE id=?",java.sql.Timestamp.class,cancelled).after(heartbeat));
            // 记录automaticRebuildHeartbeatObserved，供最终验收证据核对。
            facts.put("automaticRebuildHeartbeatObserved",true);
            // 场景 early-publish-building-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            call("early-publish-building-conflict","POST",BASE+"/"+cancelled+"/publish",admin,null,publication(detail),409);
            // 场景 concurrent-active-rebuild-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            // 根据预览的代际与契约指纹构造显式操作确认请求。
            var another=admission(preview);call("concurrent-active-rebuild-conflict","POST",BASE,admin,null,another,409);
            // 核对读别名实际指向预期代际。
            // 检查搜索接口当前可见商品。
            aliasIs(1);assertSearch(product,sku,file);
            // 断言 json("cancel-building","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200)中的 状态等于 "CANCELLED"。
            assertThat(json("cancel-building","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200).path("status").asText()).isEqualTo("CANCELLED");
            // 场景 cancel-idempotent：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            json("cancel-idempotent","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200);
        // 无论断言是否成功，都释放阻塞线程。
        }finally{release.countDown();}
        // 断言 json("replay-cancelled-request","POST",BASE,admin,null,request,202)中的 状态等于 "CANCELLED"。
        assertThat(json("replay-cancelled-request","POST",BASE,admin,null,request,202).path("status").asText()).isEqualTo("CANCELLED");
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        // 场景 changed-idempotent-content：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        var changed=new LinkedHashMap<>(request);changed.put("maxEmbeddingCalls",2);call("changed-idempotent-content","POST",BASE,admin,null,changed,409);
        // 场景 request-full-rebuild：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        var secondRequest=admission(preview);String job=json("request-full-rebuild","POST",BASE,admin,null,secondRequest,202).path("id").asText();
        // 在指定超时内等待并发屏障或业务条件成立。
        await("automatic-full-backfill-ready",()->"READY".equals(status(job)));
        // 断言 ready中的 目标索引代际等于 3。
        // 场景 ready-job-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 ready中的 processedProducts等于 23。
        // 核对读别名实际指向预期代际。
        var ready=json("ready-job-detail","GET",BASE+"/"+job,admin,null,null,200);assertThat(ready.path("targetGeneration").asInt()).isEqualTo(3);assertThat(ready.path("processedProducts").asInt()).isEqualTo(23);aliasIs(1);
        // 断言 es.count(r->r.index("rebuild-workflow-http-it_product_v3")).count()等于 23。
        // 断言 商品索引重建逐项清单的 SUM(acknowledged) 查询值为零。
        assertThat(es.count(r->r.index("rebuild-workflow-http-it_product_v3")).count()).isEqualTo(23);assertThat(jdbc.queryForObject("SELECT SUM(acknowledged) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,job)).isZero();
        // 断言 firstPage中的 结果列表、主键等于 job。
        // 场景 history-first-page：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var firstPage=json("history-first-page","GET",BASE+"?limit=1",admin,null,null,200);assertThat(firstPage.path("items").get(0).path("id").asText()).isEqualTo(job);
        // 断言 下一时点或下一轮结果中的 结果列表、主键等于 cancelled。
        // 场景 history-next-page：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 next.hasNonNull("nextCursor")为假。
        var next=json("history-next-page","GET",BASE+"?limit=1&cursor="+firstPage.path("nextCursor").asText(),admin,null,null,200);assertThat(next.path("items").get(0).path("id").asText()).isEqualTo(cancelled);assertThat(next.hasNonNull("nextCursor")).isFalse();
        // 按命名空间与代际计算测试物理索引名。
        // 从 EMBEDDINGS 读取线程安全的当前值，保存到 操作前状态快照。
        // 构造发布请求，绑定任务预览中的代际与契约信息。
        int before=EMBEDDINGS.get();var old=es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class);var publish=publication(ready);
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 进入需要故障恢复或异常断言保护的测试步骤。
        var pool=Executors.newFixedThreadPool(2);try{
            // 场景 concurrent-publish-a：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
            // 场景 concurrent-publish-b：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            var a=pool.submit(()->json("concurrent-publish-a","POST",BASE+"/"+job+"/publish",admin,null,publish,202));var b=pool.submit(()->json("concurrent-publish-b","POST",BASE+"/"+job+"/publish",admin,null,publish,202));a.get(15,TimeUnit.SECONDS);b.get(15,TimeUnit.SECONDS);
        // 断言 pool.awaitTermination(10,TimeUnit.SECONDS)为真。
        // 无论断言是否成功，都回收测试执行器。
        }finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        // 断言 EMBEDDINGS.get()等于 before。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 核对读别名实际指向预期代际。
        await("automatic-alias-publication-and-acks",()->"PUBLISHED".equals(status(job)));aliasIs(3);assertThat(EMBEDDINGS.get()).isEqualTo(before);
        // 断言 商品索引重建逐项清单记录数等于 23。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=? AND acknowledged=1",Integer.class,job)).isEqualTo(23);
        // 断言 商品索引代际路由状态的 active_generation 查询值等于 3。
        assertThat(jdbc.queryForObject("SELECT active_generation FROM ops_product_index_state WHERE namespace='rebuild-workflow-http-it'",Integer.class)).isEqualTo(3);
        // 断言 json("published-confirmation-replay","POST",BASE+"/"+job+"/publish",admin,null,publish,202)中的 状态等于 "PUBLISHED"。
        // 场景 published-job-cannot-cancel：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        assertThat(json("published-confirmation-replay","POST",BASE+"/"+job+"/publish",admin,null,publish,202).path("status").asText()).isEqualTo("PUBLISHED");call("published-job-cannot-cancel","POST",BASE+"/"+job+"/cancel",admin,null,Map.of("confirmed",true),409);
        // 检查搜索接口当前可见商品。
        // 访问商品封面内容地址与签名对象，核对原图字节。
        // 检查导购接口当前可见商品。
        assertSearch(product,sku,file);verifyImage("/api/v1/files/"+file+"/content",image);assertGuide(product,sku,file,1);
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("CREATE TRIGGER reject_live_edit_event BEFORE INSERT ON ops_outbox_event FOR EACH ROW BEGIN IF NEW.aggregate_type='PRODUCT' AND NEW.aggregate_id="+product+" AND NEW.aggregate_version=5 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic live edit event rejection'; END IF; END");
        // 场景 live-edit-outbox-rejection：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。随后由 finally 恢复故障状态。
        // 场景 live-edit-outbox-rejection：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{call("live-edit-outbox-rejection","PATCH","/admin/products/"+product,operator,null,Map.of("title","Rejected synthetic title","version",4),503);}finally{jdbc.execute("DROP TRIGGER reject_live_edit_event");}
        // 断言 商品的 version 查询值等于 4。
        assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(4);
        // 断言 商品的 title 查询值等于 "CreatedGuide headphones"。
        assertThat(jdbc.queryForObject("SELECT title FROM mall_product WHERE id=?",String.class,product)).isEqualTo("CreatedGuide headphones");
        // 断言 Outbox 事件记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=5",Integer.class,product)).isZero();
        // 场景 post-rebuild-product-update：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 在指定超时内等待并发屏障或业务条件成立。
        json("post-rebuild-product-update","PATCH","/admin/products/"+product,operator,null,Map.of("title","CreatedGuide revised headphones","version",4),200);await("incremental-follows-new-persistent-generation",()->version(product)==5);
        // 断言 商品的 brand_id 查询值为空。
        assertThat(jdbc.queryForObject("SELECT brand_id FROM mall_product WHERE id=?",Long.class,product)).isNull();
        // 记录liveEditOutboxRollbackVerified、nullableBrandPreserved，供最终验收证据核对。
        // 记录liveEditOutboxRollbackVerified，供最终验收证据核对。
        // 记录nullableBrandPreserved，供最终验收证据核对。
        facts.put("liveEditOutboxRollbackVerified",true);facts.put("nullableBrandPreserved",true);
        // 断言 版本 字段值等于 5。
        assertThat(((Number)es.get(r->r.index("rebuild-workflow-http-it_product_v3").id(product),Map.class).source().get("version")).longValue()).isEqualTo(5);
        // 断言 es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class).seqNo()等于 old.seqNo()。
        assertThat(es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class).seqNo()).isEqualTo(old.seqNo());
        // 场景 take-rebuilt-product-off-sale：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 在指定超时内等待并发屏障或业务条件成立。
        json("take-rebuilt-product-off-sale","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",5),200);await("off-sale-new-generation-tombstone",()->version(product)==6);
        // 断言 json("off-sale-hidden-after-rebuild","GET","/search/products?q=CreatedGuide&mode=bm25",null,null,null,200)中的 结果列表为零。
        // 检查导购接口当前可见商品。
        assertThat(json("off-sale-hidden-after-rebuild","GET","/search/products?q=CreatedGuide&mode=bm25",null,null,null,200).path("items").size()).isZero();assertGuide(product,sku,file,0);
        // 断言 状态 字段值等于 "OFF_SALE"。
        // 按命名空间与代际计算测试物理索引名。
        // 断言 版本 字段值等于 6。
        var tombstone=es.get(r->r.index("rebuild-workflow-http-it_product_v3").id(product),Map.class).source();assertThat(tombstone.get("status")).isEqualTo("OFF_SALE");assertThat(((Number)tombstone.get("version")).longValue()).isEqualTo(6);
        // 断言 商品的 version 查询值等于 6。
        assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(6);
        // 断言 Outbox 事件记录数等于 4。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_id=? AND status='PUBLISHED'",Integer.class,product)).isEqualTo(4);
        // 断言 es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class).seqNo()等于 old.seqNo()。
        assertThat(es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class).seqNo()).isEqualTo(old.seqNo());
        // 断言 操作审计记录数等于 2。
        // 断言 操作审计记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_REBUILD' AND action_code='PRODUCT_REBUILD_REQUESTED'",Integer.class)).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_CANCELLED'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISHED'",Integer.class)).isEqualTo(1);
        // 断言 已使用的向量调用预算等于 EMBEDDINGS.get()。
        // 断言 已使用的聊天调用预算等于 CHATS.get()。
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());
        // 记录productsCreatedThroughHttp、cancelledRebuilds、publishedRebuilds、manifestAcknowledged，供最终验收证据核对。
        // 记录productAliasFixtureCalls，供最终验收证据核对。
        // 记录oldIndexRetained，供最终验收证据核对。
        // 记录publicationExtraEmbeddingCalls，供最终验收证据核对。
        // 记录currentDatabaseRoleGateVerified，供最终验收证据核对。
        facts.putAll(Map.of("productsCreatedThroughHttp",23,"cancelledRebuilds",1,"publishedRebuilds",1,"manifestAcknowledged",23,"activeGeneration",3,"finalBusinessVersion",6,"finalSearchVersion",6,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0));facts.put("productAliasFixtureCalls",1);facts.put("oldIndexRetained",es.indices().exists(r->r.index("rebuild-workflow-http-it_product_v1")).value());facts.put("publicationExtraEmbeddingCalls",0);facts.put("currentDatabaseRoleGateVerified",true);
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed=true;
    }
    // 将场景执行状态、请求与事实写入验收证据文件。
    @AfterEach void saveEvidence()throws Exception{
        // 记录observedEmbeddingHttpCalls、observedChatHttpCalls，供最终验收证据核对。
        // 记录observedEmbeddingHttpCalls，供最终验收证据核对。
        // 记录observedChatHttpCalls，供最终验收证据核对。
        facts.put("observedEmbeddingHttpCalls",EMBEDDINGS.get());facts.put("observedChatHttpCalls",CHATS.get());
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of("target/gates/product-rebuild-workflow-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Actual login/JWT, strict rebuild HTTP, automatically scheduled backfill/publication/acknowledgement and normal product worker; API-created catalog/media/SKU reaching search/guide","limitations","Single JVM, synthetic identities/category/prompts and initial alias deployment fixtures; local synthetic models, 1s scan/heartbeat; SQL grant revocation and connection-pool fault fixtures; not formal provider/UI/capacity or process failover"));
    }
    // 通过实际业务入口建立后续购物或索引场景的基础资源。
    void bootstrap(){
        // 逐个处理 n==1?"PRODUCT_OPERATOR":"CUSTOMER");}，验证每条记录或等待每个并发结果。
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        for(int n=0;n<3;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic rebuild workflow','ACTIVE')",955001+n,"rebuild_http_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",955001+n,n==0?"PLATFORM_ADMIN":n==1?"PRODUCT_OPERATOR":"CUSTOMER");}
        // 令牌中签名的维护权限声明不能替代数据库当前平台角色校验。
        // A signed maintenance grant alone must not replace the current DB platform role.
        // 补入角色权限关联，建立本场景需要的当前权限。
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PRODUCT_OPERATOR'");
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (955101,'REBUILD-HTTP-C','Synthetic rebuild headphones')");
        // 向ai_prompt_template 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (955201,'GUIDE_FOLLOW_UP','Synthetic guide','Synthetic rebuild workflow',955001)");
        // 向ai_prompt_version 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (955202,955201,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',955001)",QUESTION_PROMPT,QUESTION_PROMPT);
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 n：固定主键段中的夹具序号。
    String login(int n)throws Exception{return json("login-"+n,"POST","/auth/login",null,null,Map.of("account","rebuild_http_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    // 根据预览的代际与契约指纹构造显式操作确认请求。
    // 参数 preview：含契约、代际或指纹的操作预览。
    Map<String,Object> admission(JsonNode preview){return Map.of("requestId",UUID.randomUUID().toString(),"expectedActiveGeneration",preview.path("activeGeneration").asInt(),"expectedContractFingerprint",preview.path("contractFingerprint").asText(),"maxProducts",23,"maxEmbeddingCalls",1,"confirmation","REBUILD");}
    // 构造发布请求，绑定任务预览中的代际与契约信息。
    // 参数 job：索引任务标识或任务记录。
    Map<String,Object> publication(JsonNode job){return Map.of("sourceGeneration",job.path("sourceGeneration").asInt(),"targetGeneration",job.path("targetGeneration").asInt(),"contractFingerprint",job.path("contractFingerprint").asText(),"confirmation","PUBLISH");}
    // 读取或断言业务状态，验证操作的实际流转。
    // 参数 id：当前操作的业务主键。
    String status(String id){return jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,id);}
    // 读取商品业务版本与搜索确认版本，核对投影进度。
    // 参数 product：目标商品公开标识。
    int version(String product){return jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product);}
    // 核对读别名确实指向指定物理代际。
    // 参数 generation：待观察或操作的索引代际。
    void aliasIs(int generation)throws Exception{assertThat(es.indices().getAlias(r->r.name("rebuild-workflow-http-it_product_read")).result().keySet()).containsExactly("rebuild-workflow-http-it_product_v"+generation);}
    // 设置下一次调用要触发的故障或阻塞点。
    // 创建并发信号闩以固定测试交错顺序。
    // 设置原子状态或故障模式。
    void arm(){entered=new CountDownLatch(1);release=new CountDownLatch(1);BLOCK_NEXT.set(true);}
    // 在有限等待时间内等待指定条件或并发屏障，超时使测试失败。
    // 参数 name：验收步骤名称；condition：有界轮询所等待的业务条件。
    // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
    // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
    // 短暂让出执行时间，避免状态轮询持续占用 CPU。
    // 当前测试前置条件或等待结果不成立，直接报告断言失败。
    void await(String name,java.util.function.BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);while(System.nanoTime()<end){if(condition.getAsBoolean())return;Thread.sleep(200);}throw new AssertionError(name+" did not complete automatically");}
    // 断言搜索接口只返回当前发布且有效的商品。
    // 参数 product：目标商品公开标识；sku：本场景传入的 String 类型参数；file：本场景传入的 String 类型参数。
    // 场景 search-current-rebuilt-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
    // 断言 调用返回结果中的 结果列表等于 1。
    // 计算当前配置项对应的接口路径。
    // 断言 card中的 主键等于 product。
    // 断言 card中的 cover等于 "/api/v1/files/"+file+"/content"。
    // 断言 card中的 price等于 "99.00"。
    void assertSearch(String product,String sku,String file)throws Exception{var result=json("search-current-rebuilt-product","GET","/search/products?q=CreatedGuide&mode=bm25",null,null,null,200);assertThat(result.path("items").size()).isEqualTo(1);var card=result.path("items").get(0);assertThat(card.path("id").asText()).isEqualTo(product);assertThat(card.path("cover").asText()).isEqualTo("/api/v1/files/"+file+"/content");assertThat(card.path("price").asText()).isEqualTo("99.00");}
    // 检查实际导购轮次返回的商品候选。
    // 参数 product：目标商品公开标识；sku：本场景传入的 String 类型参数；file：本场景传入的 String 类型参数；count：预期数量或重试次数。
    void assertGuide(String product,String sku,String file,int count)throws Exception{
        // 场景 create-guide-guest：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 保存实际创建的游客会话标识和 Cookie，后续请求据此验证所属方。
        var reception=call("create-guide-guest","POST","/assistant/sessions",null,null,Map.of(),201);var guest=new Guest(data(reception).path("sessionId").asText(),reception.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);
        // 场景 read-guide-state：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var state=json("read-guide-state","GET","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),null,200);
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        var preferences=new LinkedHashMap<String,Object>();preferences.put("guideSlots",Map.of("categoryId","955101","budgetMin",80,"budgetMax",120,"scenario","commute","onlyInStock",false));
        // 按 (state.hasNonNull("revision") 条件决定是否处理当前请求或退出等待。
        if(state.hasNonNull("revision"))preferences.put("expectedRevision",state.path("revision").asText());
        // 场景 confirm-guide-preferences：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        state=json("confirm-guide-preferences","PUT","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),preferences,200);
        // 场景 guide-after-rebuild：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var turn=call("guide-after-rebuild","POST","/assistant/chat/stream",null,guest.cookie(),Map.of("sessionId",guest.id(),"message","Recommend CreatedGuide headphones","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state.path("revision").asText())),200);
        // 断言 turn的响应内容包含 "event:done"。
        // 保存 当前导购方案快照，供后续测试步骤使用。
        // 逐个处理 turn.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))plan=JSON.readTree(line.substring(5))中的 guide，验证每条记录或等待每个并发结果。
        assertThat(turn.body()).contains("event:done").doesNotContain("event:error");JsonNode plan=null;for(String block:turn.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))plan=JSON.readTree(line.substring(5)).path("guide");
        // 断言 当前导购方案快照等于 count。
        // 断言 当前导购方案快照非空。
        // 断言 当前导购方案快照中的 candidateCount等于 count。
        assertThat(plan).isNotNull();assertThat(plan.path("candidateCount").asInt()).isEqualTo(count);
        // 断言 当前导购方案快照中的 outcome等于 "CANDIDATES"。
        // 计算当前配置项对应的接口路径。
        // 断言 card中的 product、主键等于 product。
        // 断言 card中的 product、defaultSkuId等于 sku。
        // 断言 card中的 product、cover等于 "/api/v1/files/"+file+"/content"。
        if(count==1){assertThat(plan.path("outcome").asText()).isEqualTo("CANDIDATES");var card=plan.path("products").get(0);assertThat(card.path("product").path("id").asText()).isEqualTo(product);assertThat(card.path("product").path("defaultSkuId").asText()).isEqualTo(sku);assertThat(card.path("product").path("cover").asText()).isEqualTo("/api/v1/files/"+file+"/content");}
    }
    // 核对接口文档公开的请求与响应契约。
    void verifyOpenApi()throws Exception{
        // 场景 admin-openapi-contract：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 保存 请求资源路径、被测接口基础路径，供后续测试步骤使用。
        var api=JSON.readTree(call("admin-openapi-contract","GET","/v3/api-docs/admin",null,null,null,200).body());String path="/api/v1"+BASE;
        // 断言 api中的 paths为真。
        for(String suffix:List.of("","/preview","/{jobId}","/{jobId}/cancel","/{jobId}/publish"))assertThat(api.path("paths").has(path+suffix)).isTrue();
        // 记录openApiRebuildGetResponses、paths、get、responses，供最终验收证据核对。
        facts.put("openApiRebuildGetResponses",api.path("paths").path(path).path("get").path("responses"));
        // 断言 api中的 paths、get、responses、200、消息内容为真。
        assertThat(api.path("paths").path(path).path("get").path("responses").path("200").path("content").has("application/json")).isTrue();
        // 断言 responseData(api,path,"get")中的 properties为真。
        assertThat(responseData(api,path,"get").path("properties").has("nextCursor")).as("Resolved rebuild page schema: %s",responseData(api,path,"get")).isTrue();
        // 断言 responseData(api,path+"/preview","get")中的 properties为真。
        assertThat(responseData(api,path+"/preview","get").path("properties").has("activeGeneration")).isTrue();
        // 断言 view中的 properties为真。
        // 从统一 HTTP 响应中解析业务数据节点。
        // 断言 view中的 properties为假。
        var view=responseData(api,path+"/{jobId}","get");assertThat(view.path("properties").has("targetGeneration")).isTrue();assertThat(view.path("properties").has("leaseToken")).isFalse();
        // 断言 media中的 properties为真。
        // 从统一 HTTP 响应中解析业务数据节点。
        // 断言 media中的 properties为假。
        var media=responseData(api,"/api/v1/admin/files/product-media/failed","get");assertThat(media.path("properties").has("page")).isTrue();assertThat(media.path("properties").has("nextCursor")).isFalse();
        // 断言 api中的 paths、get、security为真。
        assertThat(api.path("paths").path(path).path("get").path("security").get(0).has("bearerAuth")).isTrue();
        // 断言 api中的 components、schemas、additionalProperties为真。
        for(String schema:List.of("ProductRebuildRequest","ProductRebuildPublicationRequest","ProductRebuildCancellationRequest"))assertThat(api.path("components").path("schemas").path(schema).path("additionalProperties").isBoolean()).isTrue();
        // 断言 HTTP 请求中的 additionalProperties等于 6。
        // 计算当前配置项对应的接口路径。
        // 断言 HTTP 请求中的 additionalProperties为假。
        // 断言 HTTP 请求中的 properties等于 6。
        var request=api.path("components").path("schemas").path("ProductRebuildRequest");assertThat(request.path("additionalProperties").asBoolean()).isFalse();assertThat(request.path("properties").size()).isEqualTo(6);
        // 断言 api中的 paths、post、requestBody、消息内容、application/json、schema、$ref为真。
        // 选取api中的 paths、post、requestBody、消息内容、application/json、schema、$ref作为断言对象，后续检查其值、状态或可见性。
        // 断言 api中的 paths、post、responses为真。
        assertThat(api.path("paths").path(path).path("post").path("requestBody").path("content").path("application/json").path("schema").path("$ref").asText()).endsWith("/ProductRebuildRequest");assertThat(api.path("paths").path(path).path("post").path("responses").has("202")).isTrue();
    }
    // 解析接口返回的超媒体链接或相对路径。
    // 参数 api：本场景传入的 JsonNode 类型参数；schema：本场景传入的 JsonNode 类型参数。
    JsonNode resolve(JsonNode api,JsonNode schema){return schema.has("$ref")?api.path("components").path("schemas").path(schema.path("$ref").asText().replaceAll(".*/","")):schema;}
    // 从统一 HTTP 响应中解析业务数据节点。
    // 参数 api：本场景传入的 JsonNode 类型参数；path：相对于 API 前缀的资源路径；method：本次 HTTP 方法。
    // 计算当前配置项对应的接口路径。
    // 按 (schema.isMissingNode() 条件决定是否处理当前请求或退出等待。
    // 解析接口返回的超媒体链接或相对路径。
    // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
    JsonNode responseData(JsonNode api,String path,String method){var content=api.path("paths").path(path).path(method).path("responses").path("200").path("content");var schema=content.path("application/json").path("schema");if(schema.isMissingNode()&&content.isObject()&&content.size()==1)schema=content.elements().next().path("schema");var envelope=resolve(api,schema);return resolve(api,envelope.path("properties").path("data"));}
    // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
    // 创建可编码为真实格式的合成图像。
    // 创建内存字节缓冲区以构造 multipart 内容。
    // 断言 javax.imageio.ImageIO.write(image,"png",out)为真。
    // 返回out.toByteArray()，供场景后续操作或断言复用。
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var out=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",out)).isTrue();return out.toByteArray();}
    // 组装或发送含实际文件字节的 multipart 上传请求。
    // 参数 token：当前身份的 Bearer 令牌，空值表示匿名；bytes：合成文件或响应的原始字节。
    // 保存 multipart 字段分隔标记，供后续测试步骤使用。
    // 创建内存字节缓冲区以构造 multipart 内容。
    // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
    // 将当前商品事实写入索引代际。
    // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
    // 收集请求证据并核对状态与脱敏。
    // 返回data(response)，供场景后续操作或断言复用。
    JsonNode upload(String token,byte[] bytes)throws Exception{String boundary="RebuildWorkflowMultipart";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cover.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var response=http.send(HttpRequest.newBuilder(uri("/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());record("upload-real-cover",response,201);return data(response);}
    // 访问商品封面内容地址与签名对象，核对原图字节。
    // 参数 cover：商品封面公开内容路径；bytes：合成文件或响应的原始字节。
    // 场景 public-cover：发送该步骤的真实业务请求并保留响应供后续核对，预期 307（临时内容重定向）。
    // 保存 对象存储返回的短时签名地址，供后续测试步骤使用。
    // 断言 signed.getHost()等于 MINIO.getHost()。
    // 断言 signed.getPort()等于 MINIO.getMappedPort(9000)。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 断言 HTTP 响应状态码等于 200。
    // 断言 本次操作取得的实际结果的响应内容等于 bytes。
    // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
    void verifyImage(String cover,byte[] bytes)throws Exception{var response=call("public-cover","GET",cover.substring("/api/v1".length()),null,null,null,307);URI signed=URI.create(response.headers().firstValue("Location").orElseThrow());assertThat(signed.getHost()).isEqualTo(MINIO.getHost());assertThat(signed.getPort()).isEqualTo(MINIO.getMappedPort(9000));var actual=http.send(HttpRequest.newBuilder(signed).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());assertThat(actual.statusCode()).isEqualTo(200);assertThat(actual.body()).isEqualTo(bytes);requests.add(Map.of("case","signed-cover-bytes","status",200,"scope","isolated storage GET; URL omitted"));}
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+(path.startsWith("/v3/")?"":"/api/v1")+path);}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return exchange(name,method,path,token,cookie,body==null?null:JSON.writeValueAsString(body),status);}
    // 原样发送 JSON 文本，以覆盖格式错误、额外字段等输入边界。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    HttpResponse<String> raw(String name,String method,String path,String token,String body,int status)throws Exception{return exchange(name,method,path,token,null,body,status);}
    // 发送指定 HTTP 请求并读取响应内容。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
    // 仅在提供身份令牌时添加 Bearer 认证头。
    // 仅在提供游客凭证时添加会话 Cookie。
    // 按 (!method.equals("GET") 条件决定是否处理当前请求或退出等待。
    // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 收集请求证据并核对状态与脱敏。
    // 按 (path.startsWith(BASE) 条件决定是否处理当前请求或退出等待。
    // 返回HTTP 响应，供场景后续操作或断言复用。
    HttpResponse<String> exchange(String name,String method,String path,String token,String cookie,String body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);if(path.startsWith(BASE)&&status<300)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(path.startsWith(BASE))assertThat(response.body()).doesNotContain("leaseOwner","leaseToken","requestHash","namespace","jdbc:");return response;}
    // 记录请求状态并检查预期结果及敏感信息脱敏。
    // 参数 name：验收步骤名称；response：实际 HTTP 响应；expected：预期 HTTP 状态码。
    // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
    // 断言 HTTP 响应状态码等于 expected。
    // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
    void record(String name,HttpResponse<String> response,int expected){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","password_hash",PASSWORD);}
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    // 选择本机回环地址与随机可用端口，隔离合成模型服务。
    // 给本地服务配置测试线程池。
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            // 保存 同步并发起点的信号闩、释放并发阻塞的信号闩，供后续测试步骤使用。
            // 原子累计一次调用或已完成事件。
            // 释放对应信号闩，让等待线程继续处理。
            // 按 (!gate.await(15,TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
            // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
            // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
            if(BLOCK_NEXT.compareAndSet(true,false)){var signal=entered;var gate=release;BLOCKED.incrementAndGet();signal.countDown();try{if(!gate.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic provider gate timed out");RELEASED.incrementAndGet();}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic provider gate interrupted",ex);}}
            // 创建可追加的场景结果集合。
            // 计算当前配置项对应的接口路径。
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
            int count=request.path("input").isArray()?request.path("input").size():1;var vectors=new ArrayList<Map<String,Object>>();for(int n=0;n<count;n++)vectors.add(Map.of("index",n,"embedding",List.of(1.0,0.0)));send(e,Map.of("data",vectors));}});
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHATS.incrementAndGet();var messages=request.path("messages");var user=JSON.readTree(messages.get(1).path("content").asText());String content;
            // 当 messages.get(0).path("content").asText().endsWith("Approved template:\n"+SLOT_PROMPT) 成立时进入该场景分支。
            if(messages.get(0).path("content").asText().endsWith("Approved template:\n"+SLOT_PROMPT)){
                // 按 (user.size() 条件决定是否处理当前请求或退出等待。
                if(user.size()!=1 || !MESSAGE.equals(user.path("message").asText()))MODEL_REQUESTS_VALID.set(false);
                // 创建保留插入顺序的验收事实映射。
                // 记录当前业务事实。
                // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
                var output=new LinkedHashMap<String,Object>();output.put("category",Map.of("value","实时耳机","quote","实时耳机"));output.put("budget",Map.of("min",80,"max",120,"quote","预算80到120元"));output.put("scenario",Map.of("value","通勤","quote","场景通勤"));output.put("specs",List.of());output.put("excludeBrands",List.of());content=JSON.writeValueAsString(output);
            // 处理前一条件不成立的请求体、状态或故障路径。
            // 逐个处理 user中的 allowedTopics，验证每条记录或等待每个并发结果。
            // 将本次观察结果加入集合。
            // 按 (topics.isEmpty() 条件决定是否处理当前请求或退出等待。
            // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
            }else{var topics=new ArrayList<String>();for(var topic:user.path("allowedTopics")){if(topics.size()==2)break;topics.add(topic.asText());}if(topics.isEmpty())MODEL_REQUESTS_VALID.set(false);content=JSON.writeValueAsString(Map.of("topics",topics));}
            // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
            // 启动本地合成服务或独立测试工作进程。
            // 返回本地合成 HTTP 服务，供场景后续操作或断言复用。
            send(e,Map.of("choices",List.of(Map.of("message",Map.of("role","assistant","content",content),"finish_reason","stop"))));}});server.start();return server;
    // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 e：本地服务请求上下文；body：业务请求体或待解析响应正文。
    // 将合成上游响应编码为 JSON 字节。
    // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
    // 写出本地合成服务的 HTTP 状态和响应长度。
    // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
    static void send(com.sun.net.httpserver.HttpExchange e,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}
}
