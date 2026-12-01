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
        // 启用商品索引清理；延后自动轮询，避免与手动故障交错争抢任务；固定 smart-mall.search.product-cleanup.scan-interval-ms 的测试值为 1000；固定 smart-mall.search.product-cleanup.heartbeat-interval-ms 的测试值为 1000；固定 smart-mall.search.product-cleanup.max-run-time 的测试值为 30s。
        "smart-mall.search.product-cleanup.enabled=true","smart-mall.search.product-cleanup.initial-delay-ms=0","smart-mall.search.product-cleanup.scan-interval-ms=1000","smart-mall.search.product-cleanup.heartbeat-interval-ms=1000","smart-mall.search.product-cleanup.max-run-time=30s",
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
        "smart-mall.deployment.elasticsearch-index-prefix=repair-workflow-http-it",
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
// 验证单商品索引修复、向量复用与发布的集成行为。
class ProductRepairWorkflowHttpIT implements ProductRepairWorkflowHost {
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
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("repair_workflow_http_it").withUsername("test").withPassword("synthetic-test");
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
    // 保存 场景是否走完所有断言的标志、cleanupCompleted、repairRequestCount 业务计数，供后续测试步骤使用。
    // 保存 场景是否走完所有断言的标志、cleanupCompleted，供后续测试步骤使用。
    // 保存 repairRequestCount 业务计数，供后续测试步骤使用。
    boolean completed,cleanupCompleted;int repairRequestCount=-1;
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> cleanupFacts=new LinkedHashMap<>();
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ElasticsearchProductIndexInventory indexInventory;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ProductCleanupExecutor cleanupExecutor;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ElasticsearchProductIndexRemoval cleanupRemoval;
    // 保存 远程删除执行结果，供后续测试步骤使用。
    ProductCleanupTaskHttpScenario deletion;
    // 保存 清理任务人工核对服务，供后续测试步骤使用。
    ProductCleanupReconciliationHttpScenario reconciliation;
    // 保存 限定单商品的修复共享场景，供后续测试步骤使用。
    ProductScopedRepairHttpScenario scopedRepair;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ProductRebuildExecutor rebuildExecutor;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ProductPublicationExecutor publicationExecutor;
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Guest(String id,String cookie) { }
    // 释放测试创建的连接、传输层或线程资源。
    // 释放对应信号闩，让等待线程继续处理。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void close(){release.countDown();MODEL.stop(0);THREADS.shutdownNow();}

    // 保存 限定单商品修复接口路径、当前场景隔离的部署命名空间，供本类场景共享。
    static final String REPAIR="/admin/catalog/index-repairs",NS="repair-workflow-http-it_product_v";
    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(360)
    // 验证单商品修复复用其他商品向量并发布新代际，商品业务版本保持不变。
    void singleProductRepairCopiesOtherVectorsAndPublishesWithoutBusinessVersionChanges()throws Exception{
        // 通过实际业务入口建立后续购物或索引场景的基础资源。
        // 建立当前场景专用存储桶。
        // 设置测试索引读别名的目标代际。
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 创建可追加的场景结果集合。
        String admin=login(0),operator=login(1),customer=login(2);List<String> products=new ArrayList<>();
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for(int n=0;n<3;n++){
            // 场景 create-live-：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
            // 将本次观察结果加入集合。
            String product=json("create-live-"+n,"POST","/admin/products",operator,null,Map.of("productNo","REPAIR-HTTP-"+n,"categoryId",955101,"title","RepairProduct item "+n,"description","Synthetic repair input "+n,"servicePolicy","Synthetic policy"),201).path("id").asText();products.add(product);
            // 场景 cover-：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
            // 组装或发送含实际文件字节的 multipart 上传请求。
            String file=upload(operator,png()).path("fileId").asText();json("cover-"+n,"POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
            // 场景 sku-：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
            json("sku-"+n,"POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","REPAIR-SKU-"+n,"specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201);
            // 场景 review-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            // 在指定超时内等待并发屏障或业务条件成立。
            json("review-"+n,"PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);await("review-"+n,()->version(product)==3);
            // 场景 publish-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            // 在指定超时内等待并发屏障或业务条件成立。
            json("publish-"+n,"PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);await("indexed-"+n,()->version(product)==4);
        }
        // 场景 create-tombstone：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String draft=json("create-tombstone","POST","/admin/products",operator,null,Map.of("productNo","REPAIR-DRAFT","categoryId",955101,"title","Synthetic repair draft"),201).path("id").asText();
        // 保存 目标代际或目标对象、当前场景最后一条任务记录、previewPath 接口或审计路径、productId 业务标识、目标代际或目标对象，供后续测试步骤使用。
        String target=products.get(0),last=products.get(2),previewPath=REPAIR+"/preview?productId="+target;
        // 场景 anonymous-repair-preview：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 operator-cannot-repair：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 场景 customer-cannot-repair：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("anonymous-repair-preview","GET",previewPath,null,null,null,401);call("operator-cannot-repair","GET",previewPath,operator,null,null,403);call("customer-cannot-repair","GET",previewPath,customer,null,null,403);
        // 场景 source-contract-unproven：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        // 场景 duplicate-product-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("source-contract-unproven","GET",previewPath,admin,null,null,409);call("duplicate-product-query","GET",previewPath+"&productId="+target,admin,null,null,400);
        // 断言 fp中的 maximumCallReservation等于 3。
        // 场景 full-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var fp=json("full-preview","GET",BASE+"/preview",admin,null,null,200);assertThat(fp.path("maximumCallReservation").asInt()).isEqualTo(3);
        // 计算当前配置项对应的接口路径。
        var full=Map.of("requestId",UUID.randomUUID().toString(),"expectedActiveGeneration",1,"expectedContractFingerprint",fp.path("contractFingerprint").asText(),"maxProducts",4,"maxEmbeddingCalls",3,"confirmation","REBUILD");
        // 断言 EMBEDDINGS.get()等于 6。
        // 场景 full-source：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 发起或核对配置及索引发布。
        // 核对读别名实际指向预期代际。
        String initial=json("full-source","POST",BASE,admin,null,full,202).path("id").asText();await("full-ready",()->"READY".equals(status(initial)));publish(admin,initial);aliasIs(2);assertThat(EMBEDDINGS.get()).isEqualTo(6);
        // 断言 schema中的 additionalProperties等于 7。
        // 场景 repair-openapi：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 计算当前配置项对应的接口路径。
        // 断言 schema中的 additionalProperties为假。
        // 断言 schema中的 properties等于 7。
        // 断言 openApi中的 paths、post、responses为真。
        var openApi=JSON.readTree(call("repair-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var schema=openApi.path("components").path("schemas").path("ProductIndexRepairRequest");assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").size()).isEqualTo(7);assertThat(openApi.path("paths").path("/api/v1"+REPAIR).path("post").path("responses").has("202")).isTrue();
        // 断言 操作前的预览快照中的 maximumCallReservation等于 1。
        // 场景 repair-preview-target-only：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 操作前的预览快照中的 products等于 4。
        var preview=json("repair-preview-target-only","GET",previewPath,admin,null,null,200);assertThat(preview.path("maximumCallReservation").asInt()).isEqualTo(1);assertThat(preview.path("products").asInt()).isEqualTo(4);
        // 场景 duplicate-repair-json：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 构造限定商品 ID 的修复请求，携带代际、契约指纹和处理预算上限。
        // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
        var command=repair(preview,target);String encoded=JSON.writeValueAsString(command);raw("duplicate-repair-json","POST",REPAIR,admin,encoded.replace("\"confirmation\":\"REPAIR\"","\"confirmation\":\"REPAIR\",\"confirmation\":\"REPAIR\""),400);
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        // 场景 repair-cannot-pay-for-full：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 场景 operator-post-repair：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        var bad=new LinkedHashMap<>(command);bad.put("maxEmbeddingCalls",5);call("repair-cannot-pay-for-full","POST",REPAIR,admin,null,bad,400);call("operator-post-repair","POST",REPAIR,operator,null,command,403);
        // 撤销角色的当前权限关联，检验缓存或令牌不能替代数据库授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
        // 场景 repair-current-permission-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        // 场景 repair-current-permission-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{call("repair-current-permission-revoked","POST",REPAIR,admin,null,command,403);}finally{jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
        // 创建保留插入顺序的验收事实映射。
        // 按命名空间与代际计算测试物理索引名。
        // 记录当前业务事实。
        // 向指定测试代际写入特定版本内容，模拟索引漂移。
        var original=es.get(r->r.index(NS+2).id(target),Map.class);var corrupt=new LinkedHashMap<String,Object>(original.source());corrupt.put("embedding",List.of(0.0,1.0));overwrite(2,target,original.version(),corrupt);
        // 场景 request-single-repair：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 从 EMBEDDINGS 读取线程安全的当前值，保存到 操作前状态快照。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 核对读别名实际指向预期代际。
        int before=EMBEDDINGS.get();String repaired=json("request-single-repair","POST",REPAIR,admin,null,command,202).path("id").asText();await("repair-ready",()->"READY".equals(status(repaired)));aliasIs(2);
        // 断言 ready中的 operation等于 "PRODUCT_REPAIR"。
        // 场景 repair-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 ready中的 待修复商品标识等于 target。
        // 断言 ready中的 reservedEmbeddingCalls等于 1。
        // 断言 EMBEDDINGS.get()-before等于 1。
        var ready=json("repair-detail","GET",BASE+"/"+repaired,admin,null,null,200);assertThat(ready.path("operation").asText()).isEqualTo("PRODUCT_REPAIR");assertThat(ready.path("repairProductId").asText()).isEqualTo(target);assertThat(ready.path("reservedEmbeddingCalls").asInt()).isEqualTo(1);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        // 断言 商品索引重建任务的 repair_source_job_id 查询值等于 initial。
        assertThat(jdbc.queryForObject("SELECT repair_source_job_id FROM ops_product_index_rebuild WHERE id=?",String.class,repaired)).isEqualTo(initial);
        // 断言 json("repair-idempotent","POST",REPAIR,admin,null,command,202)中的 主键等于 repaired。
        // 断言 EMBEDDINGS.get()-before等于 1。
        assertThat(json("repair-idempotent","POST",REPAIR,admin,null,command,202).path("id").asText()).isEqualTo(repaired);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        // 场景 repair-idempotency-scope-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        var changed=new LinkedHashMap<>(command);changed.put("productId",last);call("repair-idempotency-scope-conflict","POST",REPAIR,admin,null,changed,409);
        // 断言 doc.version()等于 5。
        // 逐个处理 products){var doc=es.get(r->r.index(NS+3).id(product),Map.class)，验证每条记录或等待每个并发结果。
        // 断言 版本 字段值等于 4。
        // 断言 embedding 字段值等于 List.of(1.0,0.0)。
        // 断言 商品的 version 查询值等于 4。
        for(String product:products){var doc=es.get(r->r.index(NS+3).id(product),Map.class);assertThat(doc.version()).isEqualTo(5);assertThat(((Number)doc.source().get("version")).longValue()).isEqualTo(4);assertThat(doc.source().get("embedding")).isEqualTo(List.of(1.0,0.0));assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(4);}
        // 断言 embedding 字段值等于 List.of(0.0,1.0)。
        assertThat(es.get(r->r.index(NS+2).id(target),Map.class).source().get("embedding")).isEqualTo(List.of(0.0,1.0));
        // 断言 当前构建代际或目标索引快照包含 "BUILDING_GENERATION","TASK_NOT_TERMINAL"。
        // 场景 cleanup-building-protection：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 保存 当前构建代际或目标索引快照，供后续测试步骤使用。
        // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
        // 断言 当前构建代际或目标索引快照非空。
        // 断言 当前构建代际或目标索引快照中的 eligible为假。
        // 断言 当前构建代际或目标索引快照中的 protections包含 "BUILDING_GENERATION","TASK_NOT_TERMINAL"。
        // 发起或核对配置及索引发布。
        // 核对读别名实际指向预期代际。
        // 断言 EMBEDDINGS.get()-before等于 1。
        var inFlight=json("cleanup-building-protection","GET",CLEANUP,admin,null,null,200);JsonNode building=null;for(var item:inFlight.path("items"))if(item.path("generation").asInt()==3)building=item;assertThat(building).isNotNull();assertThat(building.path("eligible").asBoolean()).isFalse();assertThat(building.path("protections").toString()).contains("BUILDING_GENERATION","TASK_NOT_TERMINAL");publish(admin,repaired);aliasIs(3);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        // 断言 json("search-all-copied-products","GET","/search/products?q=RepairProduct&mode=bm25",null,null,null,200)中的 结果列表等于 3。
        assertThat(json("search-all-copied-products","GET","/search/products?q=RepairProduct&mode=bm25",null,null,null,200).path("items").size()).isEqualTo(3);
        // 非目标商品向量损坏不能触发付费回退；目标排在最后，故失败前不会先调用目标商品模型。
        // A corrupt non-target cannot trigger paid fallback. Target sorts last, so no target call occurs first.
        // 创建保留插入顺序的验收事实映射。
        // 按命名空间与代际计算测试物理索引名。
        // 记录当前业务事实。
        // 向指定测试代际写入特定版本内容，模拟索引漂移。
        var source=es.get(r->r.index(NS+3).id(target),Map.class);var wrong=new LinkedHashMap<String,Object>(source.source());wrong.put("title","Synthetic stale source input");overwrite(3,target,source.version(),wrong);
        // 场景 repair-last-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 构造限定商品 ID 的修复请求，携带代际、契约指纹和处理预算上限。
        // 从 EMBEDDINGS 读取线程安全的当前值，保存到 操作前状态快照。
        // 场景 repair-non-target-corrupt：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 在指定超时内等待并发屏障或业务条件成立。
        var nextPreview=json("repair-last-preview","GET",REPAIR+"/preview?productId="+last,admin,null,null,200);var badCopy=repair(nextPreview,last);before=EMBEDDINGS.get();String failed=json("repair-non-target-corrupt","POST",REPAIR,admin,null,badCopy,202).path("id").asText();await("copy-fails-closed",()->"FAILED".equals(status(failed)));
        // 断言 预期故障中的 业务错误码等于 "REPAIR_SOURCE_NOT_CURRENT"。
        // 场景 safe-repair-failure：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 预期故障中的 reservedEmbeddingCalls为零。
        // 断言 EMBEDDINGS.get()等于 before。
        // 核对读别名实际指向预期代际。
        var failure=json("safe-repair-failure","GET",BASE+"/"+failed,admin,null,null,200);assertThat(failure.path("errorCode").asText()).isEqualTo("REPAIR_SOURCE_NOT_CURRENT");assertThat(failure.path("reservedEmbeddingCalls").asInt()).isZero();assertThat(EMBEDDINGS.get()).isEqualTo(before);aliasIs(3);
        // 向指定测试代际写入特定版本内容，模拟索引漂移。
        overwrite(3,target,source.version(),source.source());
        // 验证该故障路径被拒绝，并抛出 org.springframework.dao.DataAccessException。
        assertThatThrownBy(()->jdbc.update("UPDATE ops_product_index_rebuild SET repair_product_id=NULL WHERE id=?",failed)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 验证该故障路径被拒绝，并抛出 org.springframework.dao.DataAccessException。
        assertThatThrownBy(()->jdbc.update("UPDATE ops_product_index_rebuild SET repair_source_job_id=id WHERE id=?",failed)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        // 断言 EMBEDDINGS.get()-before等于 1。
        // 场景 repair-to-cancel：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 场景 cancel-repair：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 核对读别名实际指向预期代际。
        String cancelled=json("repair-to-cancel","POST",REPAIR,admin,null,repair(nextPreview,last),202).path("id").asText();await("cancel-ready",()->"READY".equals(status(cancelled)));json("cancel-repair","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200);aliasIs(3);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        // 断言 tombPreview中的 maximumCallReservation等于 before。
        // 场景 tombstone-repair-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 tombPreview中的 maximumCallReservation为零。
        // 从 EMBEDDINGS 读取线程安全的当前值，保存到 操作前状态快照。
        // 场景 repair-tombstone：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 发起或核对配置及索引发布。
        // 核对读别名实际指向预期代际。
        // 断言 EMBEDDINGS.get()等于 before。
        var tombPreview=json("tombstone-repair-preview","GET",REPAIR+"/preview?productId="+draft,admin,null,null,200);assertThat(tombPreview.path("maximumCallReservation").asInt()).isZero();before=EMBEDDINGS.get();String tomb=json("repair-tombstone","POST",REPAIR,admin,null,repair(tombPreview,draft),202).path("id").asText();await("tombstone-repair-ready",()->"READY".equals(status(tomb)));publish(admin,tomb);aliasIs(6);assertThat(EMBEDDINGS.get()).isEqualTo(before);
        // 断言 状态 字段值等于 "OFF_SALE"。
        // 断言 es.count(r->r.index(NS+6)).count()等于 4。
        // 断言 es.indices().exists(r->r.index(NS+2)).value()为真。
        assertThat(es.get(r->r.index(NS+6).id(draft),Map.class).source().get("status")).isEqualTo("OFF_SALE");assertThat(es.count(r->r.index(NS+6)).count()).isEqualTo(4);assertThat(es.indices().exists(r->r.index(NS+2)).value()).isTrue();
        // 断言 已使用的向量调用预算等于 EMBEDDINGS.get()。
        // 断言 操作审计记录数等于 4。
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REPAIR_REQUESTED'",Integer.class)).isEqualTo(4);
        // 记录apiCreatedProducts、liveProducts、fullRebuildEmbeddingCalls、singleRepairEmbeddingCalls，供最终验收证据核对。
        // 记录v19ScopeChecksVerified，供最终验收证据核对。
        // 记录currentRoleGateVerified，供最终验收证据核对。
        // 发送 RAG 流式请求，读取响应体并解析 SSE 事件。
        // 核对清理预览的管理员、运营与顾客权限边界，以及候选内容。
        // 创建延续真实修复阶段的清理任务验收场景。
        // 在宿主提供的真实服务与 HTTP 入口上运行可复用验收场景。
        // 创建只核对元数据的人工结清验收场景。
        // 记录observedEmbeddingHttpCalls，供最终验收证据核对。
        // 记录observedChatHttpCalls，供最终验收证据核对。
        // 创建追加在管理员与清理阶段之后的运营单商品修复场景。
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        facts.putAll(Map.of("apiCreatedProducts",4,"liveProducts",3,"fullRebuildEmbeddingCalls",3,"singleRepairEmbeddingCalls",1,"copyFailureEmbeddingCalls",0,"tombstoneRepairEmbeddingCalls",0,"unchangedBusinessVersion",4,"activeGeneration",6,"manualWorkerCalls",0,"oldIndexRetained",true));facts.put("v19ScopeChecksVerified",true);facts.put("currentRoleGateVerified",true);repairRequestCount=(int)requests.stream().filter(r->!r.get("case").toString().startsWith("cleanup-")&&!r.get("case").toString().startsWith("deletion-")&&!r.get("case").toString().startsWith("reconciliation-")&&!r.get("case").toString().startsWith("scoped-repair-")).count();cleanupPreview(admin,operator,customer);deletion=new ProductCleanupTaskHttpScenario(this);deletion.run(admin,operator,customer);reconciliation=new ProductCleanupReconciliationHttpScenario(this);reconciliation.run(admin,operator,customer);facts.put("observedEmbeddingHttpCalls",EMBEDDINGS.get());facts.put("observedChatHttpCalls",CHATS.get());scopedRepair=new ProductScopedRepairHttpScenario(this);scopedRepair.run(admin,operator,customer,target,last,draft);completed=true;
    }
    // 保存 目标索引清理接口路径，供本类场景共享。
    static final String CLEANUP="/admin/catalog/index-cleanup-candidates";
    // 核对清理预览的管理员、运营与顾客权限边界，以及候选内容。
    // 参数 admin：管理员访问令牌；operator：商品运营访问令牌；customer：顾客访问令牌。
    void cleanupPreview(String admin,String operator,String customer)throws Exception{
        // 创建线程安全调用计数器。
        // 创建原子故障开关。
        var remote=new AtomicInteger();var drift=new AtomicBoolean();
        // 断言 当前线程是否处于数据库事务中为假。
        org.mockito.Mockito.doAnswer(i->{assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();remote.incrementAndGet();return i.callRealMethod();}).when(indexInventory).inspect(org.mockito.ArgumentMatchers.any());
        // 更新商品索引代际路由状态的 revision=revision+1，构造当前测试需要的状态或故障条件。
        org.mockito.Mockito.doAnswer(i->{assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();remote.incrementAndGet();Object result=i.callRealMethod();if(drift.compareAndSet(true,false))jdbc.update("UPDATE ops_product_index_state SET revision=revision+1 WHERE namespace='repair-workflow-http-it'");return result;}).when(indexInventory).readGeneration(org.mockito.ArgumentMatchers.any());
        // 场景 cleanup-anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 cleanup-operator-with-maintenance：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 场景 cleanup-customer：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("cleanup-anonymous","GET",CLEANUP,null,null,null,401);call("cleanup-operator-with-maintenance","GET",CLEANUP,operator,null,null,403);call("cleanup-customer","GET",CLEANUP,customer,null,null,403);
        // 场景 cleanup-query-namespace-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 场景 cleanup-query-duplicate：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 场景 cleanup-query-limit：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("cleanup-query-namespace-rejected","GET",CLEANUP+"?namespace=other",admin,null,null,400);call("cleanup-query-duplicate","GET",CLEANUP+"?limit=1&limit=2",admin,null,null,400);call("cleanup-query-limit","GET",CLEANUP+"?limit=21",admin,null,null,400);
        // 断言 fresh中的 结果列表等于 5。
        // 场景 cleanup-retention-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
        var fresh=json("cleanup-retention-protected","GET",CLEANUP,admin,null,null,200);assertThat(fresh.path("items").size()).isEqualTo(5);for(var item:fresh.path("items"))assertThat(item.path("eligible").asBoolean()).isFalse();
        // 明确构造历史时间、索引缺失和其他命名空间夹具，不通过删除生产或历史行准备场景。
        // Explicit historical-time, absent-index and foreign-namespace fixtures. No production/history rows are deleted.
        // 更新商品索引重建任务的 created_at=created_at-INTERVAL 8 DAY,started_at=started_at-INTERVAL 8 DAY,finished_at=finished…，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_product_index_rebuild SET created_at=created_at-INTERVAL 8 DAY,started_at=started_at-INTERVAL 8 DAY,finished_at=finished_at-INTERVAL 8 DAY WHERE namespace='repair-workflow-http-it'");
        // 保存 物理索引原实例缺失的观察值，供后续测试步骤使用。
        long absent=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        // 向商品索引重建任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,finished_at) VALUES (?,'PR-CLEANUP-ABSENT','repair-workflow-http-it',955001,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('cd',32)),6,7,2,4,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)",absent,UUID.randomUUID().toString());
        // 更新商品索引代际路由状态的 last_allocated_generation=7,revision=revision+1，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_product_index_state SET last_allocated_generation=7,revision=revision+1 WHERE namespace='repair-workflow-http-it'");
        // 向商品索引重建任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
        // 保存 其他所属方或命名空间的测试资源，供后续测试步骤使用。
        long foreign=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,finished_at) VALUES (?,'PR-CLEANUP-FOREIGN','foreign-cleanup-fixture',955001,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('ef',32)),1,2,2,4,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)",foreign,UUID.randomUUID().toString());
        // 通过实际 ES 别名 API 原子调整读别名，构造指定活跃代际或别名保护状态。
        es.indices().updateAliases(r->r.actions(a->a.add(v->v.index(NS+5).alias("synthetic-retention-hold").isWriteIndex(false))));
        // 断言 分页返回结果中的 结果列表等于 6。
        // 场景 cleanup-old-terminal-candidates：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 分页返回结果中的 rollbackGeneration等于 3。
        // 创建测试字段映射。
        // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
        var page=json("cleanup-old-terminal-candidates","GET",CLEANUP,admin,null,null,200);assertThat(page.path("items").size()).isEqualTo(6);assertThat(page.path("rollbackGeneration").asInt()).isEqualTo(3);var byGen=new HashMap<Integer,JsonNode>();for(var item:page.path("items"))byGen.put(item.path("generation").asInt(),item);
        // 断言 byGen.get(2)中的 eligible包含 "ROLLBACK_GENERATION"。
        // 断言 byGen.get(2)中的 eligible为真。
        // 断言 byGen.get(4)中的 eligible为真。
        // 对byGen.get(2)中的 候选确认指纹符合指定格式，验证当前场景的数据约束。
        // 断言 byGen.get(3)中的 protections包含 "ROLLBACK_GENERATION"。
        // 断言 byGen.get(5)中的 protections包含 "INDEX_HAS_ALIASES"。
        // 断言 byGen.get(6)中的 protections包含 "ACTIVE_GENERATION"。
        // 断言 byGen.get(7)中的 indexPresent为假。
        // 断言 byGen.get(7)中的 eligible为假。
        assertThat(byGen.get(2).path("eligible").asBoolean()).isTrue();assertThat(byGen.get(4).path("eligible").asBoolean()).isTrue();assertThat(byGen.get(2).path("candidateFingerprint").asText()).matches("[0-9a-f]{64}");assertThat(byGen.get(3).path("protections").toString()).contains("ROLLBACK_GENERATION");assertThat(byGen.get(5).path("protections").toString()).contains("INDEX_HAS_ALIASES");assertThat(byGen.get(6).path("protections").toString()).contains("ACTIVE_GENERATION");assertThat(byGen.get(7).path("indexPresent").asBoolean()).isFalse();assertThat(byGen.get(7).path("eligible").asBoolean()).isFalse();
        // 断言 one中的 结果列表、任务标识大于 two.path("items"。
        // 场景 cleanup-page-one：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 场景 cleanup-page-two：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var one=json("cleanup-page-one","GET",CLEANUP+"?limit=2",admin,null,null,200);var two=json("cleanup-page-two","GET",CLEANUP+"?limit=2&cursor="+one.path("nextCursor").asText(),admin,null,null,200);assertThat(one.path("items").get(1).path("jobId").asLong()).isGreaterThan(two.path("items").get(0).path("jobId").asLong());
        // 撤销角色的当前权限关联，检验缓存或令牌不能替代数据库授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
        // 场景 cleanup-current-permission-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        // 场景 cleanup-current-permission-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{call("cleanup-current-permission-revoked","GET",CLEANUP,admin,null,null,403);}finally{jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
        // 场景 cleanup-route-changed-during-es-read：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        // 设置原子状态或故障模式。
        // 场景 cleanup-route-refreshed：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        drift.set(true);call("cleanup-route-changed-during-es-read","GET",CLEANUP,admin,null,null,409);json("cleanup-route-refreshed","GET",CLEANUP,admin,null,null,200);
        // 通过实际 ES 别名 API 原子调整读别名，构造指定活跃代际或别名保护状态。
        es.indices().updateAliases(r->r.actions(a->a.add(v->v.index(NS+6).alias("repair-workflow-http-it_product_read").isWriteIndex(false).filter(q->q.matchAll(m->m)))));
        // 通过实际 ES 别名 API 原子调整读别名，构造指定活跃代际或别名保护状态。
        // 场景 cleanup-invalid-read-alias：核对非法路径、查询或请求体的输入边界，预期 503（依赖不可用拒绝）。
        try{call("cleanup-invalid-read-alias","GET",CLEANUP,admin,null,null,503);}finally{es.indices().updateAliases(r->r.actions(a->a.add(v->v.index(NS+6).alias("repair-workflow-http-it_product_read").isWriteIndex(false).filter(q->q.term(t->t.field("status").value("ON_SALE"))))));}
        // 持有连接池中的连接直到本块结束，模拟权限数据库无法再取得连接的场景。
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()){call("cleanup-database-unavailable","GET",CLEANUP,admin,null,null,503);}
        // 场景 cleanup-recovered：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("cleanup-recovered","GET",CLEANUP,admin,null,null,200);
        // 场景 cleanup-post-is-not-authorized：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("cleanup-post-is-not-authorized","POST",CLEANUP,admin,null,Map.of("confirmation","DELETE"),403);
        // 断言 operation.has("get")为真。
        // 场景 cleanup-openapi：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 计算当前配置项对应的接口路径。
        // 断言 operation.has("post")为假。
        // 断言 operation中的 get、security为真。
        // 断言 api中的 components、schemas、ProductIndexCleanupCandidate、properties为真。
        var api=JSON.readTree(call("cleanup-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var operation=api.path("paths").path("/api/v1"+CLEANUP);assertThat(operation.has("get")).isTrue();assertThat(operation.has("post")).isFalse();assertThat(operation.path("get").path("security").get(0).has("bearerAuth")).isTrue();assertThat(api.path("components").path("schemas").path("ProductIndexCleanupCandidate").path("properties").has("protections")).isTrue();
        // 断言 es.indices().exists(r->r.index(NS+generation)).value()等于 8。
        // 断言 es.indices().exists(r->r.index(NS+generation)).value()为真。
        // 断言 es.indices().exists(r->r.index(NS+7)).value()为假。
        // 核对读别名实际指向预期代际。
        // 断言 EMBEDDINGS.get()等于 8。
        // 断言 商品索引重建任务记录数等于 6。
        for(int generation:List.of(1,2,3,4,5,6))assertThat(es.indices().exists(r->r.index(NS+generation)).value()).isTrue();assertThat(es.indices().exists(r->r.index(NS+7)).value()).isFalse();aliasIs(6);assertThat(EMBEDDINGS.get()).isEqualTo(8);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace='repair-workflow-http-it'",Integer.class)).isEqualTo(6);
        // 补充本场景统计、资源标识与结果事实。
        // 记录当前业务事实。
        // 更新cleanupCompleted，供当前场景后续步骤读取。
        cleanupFacts.putAll(Map.of("knownTaskTargets",6,"eligibleGenerations",List.of(2,4),"rollbackProtectedGeneration",3,"aliasedProtectedGeneration",5,"activeProtectedGeneration",6,"absentGeneration",7,"actualIndexDeletes",0,"extraModelCalls",0,"remoteReadChecksOutsideSqlTransaction",remote.get(),"retentionDays",7));cleanupFacts.put("explicitFixtures",List.of("eight-day synthetic history aging","absent target7 and foreign namespace history","non-read alias on generation5","SQL revision drift during remote read","malformed read alias filter restored","SQL permission revoke/restore and connection pool exhaustion"));cleanupCompleted=true;
    }
    // 构造限定商品 ID 的修复请求，携带代际、契约指纹和处理预算上限。
    // 参数 preview：含契约、代际或指纹的操作预览；product：目标商品公开标识。
    Map<String,Object> repair(JsonNode preview,String product){return Map.of("requestId",UUID.randomUUID().toString(),"productId",product,"expectedActiveGeneration",preview.path("activeGeneration").asInt(),"expectedContractFingerprint",preview.path("contractFingerprint").asText(),"maxProducts",4,"maxEmbeddingCalls",1,"confirmation","REPAIR");}
    // 通过显式发布入口推进配置或索引发布，并核对响应。
    // 参数 admin：管理员访问令牌；id：当前操作的业务主键。
    // 场景 publish-detail-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
    // 场景 publish-：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
    // 在指定超时内等待并发屏障或业务条件成立。
    void publish(String admin,String id)throws Exception{var detail=json("publish-detail-"+id,"GET",BASE+"/"+id,admin,null,null,200);json("publish-"+id,"POST",BASE+"/"+id+"/publish",admin,null,publication(detail),202);await("published-"+id,()->"PUBLISHED".equals(status(id)));}
    // 向指定测试代际写入特定版本内容，模拟索引漂移。
    // 参数 generation：待观察或操作的索引代际；id：当前操作的业务主键；version：预期业务版本或配置版本；payload：待写入的商品索引字段映射。
    public void overwrite(int generation,String id,long version,Map<String,Object> payload)throws Exception{es.index(r->r.index(NS+generation).id(id).version(version).versionType(co.elastic.clients.elasticsearch._types.VersionType.ExternalGte).refresh(co.elastic.clients.elasticsearch._types.Refresh.WaitFor).document(payload));}
    // 将场景执行状态、请求与事实写入验收证据文件。
    @AfterEach void saveEvidence()throws Exception{
        // 记录observedEmbeddingHttpCalls、observedChatHttpCalls，供最终验收证据核对。
        // 记录observedEmbeddingHttpCalls，供最终验收证据核对。
        // 记录observedChatHttpCalls，供最终验收证据核对。
        facts.putIfAbsent("observedEmbeddingHttpCalls",EMBEDDINGS.get());facts.putIfAbsent("observedChatHttpCalls",CHATS.get());
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of("target/gates/product-repair-workflow-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests.stream().filter(r->!r.get("case").toString().startsWith("cleanup-")&&!r.get("case").toString().startsWith("deletion-")&&!r.get("case").toString().startsWith("reconciliation-")&&!r.get("case").toString().startsWith("scoped-repair-")).toList(),"facts",facts,"scope","Actual login/JWT and strict single-product repair HTTP; three API-created live products, automatic copy/rebuild/publication, target-only model requests and controlled ES corruption","limitations","Single JVM, synthetic identities/category/prompts and initial alias deployment fixtures; local synthetic models, 1s scan/heartbeat; SQL grant revocation and direct ES same-version corruption fixtures; not formal provider/UI/capacity or process failover"));
        // 确定当前场景的验收证据或合成资源文件路径。
        Path cleanupOutput=Path.of("target/gates/product-index-cleanup-http.json");
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(cleanupOutput.toFile(),Map.of("completed",completed&&cleanupCompleted,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("cleanup-")).toList(),"facts",cleanupFacts,"baselineRepairHttpObservations",repairRequestCount,"scope","Actual administrator cleanup preview HTTP over real generation history/ES metadata; no delete implementation or execution","limitations","Synthetic history aging/absent-target/foreign-namespace fixtures and intentional SQL/alias faults; prior real repair chain separate; not cleanup deletion, formal UI/retention approval/capacity or multi-instance"));
        // 确定当前场景的验收证据或合成资源文件路径。
        Path deletionOutput=Path.of("target/gates/product-index-deletion-http.json");
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(deletionOutput.toFile(),Map.of("completed",completed&&deletion!=null&&deletion.completed,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("deletion-")).toList(),"facts",deletion==null?Map.of():deletion.facts,"baselineRepairHttpObservations",repairRequestCount,"scope","Actual login/JWT cleanup confirmation, automatically scheduled deletion/reauthorization/cancellation over exact synthetic generations2/4","limitations","Initial alias/reference identities and prior history/role/alias faults are explicit fixtures. Worker/port spy barriers control races; no manual worker calls. Not production deletion, independent quality, capacity or multi-instance."));
        // 记录单商品修复的向量复用、代际发布与清理证据。
        saveScopedRepairEvidence();
        // 确定当前场景的验收证据或合成资源文件路径。
        Path reconciliationOutput=Path.of("target/gates/product-index-reconciliation-http.json");
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(reconciliationOutput.toFile(),Map.of("completed",completed&&reconciliation!=null&&reconciliation.completed,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("reconciliation-")).toList(),"facts",reconciliation==null?Map.of():reconciliation.facts,"scope","Actual JWT metadata-only original UUID reconciliation, concurrent repeat and audit rollback; no additional removal calls","limitations","Three synthetic REVIEW_REQUIRED intents for missing7/replaced8/present5 are explicit legacy-state fixtures. Earlier deletion32/preview19/repair53 phases remain separate; not proof of real historical existence for synthetic old UUIDs."));
    }
    // 记录单商品修复的向量复用、代际发布与清理证据。
    void saveScopedRepairEvidence()throws Exception{
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of("target/gates/product-scoped-repair-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed&&scopedRepair!=null&&scopedRepair.completed,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("scoped-repair-")).toList(),"facts",scopedRepair==null?Map.of():scopedRepair.facts,"scope","Actual JWT product-scoped operator repair admission, build, explicit bounded publication, revocation and reauthorization; prior administrator/cleanup phases separate","limitations","Synthetic catalog/models/SQL audit trigger and automatic scheduler executor barriers, 1s test timings. Not arbitrary OS crash, capacity, formal quality or multi-instance acceptance."));
    }


    // 提供本场景运营人员数据库主键。
    public long operatorUserId(){return 955002L;}
    // 提供本场景管理员数据库主键。
    public long adminUserId(){return 955001L;}
    // 提供当前测试部署的索引命名空间。
    public String deploymentNamespace(){return "repair-workflow-http-it";}
    // 撤销操作者当前的索引维护权限。
    public void revokeMaintenance(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");}
    // 恢复操作者的索引维护权限，供人工重新授权场景使用。
    public void restoreMaintenance(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
    // 提供场景共用的 JSON 编解码器。
    public ObjectMapper mapper(){return JSON;}
    // 提供向量调用计数器或合成向量客户端。
    public AtomicInteger embeddings(){return EMBEDDINGS;}
    // 返回本场景专用的资源命名空间。
    public String ns(){return NS;}
    // 返回重建或修复业务接口基础路径。
    public String basePath(){return BASE;}
    // 返回索引清理业务接口路径。
    public String cleanupPath(){return CLEANUP;}
    // 提供核对数据库事实的 JDBC 模板。
    public JdbcTemplate jdbc(){return jdbc;}
    // 提供真实测试 Elasticsearch 客户端。
    public ElasticsearchClient es(){return es;}
    // 提供模型预算状态查询端口。
    public ModelCallBudgetStatusPort budget(){return budget;}
    // 提供运行场景的 Spring 应用上下文。
    public org.springframework.context.ApplicationContext context(){return context;}
    // 提供商品索引初始化与契约管理器。
    public ProductSearchIndexProvisioner productIndexes(){return productIndexes;}
    // 提供索引实时元数据读取器。
    public ElasticsearchProductIndexInventory indexInventory(){return indexInventory;}
    // 提供清理任务执行器。
    public ProductCleanupExecutor cleanupExecutor(){return cleanupExecutor;}
    // 提供远程物理索引删除端口。
    public ElasticsearchProductIndexRemoval cleanupRemoval(){return cleanupRemoval;}
    // 提供重建任务执行器。
    public ProductRebuildExecutor rebuildExecutor(){return rebuildExecutor;}
    // 提供索引发布执行器。
    public ProductPublicationExecutor publicationExecutor(){return publicationExecutor;}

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
    // 构造发布请求，绑定任务预览中的代际与契约信息。
    // 参数 job：索引任务标识或任务记录。
    public Map<String,Object> publication(JsonNode job){return Map.of("sourceGeneration",job.path("sourceGeneration").asInt(),"targetGeneration",job.path("targetGeneration").asInt(),"contractFingerprint",job.path("contractFingerprint").asText(),"confirmation","PUBLISH");}
    // 读取或断言业务状态，验证操作的实际流转。
    // 参数 id：当前操作的业务主键。
    public String status(String id){return jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,id);}
    // 读取商品业务版本与搜索确认版本，核对投影进度。
    // 参数 product：目标商品公开标识。
    int version(String product){return jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product);}
    // 核对读别名确实指向指定物理代际。
    // 参数 generation：待观察或操作的索引代际。
    public void aliasIs(int generation)throws Exception{assertThat(es.indices().getAlias(r->r.name("repair-workflow-http-it_product_read")).result().keySet()).containsExactly("repair-workflow-http-it_product_v"+generation);}
    // 在有限等待时间内等待指定条件或并发屏障，超时使测试失败。
    // 参数 name：验收步骤名称；condition：有界轮询所等待的业务条件。
    // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
    // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
    // 短暂让出执行时间，避免状态轮询持续占用 CPU。
    // 当前测试前置条件或等待结果不成立，直接报告断言失败。
    public void await(String name,java.util.function.BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);while(System.nanoTime()<end){if(condition.getAsBoolean())return;Thread.sleep(200);}throw new AssertionError(name+" did not complete automatically");}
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
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+(path.startsWith("/v3/")?"":"/api/v1")+path);}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    public JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    public JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    public HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return exchange(name,method,path,token,cookie,body==null?null:JSON.writeValueAsString(body),status);}
    // 原样发送 JSON 文本，以覆盖格式错误、额外字段等输入边界。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    public HttpResponse<String> raw(String name,String method,String path,String token,String body,int status)throws Exception{return exchange(name,method,path,token,null,body,status);}
    // 发送指定 HTTP 请求并读取响应内容。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
    // 仅在提供身份令牌时添加 Bearer 认证头。
    // 仅在提供游客凭证时添加会话 Cookie。
    // 按 (!method.equals("GET") 条件决定是否处理当前请求或退出等待。
    // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 收集请求证据并核对状态与脱敏。
    // 按 ((path.startsWith(BASE) 条件决定是否处理当前请求或退出等待。
    // 返回HTTP 响应，供场景后续操作或断言复用。
    HttpResponse<String> exchange(String name,String method,String path,String token,String cookie,String body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);if((path.startsWith(BASE)||path.startsWith(REPAIR)||path.startsWith(CLEANUP)||path.startsWith(ProductCleanupTaskHttpScenario.BASE))&&status<300)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if((path.startsWith(BASE)||path.startsWith(REPAIR)||path.startsWith(CLEANUP)||path.startsWith(ProductCleanupTaskHttpScenario.BASE)))assertThat(response.body()).doesNotContain("leaseOwner","leaseToken","requestHash","namespace","jdbc:");return response;}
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
            // 断言 HTTP 请求中的 model等于 "synthetic-embedding"。
            // 断言 HTTP 请求中的 向量维度等于 2。
            assertThat(request.path("model").asText()).isEqualTo("synthetic-embedding");assertThat(request.path("dimensions").asInt()).isEqualTo(2);
            // 创建可追加的场景结果集合。
            // 计算当前配置项对应的接口路径。
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            int count=request.path("input").size();var vectors=new ArrayList<Map<String,Object>>();for(int n=0;n<count;n++)vectors.add(Map.of("index",n,"embedding",List.of(1.0,0.0)));
            // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
            // 将合成上游响应编码为 JSON 字节。
            // 写出本地合成服务的 HTTP 状态和响应长度。
            // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
            // 启动本地合成服务或独立测试工作进程。
            // 返回本地合成 HTTP 服务，供场景后续操作或断言复用。
            byte[] bytes=JSON.writeValueAsBytes(Map.of("data",vectors));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}});server.start();return server;
    // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
