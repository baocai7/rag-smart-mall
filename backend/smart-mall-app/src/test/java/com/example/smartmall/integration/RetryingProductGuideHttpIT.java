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

// 只预置身份、引用分类和提示词；商品、媒体、SKU、知识、分片与引用都经过实际业务流程生成。
/** Only identities/reference category/prompts are seeded; product/media/SKU/knowledge/chunks/citations use production flows. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        // 关闭测试启动横幅；限制测试日志级别；关闭RAG 恢复任务。
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        // 启用知识索引工作线程；延后自动轮询，避免与手动故障交错争抢任务。
        "smart-mall.knowledge.index-worker.enabled=true","smart-mall.knowledge.index-worker.initial-delay-ms=0",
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
        "smart-mall.deployment.elasticsearch-index-prefix=retrying-guide-http-it",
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
// 验证商品导购候选与索引任务重试的集成行为。
class RetryingProductGuideHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 保存 测试浏览器来源、测试登录口令，供本类场景共享。
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-retrying-guide",SECRET="synthetic-retrying-guide-secret",BUCKET="synthetic-retrying-guide";
    // 保存 检测商品私有字段泄露的合成标记、检测知识原文泄露的合成标记、检测上游错误正文泄露的合成标记，供本类场景共享。
    static final String PRODUCT_MARKER="ProductRetryPayloadXYZ",KNOWLEDGE_MARKER="KnowledgeRetryPayloadXYZ",UPSTREAM_MARKER="SYNTHETIC_PROVIDER_FAILURE_DO_NOT_PERSIST";
    // 保存 抽取当前显式购物偏好的合成提示词、限定导购审核主题的合成提示词，供本类场景共享。
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    // 保存 包含预算与使用场景的合成用户提问，供本类场景共享。
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    // 保存 用于检索和引用的合成知识正文、检测知识原文泄露的合成标记，供本类场景共享。
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。"+KNOWLEDGE_MARKER;
    // 创建线程安全调用计数器。
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    // 创建原子故障开关。
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    // 保存 当前故障注入模式，供本类场景共享。
    static volatile FaultPlan fault;
    // 创建线程安全调用计数器。
    static final AtomicInteger FAILURE_RESPONSES=new AtomicInteger();
    // 验证商品导购候选与索引任务重试的集成行为。
    static class FaultPlan {
        // 创建线程安全调用计数器。
        // 保存 用于精确定位故障或检查泄露的合成标记，供本类场景共享。
        final String marker;final AtomicInteger attempts=new AtomicInteger();
        // 创建并发信号闩以固定测试交错顺序。
        final CountDownLatch firstEntered=new CountDownLatch(1),firstRelease=new CountDownLatch(1),retryEntered=new CountDownLatch(1),retryRelease=new CountDownLatch(1);
        // 保存 实际重试模型请求的到达时刻、上游失败响应已释放的标记、上游重试请求已释放的标记，供后续测试步骤使用。
        // 保存 实际重试模型请求的到达时刻，供后续测试步骤使用。
        // 保存 上游失败响应已释放的标记、上游重试请求已释放的标记，供后续测试步骤使用。
        volatile long retryRequestMillis;volatile boolean failureReleased,retryReleased;
        // 补充该方法的身份、资源、内容或预期结果参数，限定辅助操作的输入。
        FaultPlan(String marker){this.marker=marker;}
        // 释放测试创建的连接、传输层或线程资源。
        // 释放对应信号闩，让等待线程继续处理。
        void close(){firstRelease.countDown();retryRelease.countDown();}
    }
    // 创建场景所需线程池，支持受控并发或心跳调度。
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("retrying_product_guide_it").withUsername("test").withPassword("synthetic-test");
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
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    // 从测试上下文注入测试用户密码编码器。
    // 从测试上下文注入MinIO 对象存储客户端。
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@Autowired io.minio.MinioClient minio;
    // 从测试上下文注入商品物理索引初始化器。
    @Autowired ProductSearchIndexProvisioner productIndexes;
    // 从测试上下文注入商品索引工作配置、知识索引工作配置。
    // 从测试上下文注入商品索引工作配置。
    // 从测试上下文注入知识索引工作配置。
    @Autowired ProductOutboxWorkerProperties productProperties;@Autowired KnowledgeIndexWorkerProperties knowledgeProperties;
    // 从测试上下文注入测试应用上下文。
    @Autowired org.springframework.context.ApplicationContext context;
    // 从测试上下文注入知识物理索引与契约初始化器。
    @Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    // 从测试上下文注入Elasticsearch 客户端、模型调用预算状态端口。
    // 从测试上下文注入Elasticsearch 客户端。
    // 从测试上下文注入模型调用预算状态端口。
    @Autowired ElasticsearchClient es;@Autowired ModelCallBudgetStatusPort budget;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    // 创建可追加的场景结果集合。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();final List<Map<String,Object>> requests=new ArrayList<>(),work=new ArrayList<>();
    // 释放测试创建的连接、传输层或线程资源。
    // 按 (fault!=null) 条件决定是否处理当前请求或退出等待。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void close(){if(fault!=null)fault.close();MODEL.stop(0);THREADS.shutdownNow();}
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Guest(String id,String cookie) { }
    // 保存 上一轮导购返回的结构化结果，供后续测试步骤使用。
    Map<String,Object> lastTurn;

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(210)
    // 验证自动重试遵循实际退避期限，故障恢复前不暴露部分发布结果。
    void scheduledRetriesHonorRealBackoffAndRecoverWithoutPartialPublication()throws Exception{
        // 断言 context.getBeansOfType(ProductOutboxJobScheduler.class)的数量为 1。
        // 断言 context.getBeansOfType(KnowledgeIndexJobScheduler.class)的数量为 1。
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).hasSize(1);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 通过实际业务入口建立后续购物或索引场景的基础资源。
        // 建立当前场景专用存储桶。
        // 设置测试索引读别名的目标代际。
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        // 场景 create-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","RETRY-GUIDE-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        // 场景 upload-main-image：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        // 场景 bind-main-image：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        // 场景 create-sku：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String sku=json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","RETRY-GUIDE-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        // 场景 submit-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        await("review-auto-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        // 组合本次故障注入模式及同步屏障，固定真实业务调用的交错位置。
        // 通过实际会话接口创建游客会话，保存会话标识和 Set-Cookie 凭证。
        // 通过导购接口确认用户偏好，推进真实导购状态机。
        // 更新当前故障注入模式，供当前场景后续步骤读取。
        var guest=guest();confirmPreferences(guest);var productFault=new FaultPlan(PRODUCT_MARKER);fault=productFault;
        // 保存 第一轮商品任务租约所有者、当前商品索引任务标识，供后续测试步骤使用。
        // 保存 第一轮商品任务租约所有者，供后续测试步骤使用。
        // 保存 当前商品索引任务标识，供后续测试步骤使用。
        String firstProductOwner;long productJob;
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 场景 publish-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);
            // 断言 productFault.firstEntered.await(10,TimeUnit.SECONDS)为真。
            assertThat(productFault.firstEntered.await(10,TimeUnit.SECONDS)).isTrue();
            // 选取第一轮商品任务租约所有者作为断言对象，后续检查其值、状态或可见性。
            // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
            firstProductOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product);assertThat(firstProductOwner).startsWith("product-");
            // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
            productJob=jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product);
        // 无论断言是否成功，都释放阻塞线程。
        }finally{productFault.firstRelease.countDown();}
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        await("product-retry-wait",()->"RETRY_WAIT".equals(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product)));
        // 断言 索引任务的 retry_count 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,productJob)).isEqualTo(1);
        // 断言 索引任务的 error_code 查询值等于 "EMBEDDING_UNAVAILABLE"。
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,productJob)).isEqualTo("EMBEDDING_UNAVAILABLE");
        // 核对任务租约所有者与截止时间都已清空，避免后续领取被旧租约阻塞。
        // 读取任务下次可执行时刻，验证真实重试退避没有被提前绕过。
        assertReleased(productJob);long productDue=retryDeadline(productJob);
        // 断言 hidden中的 candidateCount等于 "CLARIFY"。
        // 获取导购方案快照。
        // 断言 hidden中的 candidateCount为零。
        // 断言 hidden中的 outcome等于 "CLARIFY"。
        var hidden=plan(turn(guest));assertThat(hidden.path("candidateCount").asInt()).isZero();assertThat(hidden.path("outcome").asText()).isEqualTo("CLARIFY");
        // 断言 商品的 search_version 查询值等于 3。
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 断言 productFault.retryEntered.await(45,TimeUnit.SECONDS)为真。
            assertThat(productFault.retryEntered.await(45,TimeUnit.SECONDS)).as("Product retry must be scheduled after its actual 30s deadline").isTrue();
            // 选取productFault.retryRequestMillis作为断言对象，后续检查其值、状态或可见性。
            assertThat(productFault.retryRequestMillis).isGreaterThanOrEqualTo(productDue);
            // 断言 会话或媒体所属方不等于 firstProductOwner。
            // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product);assertThat(owner).startsWith("product-").isNotEqualTo(firstProductOwner);
            // 断言 索引任务的 id 查询值等于 productJob。
            assertThat(jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product)).isEqualTo(productJob);
            // 将本次观察结果加入集合。
            work.add(Map.of("stage","product-new-owner-retry","sameJob",true,"newOwner",true,"attempts",productFault.attempts.get(),"retryAfterStoredDeadline",true));
        // 无论断言是否成功，都释放阻塞线程。
        }finally{productFault.retryRelease.countDown();}
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        await("product-recovered",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==4);
        // 断言 productFault.attempts.get()等于 2。
        // 断言 productFault.failureReleased为真。
        // 断言 productFault.retryReleased为真。
        assertThat(productFault.attempts.get()).isEqualTo(2);assertThat(productFault.failureReleased).isTrue();assertThat(productFault.retryReleased).isTrue();
        // 核对导购返回的候选商品与版本。
        // 保存 商品封面内容路径，供后续测试步骤使用。
        String cover="/api/v1/files/"+file+"/content";assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 场景 create-product-knowledge：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","RETRY_GUIDE_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        // 组合本次故障注入模式及同步屏障，固定真实业务调用的交错位置。
        // 更新当前故障注入模式，供当前场景后续步骤读取。
        // 保存 索引任务标识或任务记录、第一轮知识任务租约所有者，供后续测试步骤使用。
        var knowledgeFault=new FaultPlan(KNOWLEDGE_MARKER);fault=knowledgeFault;String version,job,firstKnowledgeOwner;
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
            // 计算当前配置项对应的接口路径。
            var reception=upload("upload-real-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);version=reception.path("versionId").asText();job=reception.path("jobId").asText();
            // 断言 knowledgeFault.firstEntered.await(10,TimeUnit.SECONDS)为真。
            // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
            // 选取第一轮知识任务租约所有者作为断言对象，后续检查其值、状态或可见性。
            assertThat(knowledgeFault.firstEntered.await(10,TimeUnit.SECONDS)).isTrue();firstKnowledgeOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job);assertThat(firstKnowledgeOwner).startsWith("knowledge-");
        // 无论断言是否成功，都释放阻塞线程。
        }finally{knowledgeFault.firstRelease.countDown();}
        // 保存 当前知识索引任务标识、索引任务标识或任务记录，供本类场景共享。
        final String knowledgeJob=job;
        // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
        await("knowledge-retry-wait",()->"RETRY_WAIT".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));
        // 断言 ai_knowledge_version 表的 status 查询值等于 "FAILED"。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("FAILED");
        // 断言 索引任务的 retry_count 查询值等于 1。
        // 核对任务租约所有者与截止时间都已清空，避免后续领取被旧租约阻塞。
        // 读取任务下次可执行时刻，验证真实重试退避没有被提前绕过。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);assertReleased(Long.parseLong(job));long knowledgeDue=retryDeadline(Long.parseLong(job));
        // 断言 索引任务的 error_code 查询值等于 "EMBEDDING_UNAVAILABLE"。
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("EMBEDDING_UNAVAILABLE");
        // 断言 索引任务的 error_message 查询值不泄露或不包含 UPSTREAM_MARKER。
        assertThat(Optional.ofNullable(jdbc.queryForObject("SELECT error_message FROM ops_index_job WHERE id=?",String.class,job)).orElse("")).doesNotContain(UPSTREAM_MARKER);
        // 断言 ai_knowledge_chunk 表记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
        // 场景 failed-index-not-publishable：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        // 核对导购返回的候选商品与版本。
        action("failed-index-not-publishable",version,"publish",0,operator,409);assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 断言 knowledgeFault.retryEntered.await(45,TimeUnit.SECONDS)为真。
            assertThat(knowledgeFault.retryEntered.await(45,TimeUnit.SECONDS)).as("Knowledge retry must be scheduled after its actual 30s deadline").isTrue();
            // 选取knowledgeFault.retryRequestMillis作为断言对象，后续检查其值、状态或可见性。
            assertThat(knowledgeFault.retryRequestMillis).isGreaterThanOrEqualTo(knowledgeDue);
            // 断言 会话或媒体所属方不等于 firstKnowledgeOwner。
            // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job);assertThat(owner).startsWith("knowledge-").isNotEqualTo(firstKnowledgeOwner);
            // 将本次观察结果加入集合。
            work.add(Map.of("stage","knowledge-new-owner-retry","sameJob",true,"newOwner",true,"attempts",knowledgeFault.attempts.get(),"retryAfterStoredDeadline",true));
        // 无论断言是否成功，都释放阻塞线程。
        }finally{knowledgeFault.retryRelease.countDown();}
        // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
        await("knowledge-recovered",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));
        // 断言 knowledgeFault.attempts.get()等于 2。
        // 断言 knowledgeFault.failureReleased为真。
        // 断言 knowledgeFault.retryReleased为真。
        assertThat(knowledgeFault.attempts.get()).isEqualTo(2);assertThat(knowledgeFault.failureReleased).isTrue();assertThat(knowledgeFault.retryReleased).isTrue();
        // 断言 ai_knowledge_chunk 表记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isEqualTo(1);
        // 断言 es.count(r->r.index(knowledgeIndexes.configuredContract().physicalIndexName())).count()等于 1。
        assertThat(es.count(r->r.index(knowledgeIndexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        // 断言 ai_knowledge_version 表的 status 查询值等于 "INDEXING"。
        // 核对导购返回的候选商品与版本。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 场景 publish-recovered-knowledge：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 发送一轮导购对话并读取结构化结果。
        // 获取导购方案快照。
        // 核对导购返回的候选商品与版本。
        action("publish-recovered-knowledge",version,"publish",0,operator,200);var response=turn(guest);var published=plan(response);assertCandidate(published,product,sku,cover,true);
        // 断言 published中的 guideRound等于 5。
        // 断言 消息引用记录数等于 1。
        assertThat(published.path("guideRound").asInt()).isEqualTo(5);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        // 断言 rawTurn(guest,lastTurn,200)的响应内容等于 response.body()。
        // 保存 操作前已使用的向量预算、操作前已使用的聊天预算，供后续测试步骤使用。
        int beforeEmbedding=EMBEDDINGS.get(),beforeChat=CHATS.get();assertThat(rawTurn(guest,lastTurn,200).body()).isEqualTo(response.body());
        // 断言 history.get(9)中的 guidePlan等于 published。
        // 场景 retry-recovered-history：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var history=json("retry-recovered-history","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(history.get(9).path("guidePlan")).isEqualTo(published);
        // 断言 EMBEDDINGS.get()等于 beforeEmbedding。
        // 断言 CHATS.get()等于 beforeChat。
        assertThat(EMBEDDINGS.get()).isEqualTo(beforeEmbedding);assertThat(CHATS.get()).isEqualTo(beforeChat);
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        // 场景 off-sale-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("off-sale-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",4),200);await("off-sale-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==5);
        // 断言 Outbox 事件记录数等于 3。
        // 断言 索引任务记录数等于 4。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE status='PUBLISHED'",Integer.class)).isEqualTo(3);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(4);
        // 断言 索引任务的 SUM(retry_count) 查询值等于 2。
        // 断言 FAILURE_RESPONSES.get()等于 2。
        assertThat(jdbc.queryForObject("SELECT SUM(retry_count) FROM ops_index_job",Integer.class)).isEqualTo(2);assertThat(FAILURE_RESPONSES.get()).isEqualTo(2);
        // 断言 索引任务的 retry_count 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,productJob)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
        // 断言 索引任务的 error_code 查询值为空。
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,productJob)).isNull();assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,job)).isNull();
        // 断言 已使用的向量调用预算等于 EMBEDDINGS.get()。
        // 断言 已使用的聊天调用预算等于 CHATS.get()。
        // 断言 MODEL_REQUESTS_VALID.get()为真。
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of("target/gates/retrying-product-guide-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                // 设置业务事实、injectedProvider503、productWorkerAttempts、knowledgeWorkerAttempts、jobRetries等结构化参数或证据字段。
                "facts",Map.of("injectedProvider503",2,"productWorkerAttempts",2,"knowledgeWorkerAttempts",2,"jobRetries",2,"succeededIndexJobs",4,"persistedCitations",1,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0,"backoffSecondsPerJob",30),
                // 设置验证范围等结构化参数或证据字段。
                "scope","Automatic real-backoff retries of product and knowledge jobs after local provider HTTP 503; API-created data and actual guide/citation/history",
                // 设置验证边界等结构化参数或证据字段。
                "limitations","One transient failure per job, one JVM, 1s scan, real unchanged 30s backoff and explicit initial product alias; not retry exhaustion, crash/lease stealing, multi-instance, real provider, UI or capacity acceptance"));
    }
    // 核对任务租约所有者与截止时间都已清空，避免后续领取被旧租约阻塞。
    // 参数 job：索引任务标识或任务记录。
    // 断言 索引任务的 lease_owner 查询值为空。
    // 断言 索引任务的 lease_until 查询值为空。
    void assertReleased(long job){assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",java.sql.Timestamp.class,job)).isNull();}
    // 读取任务下次可执行时刻，验证真实重试退避没有被提前绕过。
    // 参数 job：索引任务标识或任务记录。
    long retryDeadline(long job){
        // 更新索引任务的 指定状态字段，构造当前测试需要的状态或故障条件。
        // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
        var updated=jdbc.queryForObject("SELECT updated_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);var due=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        // 断言 Duration.between(updated,due).toMillis()等于 30000。
        // 将本次观察结果加入集合。
        // 返回due.toInstant(ZoneOffset.UTC).toEpochMilli()，供场景后续操作或断言复用。
        assertThat(Duration.between(updated,due).toMillis()).isEqualTo(30000);work.add(Map.of("stage","stored-backoff","seconds",30));return due.toInstant(ZoneOffset.UTC).toEpochMilli();
    }
    // 在有限等待时间内等待指定条件或并发屏障，超时使测试失败。
    // 参数 phase：记录投影过程的业务阶段名；ready：本场景传入的 java.util.function.BooleanSupplier 类型参数。
    // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
    // 保存 后台轮询观察次数，供后续测试步骤使用。
    // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
    // 按 (ready.getAsBoolean() 条件决定是否处理当前请求或退出等待。
    // 已达到当前等待或响应分支的目标，结束本次方法处理。
    // 短暂让出执行时间，避免状态轮询持续占用 CPU。
    // 当前测试前置条件或等待结果不成立，直接报告断言失败。
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting retry state: "+phase);}
    // 通过实际业务入口建立后续购物或索引场景的基础资源。
    void bootstrap(){
        // 逐个处理 "CUSTOMER");}，验证每条记录或等待每个并发结果。
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        for(int n=0;n<2;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic published guide','ACTIVE')",944001+n,"published_guide_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",944001+n,n==0?"PRODUCT_OPERATOR":"CUSTOMER");}
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (944101,'PUBLISHED-GUIDE-C','实时耳机')");
        // 逐个处理 ai_prompt_template 表数据库记录，验证每条记录或等待每个并发结果。
        // 逐个处理 限定导购审核主题的合成提示词，验证每条记录或等待每个并发结果。
        // 保存 选中的提示词模板或测试 Redis 模板，供后续测试步骤使用。
        // 向ai_prompt_template 表写入合成前置记录，固定后续接口与事务断言的起点。
        // 向ai_prompt_version 表写入合成前置记录，固定后续接口与事务断言的起点。
        for(int n=0;n<2;n++){String prompt=n==0?SLOT_PROMPT:QUESTION_PROMPT;long template=944201+n*2; jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (?,?,?,'Synthetic guide workflow',944001)",template,n==0?"GUIDE_SLOT_EXTRACTION":"GUIDE_FOLLOW_UP","Synthetic guide");jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',944001)",template+1,template,prompt,prompt);}
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 n：固定主键段中的夹具序号。
    String login(int n)throws Exception{return json("login-"+n,"POST","/auth/login",null,null,Map.of("account","published_guide_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    // 通过实际会话接口创建游客会话，保存会话标识和 Set-Cookie 凭证。
    // 场景 create-guest：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
    // 保存实际创建的游客会话标识和 Cookie，后续请求据此验证所属方，并返回该测试对象。
    Guest guest()throws Exception{var response=call("create-guest","POST","/assistant/sessions",null,null,Map.of(),201);return new Guest(data(response).path("sessionId").asText(),response.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    // 读取当前业务状态，供请求前后事实比较。
    // 参数 guest：当前游客会话及 Cookie。
    JsonNode state(Guest guest)throws Exception{return json("guide-state","GET","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),null,200);}
    // 通过导购接口确认用户偏好，推进真实导购状态机。
    // 参数 guest：当前游客会话及 Cookie。
    // 场景 model-preference-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
    // 断言 操作前的预览快照中的 outcome等于 "REVIEW_REQUIRED"。
    // 场景 confirm-preferences：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
    // 断言 state中的 guideRound为零。
    // 断言 state中的 guideSlots、onlyInStock为假。
    void confirmPreferences(Guest guest)throws Exception{var preview=json("model-preference-preview","POST","/assistant/sessions/"+guest.id()+"/guide-proposals",null,guest.cookie(),Map.of("message",MESSAGE,"updateMode","MERGE"),200);assertThat(preview.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");var state=json("confirm-preferences","POST","/assistant/sessions/"+guest.id()+"/guide-proposals/confirm",null,guest.cookie(),Map.of("proposalToken",preview.path("proposalToken").asText(),"expectedRevision",preview.path("expectedRevision").asText(),"confirmed",true),200);assertThat(state.path("guideRound").asInt()).isZero();assertThat(state.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();}
    // 构造本场景业务请求的明确字段，绑定预期版本、会话状态或确认指纹。
    // 参数 guest：当前游客会话及 Cookie。
    Map<String,Object> body(Guest guest)throws Exception{return Map.of("sessionId",guest.id(),"message","推荐CreatedGuide耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state(guest).path("revision").asText()));}
    // 发送一轮导购对话并读取结构化结果。
    // 参数 guest：当前游客会话及 Cookie。
    // 构造本场景业务请求的明确字段，绑定预期版本、会话状态或确认指纹。
    // 返回rawTurn(guest,lastTurn,200)，供场景后续操作或断言复用。
    HttpResponse<String> turn(Guest guest)throws Exception{lastTurn=body(guest);return rawTurn(guest,lastTurn,200);}
    // 发送原始导购请求，以覆盖幂等、冲突或失败输入。
    // 参数 guest：当前游客会话及 Cookie；body：业务请求体或待解析响应正文；status：预期状态或记录的业务状态。
    HttpResponse<String> rawTurn(Guest guest,Map<String,Object> body,int status)throws Exception{return call("guide-turn","POST","/assistant/chat/stream",null,guest.cookie(),body,status);}
    // 获取导购方案快照。
    // 参数 response：实际 HTTP 响应。
    // 断言 HTTP 响应的响应内容包含 "event:done"。
    // 逐个处理 response.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))return JSON.readTree(line.substring(5))中的 guide，验证每条记录或等待每个并发结果。
    // 当前测试前置条件或等待结果不成立，直接报告断言失败。
    JsonNode plan(HttpResponse<String> response)throws Exception{assertThat(response.body()).as(response.body()).contains("event:done").doesNotContain("event:error");for(String block:response.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))return JSON.readTree(line.substring(5)).path("guide");throw new AssertionError("Missing guide plan");}
    // 检查指定商品是否进入导购候选及其版本信息。
    // 参数 plan：当前导购方案快照；product：目标商品公开标识；sku：本场景传入的 String 类型参数；cover：商品封面公开内容路径；evidence：测试验收证据。
    // 断言 当前导购方案快照中的 outcome等于 "CANDIDATES"。
    // 断言 当前导购方案快照中的 candidateCount等于 1。
    // 计算当前配置项对应的接口路径。
    // 断言 p中的 product、主键等于 product。
    // 断言 p中的 product、defaultSkuId等于 sku。
    // 断言 p中的 product、cover等于 cover。
    // 选取p中的 matchingPrice作为断言对象，后续检查其值、状态或可见性。
    // 断言 p中的 recommendation、state等于 evidence?"AVAILABLE":"UNAVAILABLE"。
    // 按 (evidence) 条件决定是否处理当前请求或退出等待。
    void assertCandidate(JsonNode plan,String product,String sku,String cover,boolean evidence){assertThat(plan.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(plan.path("candidateCount").asInt()).isEqualTo(1);var p=plan.path("products").get(0);assertThat(p.path("product").path("id").asText()).isEqualTo(product);assertThat(p.path("product").path("defaultSkuId").asText()).isEqualTo(sku);assertThat(p.path("product").path("cover").asText()).isEqualTo(cover);assertThat(p.path("matchingPrice").decimalValue()).isEqualByComparingTo("99");assertThat(p.path("recommendation").path("state").asText()).isEqualTo(evidence?"AVAILABLE":"UNAVAILABLE");if(evidence)assertThat(p.path("recommendation").path("quote").asText()).contains("本商品适合通勤");}
    // 提交导购操作，触发真实的状态流转。
    // 参数 name：验收步骤名称；version：预期业务版本或配置版本；action：需要触发并核对错误的业务调用；sourceVersion：本场景传入的 int 类型参数；token：当前身份的 Bearer 令牌，空值表示匿名；status：预期状态或记录的业务状态。
    void action(String name,String version,String action,int sourceVersion,String token,int status)throws Exception{json(name,"POST","/admin/knowledge/versions/"+version+"/"+action,token,null,com.example.smartmall.test.KnowledgeActionPayloads.body(version,action,sourceVersion),status);}
    // 组装或发送含实际文件字节的 multipart 上传请求。
    // 参数 name：验收步骤名称；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；filename：上传文件名；mime：文件实际 MIME 类型；bytes：合成文件或响应的原始字节；status：预期状态或记录的业务状态。
    // 保存 multipart 字段分隔标记，供后续测试步骤使用。
    // 创建内存字节缓冲区以构造 multipart 内容。
    // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
    // 将当前商品事实写入索引代际。
    // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 收集请求证据并核对状态与脱敏。
    // 返回data(response)，供场景后续操作或断言复用。
    JsonNode upload(String name,String path,String token,String filename,String mime,byte[] bytes,int status)throws Exception{String boundary="PublishedGuideMultipart";var b=new java.io.ByteArrayOutputStream();b.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));b.write(bytes);b.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(b.toByteArray()));var response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return data(response);}
    // 访问商品封面内容地址与签名对象，核对原图字节。
    // 参数 cover：商品封面公开内容路径；image：上传前的合成图片字节。
    // 场景 public-created-cover：发送该步骤的真实业务请求并保留响应供后续核对，预期 307（临时内容重定向）。
    // 保存 对象存储返回的短时签名地址，供后续测试步骤使用。
    // 断言 signed.getHost()等于 MINIO.getHost()。
    // 断言 signed.getPort()等于 MINIO.getMappedPort(9000)。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 断言 HTTP 响应状态码等于 200。
    // 断言 合成响应或文件字节的响应内容等于 image。
    // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
    void verifyImage(String cover,byte[] image)throws Exception{var response=call("public-created-cover","GET",cover.substring("/api/v1".length()),null,null,null,307);URI signed=URI.create(response.headers().firstValue("Location").orElseThrow());assertThat(signed.getHost()).isEqualTo(MINIO.getHost());assertThat(signed.getPort()).isEqualTo(MINIO.getMappedPort(9000));var bytes=http.send(HttpRequest.newBuilder(signed).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());assertThat(bytes.statusCode()).isEqualTo(200);assertThat(bytes.body()).isEqualTo(image);requests.add(Map.of("case","signed-created-cover-bytes","status",200,"scope","local synthetic storage GET; URL omitted"));}
    // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
    // 创建可编码为真实格式的合成图像。
    // 创建内存字节缓冲区以构造 multipart 内容。
    // 断言 javax.imageio.ImageIO.write(image,"png",bytes)为真。
    // 返回bytes.toByteArray()，供场景后续操作或断言复用。
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
    // 仅在提供身份令牌时添加 Bearer 认证头。
    // 仅在提供游客凭证时添加会话 Cookie。
    // 按 (!method.equals("GET") 条件决定是否处理当前请求或退出等待。
    // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 收集请求证据并核对状态与脱敏。
    // 返回HTTP 响应，供场景后续操作或断言复用。
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return response;}
    // 记录请求状态并检查预期结果及敏感信息脱敏。
    // 参数 name：验收步骤名称；response：实际 HTTP 响应；status：预期 HTTP 状态码。
    // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
    // 断言 HTTP 响应状态码等于 status。
    // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
    void record(String name,HttpResponse<String> response,int status){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey","password_hash",UPSTREAM_MARKER);}
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    // 选择本机回环地址与随机可用端口，隔离合成模型服务。
    // 给本地服务配置测试线程池。
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            // 计算当前配置项对应的接口路径。
            // 保存 当前活跃索引代际、当前故障注入模式，供后续测试步骤使用。
            // 保存 当前条件实际命中的记录，供后续测试步骤使用。
            // 逐个处理 HTTP 请求中的 input，验证每条记录或等待每个并发结果。
            var active=fault;boolean matched=false;for(var input:request.path("input"))if(active!=null && input.asText().contains(active.marker))matched=true;
            // 当 matched 成立时进入该场景分支。
            if(matched){
                // 原子累计一次调用或已完成事件。
                int attempt=active.attempts.incrementAndGet();
                // 按 (attempt==1) 条件决定是否处理当前请求或退出等待。
                // 等待独立工作进程到达故障注入点。
                // 更新上游失败响应已释放的标记，供当前场景后续步骤读取。
                // 向本地合成模型请求写出受控响应。
                // 原子累计一次调用或已完成事件。
                // 已达到当前等待或响应分支的目标，结束本次方法处理。
                if(attempt==1){active.firstEntered.countDown();awaitGate(active.firstRelease);active.failureReleased=true;reply(e,503,Map.of("error",Map.of("message",UPSTREAM_MARKER,"type","service_unavailable")));FAILURE_RESPONSES.incrementAndGet();return;}
                // 按 (attempt!=2) 条件决定是否处理当前请求或退出等待。
                // 更新实际重试模型请求的到达时刻，供当前场景后续步骤读取。
                // 释放对应信号闩，让等待线程继续处理。
                // 等待独立工作进程到达故障注入点。
                // 更新上游重试请求已释放的标记，供当前场景后续步骤读取。
                if(attempt!=2)throw new java.io.IOException("Unexpected extra worker attempt");active.retryRequestMillis=System.currentTimeMillis();active.retryEntered.countDown();awaitGate(active.retryRelease);active.retryReleased=true;
            }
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
    // 等待独立工作进程到达故障注入点。
    // 参数 gate：同步并发起点的信号闩。
    // 按 (!gate.await(15,TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
    // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
    // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
    static void awaitGate(CountDownLatch gate)throws java.io.IOException{try{if(!gate.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic retry gate timed out");}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic retry gate interrupted",ex);}}
    // 向本地合成模型请求写出受控响应。
    // 参数 e：本地服务请求上下文；status：预期状态或记录的业务状态；body：业务请求体或待解析响应正文。
    // 将合成上游响应编码为 JSON 字节。
    // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
    // 写出本地合成服务的 HTTP 状态和响应长度。
    // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
    static void reply(com.sun.net.httpserver.HttpExchange e,int status,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);}
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 e：本地服务请求上下文；body：业务请求体或待解析响应正文。
    // 将合成上游响应编码为 JSON 字节。
    // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
    // 写出本地合成服务的 HTTP 状态和响应长度。
    // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
    static void send(com.sun.net.httpserver.HttpExchange e,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}
}
