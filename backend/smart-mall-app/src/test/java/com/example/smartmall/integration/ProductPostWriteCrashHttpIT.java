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
        // 关闭商品增量工作线程；延后自动轮询，避免与手动故障交错争抢任务。
        "smart-mall.search.product-worker.enabled=false","smart-mall.search.product-worker.initial-delay-ms=0",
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
        "smart-mall.deployment.elasticsearch-index-prefix=product-postwrite-http-it",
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
// 验证索引已写入后工作进程崩溃的恢复的集成行为。
class ProductPostWriteCrashHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 保存 测试浏览器来源、测试登录口令，供本类场景共享。
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-product-postwrite",SECRET="synthetic-product-postwrite-secret",BUCKET="synthetic-product-postwrite";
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
    // 创建线程安全调用计数器。
    static final AtomicInteger WORKER_REQUESTS=new AtomicInteger();
    // 创建并发信号闩以固定测试交错顺序。
    static final CountDownLatch FIRST_ENTERED=new CountDownLatch(1),FIRST_RELEASE=new CountDownLatch(1),SECOND_ENTERED=new CountDownLatch(1),SECOND_RELEASE=new CountDownLatch(1);
    // 保存 模型第二次请求到达的时间记录，供本类场景共享。
    static volatile long secondArrivalMillis;
    // 创建场景所需线程池，支持受控并发或心跳调度。
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("product_postwrite_crash_it").withUsername("test").withPassword("synthetic-test");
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
    // 提供共享场景所需的合成配置及隔离的基础设施地址。
    static Map<String,String> configuration(){
        // 创建保留插入顺序的验收事实映射。
        var values=new LinkedHashMap<String,String>();
        // 逐个处理 ProductPostWriteCrashHttpIT.class.getAnnotation(SpringBootTest.class).properties()){int i=entr…，验证每条记录或等待每个并发结果。
        // 记录当前业务事实。
        for(String entry:ProductPostWriteCrashHttpIT.class.getAnnotation(SpringBootTest.class).properties()){int i=entry.indexOf('=');values.put(entry.substring(0,i),entry.substring(i+1));}
        // 记录当前业务事实。
        values.put("spring.datasource.url",MYSQL.getJdbcUrl());values.put("spring.datasource.username",MYSQL.getUsername());values.put("spring.datasource.password",MYSQL.getPassword());
        // 记录当前业务事实。
        values.put("spring.data.redis.host",REDIS.getHost());values.put("spring.data.redis.port",String.valueOf(REDIS.getMappedPort(6379)));values.put("spring.data.redis.password","");
        // 记录当前业务事实。
        values.put("spring.elasticsearch.uris","http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 记录当前业务事实。
        values.put("smart-mall.infrastructure.minio.endpoint","http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));values.put("smart-mall.infrastructure.minio.access-key",ACCESS);values.put("smart-mall.infrastructure.minio.secret-key",SECRET);values.put("smart-mall.infrastructure.minio.bucket",BUCKET);
        // 记录当前业务事实。
        values.put("smart-mall.embedding.base-url","http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");values.put("smart-mall.chat.base-url","http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 记录当前业务事实。
        // 返回values，供场景后续操作或断言复用。
        values.put("smart-mall.security.secrets.jwt-private-key",JwtTestKeys.privateKey());values.put("smart-mall.security.secrets.jwt-public-key",JwtTestKeys.publicKey());return values;
    }
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){configuration().forEach((k,v)->r.add(k,()->v));}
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
    // 创建可追加的场景结果集合。
    // 保存 独立工作进程使用的任务临时目录，供后续测试步骤使用。
    final List<Process> children=new ArrayList<>();Path fixtureDirectory;
    // 停止测试启动的独立工作进程，防止后台继续处理夹具。
    // 释放对应信号闩，让等待线程继续处理。
    // 逐个处理 children)if(child.isAlive()){child.destroy()，验证每条记录或等待每个并发结果。
    // 按 (!child.waitFor(10,TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
    // 断言 child.waitFor(10,TimeUnit.SECONDS)为真。
    @AfterEach void stopChildren()throws Exception{FIRST_RELEASE.countDown();SECOND_RELEASE.countDown();for(Process child:children)if(child.isAlive()){child.destroy();if(!child.waitFor(10,TimeUnit.SECONDS)){child.destroyForcibly();assertThat(child.waitFor(10,TimeUnit.SECONDS)).isTrue();}}}
    // 释放测试创建的连接、传输层或线程资源。
    // 释放对应信号闩，让等待线程继续处理。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void close(){FIRST_RELEASE.countDown();SECOND_RELEASE.countDown();MODEL.stop(0);THREADS.shutdownNow();}
    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Guest(String id,String cookie) { }
    // 保存 上一轮导购返回的结构化结果，供后续测试步骤使用。
    Map<String,Object> lastTurn;

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(240)
    // 让进程在 ES 写入后、SQL 确认前退出，验证租约到期后重放同一文档并完成确认。
    void postWriteProcessDeathReplaysSameDocumentAndCommitsSqlAfterLeaseExpiry()throws Exception{
        // 断言 context.getBeansOfType(ProductOutboxJobScheduler.class)的数量为 1。
        // 断言 context.getBeansOfType(ProductOutboxJobScheduler.class)为空集合或空值。
        // 断言 context.getBeansOfType(KnowledgeIndexJobScheduler.class)的数量为 1。
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).isEmpty();assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).hasSize(1);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 通过实际业务入口建立后续购物或索引场景的基础资源。
        // 建立当前场景专用存储桶。
        // 设置测试索引读别名的目标代际。
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        // 场景 create-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","POSTWRITE-CRASH-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        // 场景 upload-main-image：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        // 场景 bind-main-image：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        // 场景 create-sku：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String sku=json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","POSTWRITE-CRASH-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        // 场景 submit-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        // 启动隔离的商品工作进程，利用进程故障验证真实租约接管行为。
        Process first=startWorker(1);await("child-review-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        // 通过实际会话接口创建游客会话，保存会话标识和 Set-Cookie 凭证。
        // 通过导购接口确认用户偏好，推进真实导购状态机。
        // 保存 商品封面内容路径，供后续测试步骤使用。
        var guest=guest();confirmPreferences(guest);String cover="/api/v1/files/"+file+"/content";
        // 场景 publish-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);
        // 断言 FIRST_ENTERED.await(10,TimeUnit.SECONDS)为真。
        // 断言 first.isAlive()为真。
        assertThat(FIRST_ENTERED.await(10,TimeUnit.SECONDS)).isTrue();assertThat(first.isAlive()).isTrue();
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        long event=jdbc.queryForObject("SELECT id FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",Long.class,product),job=jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product);
        // 选取故障前的租约所有者作为断言对象，后续检查其值、状态或可见性。
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        // 选取故障前的租约令牌作为断言对象，后续检查其值、状态或可见性。
        String originalOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE id=?",String.class,event),originalToken=jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE id=?",String.class,event);assertThat(originalOwner).startsWith("product-");assertThat(originalToken).isNotBlank();
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        var firstHeartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event);
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        await("child-product-heartbeat-renewed",()->jdbc.queryForObject("SELECT heartbeat_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event).isAfter(firstHeartbeat));
        // 保存 beforeDocument，供后续测试步骤使用。
        co.elastic.clients.elasticsearch.core.GetResponse<Map> beforeDocument;
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try(var rowLock=jdbc.getDataSource().getConnection()){
            // 关闭自动提交以持有显式事务或行锁，固定并发故障窗口。
            rowLock.setAutoCommit(false);
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try{
                // 限定本次外部资源的使用范围，退出时自动关闭资源。
                try(var statement=rowLock.prepareStatement("SELECT version,search_version FROM mall_product WHERE id=? FOR UPDATE")){
                    // 断言 rows.next()等于 4。
                    // 绑定本次调用的参数：statement.setLong(1,Long.parseLong(product；所属方、记录范围和预期值由当前场景明确给定。
                    // 断言 rows.next()为真。
                    // 断言 rows.getInt("version")等于 4。
                    // 断言 rows.getInt("search_version")等于 3。
                    statement.setLong(1,Long.parseLong(product));try(var rows=statement.executeQuery()){assertThat(rows.next()).isTrue();assertThat(rows.getInt("version")).isEqualTo(4);assertThat(rows.getInt("search_version")).isEqualTo(3);}
                }
                // 释放对应信号闩，让等待线程继续处理。
                // 在指定超时内等待并发屏障或业务条件成立。
                FIRST_RELEASE.countDown();await("es-written-and-search-visible-with-sql-ack-blocked",()->esWrittenAndVisible(product));
                // 按命名空间与代际计算测试物理索引名。
                beforeDocument=es.get(r->r.index(productIndexes.configuredContract().physicalIndexName()).id(product),Map.class);
                // 断言 beforeDocument.seqNo()等于 5L。
                // 断言 beforeDocument.seqNo()非空。
                // 断言 beforeDocument.primaryTerm()非空。
                // 断言 beforeDocument.version()等于 5L。
                // 断言 版本 字段值等于 4L。
                assertThat(beforeDocument.seqNo()).isNotNull();assertThat(beforeDocument.primaryTerm()).isNotNull();assertThat(beforeDocument.version()).isEqualTo(5L);assertThat(((Number)beforeDocument.source().get("version")).longValue()).isEqualTo(4L);
                // 断言 商品的 search_version 查询值等于 3。
                assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
                // 断言 first.isAlive()为真。
                // 断言已故障的任务在租约到期前不能被接管。
                assertUnclaimed(event,job,originalOwner,originalToken);assertThat(first.isAlive()).isTrue();
                // 断言 first.waitFor(10,TimeUnit.SECONDS)为真。
                // 绑定本次调用的参数：first.destroyForcibly(；所属方、记录范围和预期值由当前场景明确给定。
                // 断言 first.isAlive()为假。
                first.destroyForcibly();assertThat(first.waitFor(10,TimeUnit.SECONDS)).isTrue();assertThat(first.isAlive()).isFalse();
                // 将本次观察结果加入集合。
                work.add(Map.of("stage","actual-post-es-pre-sql-death","esSearchVisible",true,"businessVersion",4,"externalVersion",5,"sqlSearchVersion",3,"catalogRowLockHeld",true,"processExited",true));
            // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
            }finally{rowLock.rollback();}
        }
        // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
        var lastHeartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event);var oldExpiry=jdbc.queryForObject("SELECT lease_until FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event);
        // 断言 Duration.between(lastHeartbeat,oldExpiry).toMillis()等于 60000。
        // 断言 索引任务的 lease_until 查询值等于 oldExpiry。
        assertThat(Duration.between(lastHeartbeat,oldExpiry).toMillis()).isEqualTo(60000);assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isEqualTo(oldExpiry);
        // 断言 下一次重试允许开始的时间大于 System.currentTimeMillis()。
        // 保存 下一次重试允许开始的时间，供后续测试步骤使用。
        // 断言已故障的任务在租约到期前不能被接管。
        long dueMillis=oldExpiry.toInstant(ZoneOffset.UTC).toEpochMilli();assertThat(dueMillis).isGreaterThan(System.currentTimeMillis());assertUnclaimed(event,job,originalOwner,originalToken);
        // 断言 商品的 search_version 查询值等于 3。
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
        // 断言 索引任务的 finished_at 查询值为空。
        // 断言已故障的任务在租约到期前不能被接管。
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();assertUnclaimed(event,job,originalOwner,originalToken);
        // 核对导购返回的候选商品与版本。
        assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 断言 json("postwrite-unconfirmed-product-query","GET","/admin/products/"+product,operator,null,null,200)中的 esVersion等于 3。
        assertThat(json("postwrite-unconfirmed-product-query","GET","/admin/products/"+product,operator,null,null,200).path("esVersion").asInt()).isEqualTo(3);
        // 断言 restarted.pid()不等于 first.pid()。
        // 启动隔离的商品工作进程，利用进程故障验证真实租约接管行为。
        // 断言 System.currentTimeMillis()小于 dueMillis。
        Process restarted=startWorker(2);assertThat(restarted.pid()).isNotEqualTo(first.pid());assertThat(System.currentTimeMillis()).as("Restart ready before old lease expires").isLessThan(dueMillis);
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        // 保存 已经完成的状态轮询次数，供后续测试步骤使用。
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(80);int checks=0;
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
            // 累计本次成功的并发尝试数量，供唯一准入断言使用。
            // 短暂让出执行时间，避免状态轮询持续占用 CPU。
            while(SECOND_ENTERED.getCount()>0&&System.nanoTime()<deadline){if(System.currentTimeMillis()+250<dueMillis){assertUnclaimed(event,job,originalOwner,originalToken);checks++;}Thread.sleep(100);}
            // 断言 SECOND_ENTERED.getCount()为零。
            // 断言 已经完成的状态轮询次数大于零。
            // 选取模型第二次请求到达的时间记录作为断言对象，后续检查其值、状态或可见性。
            assertThat(SECOND_ENTERED.getCount()).isZero();assertThat(checks).isPositive();assertThat(secondArrivalMillis).isGreaterThanOrEqualTo(dueMillis);
            // 断言 Outbox 事件的 id 查询值等于 event。
            // 断言 索引任务的 id 查询值等于 job。
            assertThat(jdbc.queryForObject("SELECT id FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",Long.class,product)).isEqualTo(event);assertThat(jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product)).isEqualTo(job);
            // 断言 会话或媒体所属方不等于 originalOwner。
            // 读取Outbox 事件的实际数据库事实，作为接口返回值之外的核对依据。
            // 断言 身份访问令牌不等于 originalToken。
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE id=?",String.class,event),token=jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE id=?",String.class,event);assertThat(owner).startsWith("product-").isNotEqualTo(originalOwner);assertThat(token).isNotBlank().isNotEqualTo(originalToken);
            // 断言 索引任务的 lease_owner 查询值等于 owner。
            // 断言 Outbox 事件的 retry_count 查询值等于 1。
            // 断言 索引任务的 retry_count 查询值等于 1。
            assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo(owner);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id=?",Integer.class,event)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
            // 断言 商品的 search_version 查询值等于 3。
            assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
            // 将本次观察结果加入集合。
            work.add(Map.of("stage","postwrite-process-reclaimed","forcedProcessDeath",true,"differentProcess",true,"sameEventAndJob",true,"newOwnerAndToken",true,"leaseSeconds",60,"beforeExpiryChecks",checks,"requestAfterStoredExpiry",true,"retryCount",1));
        // 无论断言是否成功，都释放阻塞线程。
        }finally{SECOND_RELEASE.countDown();}
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        await("restarted-product-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==4);
        // 断言 Outbox 事件的 status 查询值等于 "PUBLISHED"。
        // 断言 索引任务的 status 查询值等于 "SUCCEEDED"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id=?",String.class,event)).isEqualTo("PUBLISHED");assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("SUCCEEDED");
        // 断言 Outbox 事件的 lease_token 查询值为空。
        // 断言 索引任务的 lease_owner 查询值为空。
        assertThat(jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE id=?",String.class,event)).isNull();assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();
        // 断言 projection.found()等于 5L。
        // 按命名空间与代际计算测试物理索引名。
        // 断言 projection.found()为真。
        // 断言 projection.version()等于 5L。
        // 断言 版本 字段值等于 4L。
        // 断言 状态 字段值等于 "ON_SALE"。
        var projection=es.get(r->r.index(productIndexes.configuredContract().physicalIndexName()).id(product),Map.class);assertThat(projection.found()).isTrue();assertThat(projection.version()).isEqualTo(5L);assertThat(((Number)projection.source().get("version")).longValue()).isEqualTo(4L);assertThat(projection.source().get("status")).isEqualTo("ON_SALE");
        // 断言 projection.seqNo()等于 beforeDocument.seqNo()。
        // 断言 projection.primaryTerm()等于 beforeDocument.primaryTerm()。
        // 断言 projection.source()等于 beforeDocument.source()。
        assertThat(projection.seqNo()).isEqualTo(beforeDocument.seqNo());assertThat(projection.primaryTerm()).isEqualTo(beforeDocument.primaryTerm());assertThat(projection.source()).isEqualTo(beforeDocument.source());
        // 将本次观察结果加入集合。
        work.add(Map.of("stage","same-document-replay-confirmed","externalVersionUnchanged",true,"sequenceAndTermUnchanged",true,"sourceUnchanged",true,"sqlSearchVersion",4,"sameEventAndJobCompleted",true));
        // 核对导购返回的候选商品与版本。
        assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 场景 create-product-knowledge：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","POSTWRITE_CRASH_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        // 计算当前配置项对应的接口路径。
        var reception=upload("upload-real-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);String version=reception.path("versionId").asText(),knowledgeJob=reception.path("jobId").asText();
        // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
        // 场景 publish-product-knowledge：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        await("knowledge-completed-after-replay",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));action("publish-product-knowledge",version,"publish",0,operator,200);
        // 断言 published中的 guideRound等于 3。
        // 发送一轮导购对话并读取结构化结果。
        // 获取导购方案快照。
        // 核对导购返回的候选商品与版本。
        var response=turn(guest);var published=plan(response);assertCandidate(published,product,sku,cover,true);assertThat(published.path("guideRound").asInt()).isEqualTo(3);
        // 断言 rawTurn(guest,lastTurn,200)的响应内容等于 response.body()。
        // 保存 操作前已使用的向量预算、操作前已使用的聊天预算，供后续测试步骤使用。
        int beforeEmbedding=EMBEDDINGS.get(),beforeChat=CHATS.get();assertThat(rawTurn(guest,lastTurn,200).body()).isEqualTo(response.body());
        // 断言 history.get(5)中的 guidePlan等于 published。
        // 场景 restarted-product-history：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 EMBEDDINGS.get()等于 beforeEmbedding。
        // 断言 CHATS.get()等于 beforeChat。
        var history=json("restarted-product-history","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(history.get(5).path("guidePlan")).isEqualTo(published);assertThat(EMBEDDINGS.get()).isEqualTo(beforeEmbedding);assertThat(CHATS.get()).isEqualTo(beforeChat);
        // 读取商品的实际数据库事实，作为接口返回值之外的核对依据。
        // 场景 off-sale-after-restart：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 核对当前导购轮次没有不应出现的候选。
        json("off-sale-after-restart","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",4),200);await("restart-worker-off-sale-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==5);noCandidates(plan(turn(guest)));
        // 断言 oldHistory.get(5)中的 guidePlan等于 published。
        // 场景 old-plan-retained-after-off-sale：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var oldHistory=json("old-plan-retained-after-off-sale","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(oldHistory.get(5).path("guidePlan")).isEqualTo(published);
        // 断言 Outbox 事件记录数等于 3。
        // 断言 索引任务记录数等于 4。
        // 断言 索引任务的 SUM(retry_count) 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE status='PUBLISHED'",Integer.class)).isEqualTo(3);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isEqualTo(4);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(4);assertThat(jdbc.queryForObject("SELECT SUM(retry_count) FROM ops_index_job",Integer.class)).isEqualTo(1);
        // 断言 WORKER_REQUESTS.get()等于 2。
        // 断言 消息引用记录数等于 1。
        // 断言 已使用的向量调用预算等于 EMBEDDINGS.get()。
        // 断言 已使用的聊天调用预算等于 CHATS.get()。
        // 断言 MODEL_REQUESTS_VALID.get()为真。
        // 断言 restarted.isAlive()为真。
        assertThat(WORKER_REQUESTS.get()).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();assertThat(restarted.isAlive()).isTrue();
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        Path output=Path.of("target/gates/product-postwrite-crash-http.json");Files.createDirectories(output.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                // 设置业务事实、workerProcessesStarted、forcedWorkerDeaths、workerEmbeddingRequests、jobRetries等结构化参数或证据字段。
                "facts",Map.of("workerProcessesStarted",2,"forcedWorkerDeaths",1,"workerEmbeddingRequests",2,"jobRetries",1,"publishedProductEvents",3,"succeededIndexJobs",4,"persistedCitations",1,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0),
                // 设置验证范围等结构化参数或证据字段。
                "scope","Actual product JVM death after ES write/search visibility but before SQL acknowledgement; unchanged 60s lease, same document replay and atomic SQL confirmation",
                // 设置验证边界等结构化参数或证据字段。
                "limitations","One post-ES/pre-SQL crash with fixture row lock, sequential JVMs and API host alive, 1s scan/heartbeat/local models; not concurrent instances, arbitrary late writes, repeated crashes, full API failover or capacity SLA"));
    }
    // 核对 ES 已写入且搜索可见，定位 SQL 确认之前的崩溃窗口。
    // 参数 product：目标商品公开标识。
    boolean esWrittenAndVisible(String product){
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 通过公开搜索接口查询，验证发布后的商品可见性。
            var result=es.search(r->r.index(productIndexes.configuredContract().physicalIndexName()).size(1).query(q->q.term(t->t.field("status").value("ON_SALE"))),Map.class);
            // 按 (result.hits() 条件决定是否处理当前请求或退出等待。
            if(result.hits().hits().size()!=1)return false;
            // 从业务返回数据中提取标识。
            // 保存 hit，供后续测试步骤使用。
            // 返回版本 字段值，供场景后续操作或断言复用。
            var hit=result.hits().hits().getFirst();return product.equals(hit.id())&&hit.source()!=null&&((Number)hit.source().get("version")).longValue()==4;
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        }catch(java.io.IOException e){return false;}
    }
    // 断言已故障的任务在租约到期前不能被接管。
    // 参数 event：本场景传入的 long 类型参数；job：索引任务标识或任务记录；owner：会话所属用户或游客凭证摘要；token：当前身份的 Bearer 令牌，空值表示匿名。
    void assertUnclaimed(long event,long job,String owner,String token){
        // 断言 Outbox 事件的 status,lease_owner,lease_token,retry_count 查询值含有键值 "status","PROCESSING"。
        assertThat(jdbc.queryForMap("SELECT status,lease_owner,lease_token,retry_count FROM ops_outbox_event WHERE id=?",event)).containsEntry("status","PROCESSING").containsEntry("lease_owner",owner).containsEntry("lease_token",token).containsEntry("retry_count",0);
        // 断言 索引任务的 status,lease_owner,retry_count 查询值含有键值 "status","RUNNING"。
        assertThat(jdbc.queryForMap("SELECT status,lease_owner,retry_count FROM ops_index_job WHERE id=?",job)).containsEntry("status","RUNNING").containsEntry("lease_owner",owner).containsEntry("retry_count",0);
    }
    // 核对尚未确认或不可见的商品不会进入导购候选。
    // 参数 plan：当前导购方案快照。
    // 断言 当前导购方案快照中的 candidateCount为零。
    // 断言 当前导购方案快照中的 products为零。
    void noCandidates(JsonNode plan){assertThat(plan.path("candidateCount").asInt()).isZero();assertThat(plan.path("products").size()).isZero();}
    // 启动隔离的商品工作进程，利用进程故障验证真实租约接管行为。
    // 参数 number：夹具或工作进程序号。
    Process startWorker(int number)throws Exception{
        // 按 (fixtureDirectory==null) 条件决定是否处理当前请求或退出等待。
        // 确定当前场景的验收证据或合成资源文件路径。
        if(fixtureDirectory==null){Files.createDirectories(Path.of("target/gates"));fixtureDirectory=Files.createTempDirectory(Path.of("target/gates"),"product-postwrite-crash-").toAbsolutePath();}
        // 创建本次验收证据的父目录，供结果写出。
        // 解析接口返回的超媒体链接或相对路径。
        // 按 (!Files.exists(helper) 条件决定是否处理当前请求或退出等待。
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        // 绑定本次调用的参数：Files.copy(input,helper；所属方、记录范围和预期值由当前场景明确给定。
        Path helper=fixtureDirectory.resolve("classes/processfixture/ProductWorkerProcess.class");if(!Files.exists(helper)){Files.createDirectories(helper.getParent());try(var input=getClass().getClassLoader().getResourceAsStream("processfixture/ProductWorkerProcess.class")){if(input==null)throw new IllegalStateException("Missing worker launcher class");Files.copy(input,helper);}}
        // 提供共享场景所需的合成配置及隔离的基础设施地址。
        // 记录当前业务事实。
        var values=configuration();values.put("server.port","0");values.put("smart-mall.knowledge.index-worker.enabled","false");values.put("smart-mall.search.product-worker.enabled","true");
        // 构造 Properties 的测试配置，固定功能开关、批量和超时等行为。
        // 补充本场景统计、资源标识与结果事实。
        // 解析接口返回的超媒体链接或相对路径。
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        var settings=new Properties();settings.putAll(values);Path config=fixtureDirectory.resolve("worker-"+number+".properties");try(var output=Files.newOutputStream(config,StandardOpenOption.CREATE_NEW)){settings.store(output,"Only synthetic isolated fixture values; never archive as evidence");}
        // 创建可追加的场景结果集合。
        // 保存 原始响应或请求文本，供后续测试步骤使用。
        // 将本次观察结果加入集合。
        String raw=System.getProperty("surefire.test.class.path",System.getProperty("java.class.path"));var entries=new ArrayList<String>();entries.add(helper.getParent().getParent().toString());
        // 逐个处理 raw.split(java.io.File.pathSeparator)){Path path=Path.of(entry).toAbsolutePath().normalize();i…，验证每条记录或等待每个并发结果。
        // 逐个处理 raw.split(java.io.File.pathSeparator)){Path path=Path.of(entry).toAbsolutePath().normalize()，验证每条记录或等待每个并发结果。
        // 按 (!path.endsWith("test-classes") 条件决定是否处理当前请求或退出等待。
        for(String entry:raw.split(java.io.File.pathSeparator)){Path path=Path.of(entry).toAbsolutePath().normalize();if(!path.endsWith("test-classes"))entries.add(path.toString());}
        // 选取助手入口开关配置服务作为断言对象，后续检查其值、状态或可见性。
        // 解析接口返回的超媒体链接或相对路径。
        assertThat(entries).noneMatch(e->e.endsWith("/target/test-classes"));Path log=fixtureDirectory.resolve("worker-"+number+".log");
        // 创建本次验收证据的父目录，供结果写出。
        // 解析接口返回的超媒体链接或相对路径。
        Path childTemp=fixtureDirectory.resolve("tmp");Files.createDirectories(childTemp);
        // 构造独立 JVM 工作进程的启动参数，用真实进程退出验证租约恢复。
        var builder=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin/java").toString(),"-Xmx384m","-Duser.home="+fixtureDirectory,"-Djava.io.tmpdir="+childTemp,"-cp",String.join(java.io.File.pathSeparator,entries),"processfixture.ProductWorkerProcess",config.toUri().toString());
        // 断言 child.pid()不等于 ProcessHandle.current(。
        // 重置当前测试收集的状态或证据。
        // 绑定本次调用的参数：builder.directory(fixtureDirectory.toFile(；所属方、记录范围和预期值由当前场景明确给定。
        // 绑定本次调用的参数：builder.redirectErrorStream(true；所属方、记录范围和预期值由当前场景明确给定。
        // 绑定本次调用的参数：builder.redirectOutput(log.toFile(；所属方、记录范围和预期值由当前场景明确给定。
        // 启动本地合成服务或独立测试工作进程。
        // 将本次观察结果加入集合。
        builder.environment().clear();builder.directory(fixtureDirectory.toFile());builder.redirectErrorStream(true);builder.redirectOutput(log.toFile());Process child=builder.start();children.add(child);assertThat(child.pid()).isNotEqualTo(ProcessHandle.current().pid());
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
        // 按 (Files.exists(log) 条件决定是否处理当前请求或退出等待。
        // 返回child，供场景后续操作或断言复用。
        // 短暂让出执行时间，避免状态轮询持续占用 CPU。
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);while(System.nanoTime()<deadline){if(!child.isAlive())throw new AssertionError("Synthetic worker exited before readiness; inspect its local fixture log");if(Files.exists(log)&&Files.readString(log).contains("SYNTHETIC_PRODUCT_WORKER_READY")){work.add(Map.of("stage","worker-ready","instance",number,"environmentCleared",true,"productionClasspathOnly",true));return child;}Thread.sleep(100);}
        // 当前测试前置条件或等待结果不成立，直接报告断言失败。
        throw new AssertionError("Synthetic worker readiness deadline exceeded");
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
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting process state: "+phase);}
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
            // 保存 实际工作执行器或租约所有者名称，供后续测试步骤使用。
            // 逐个处理 HTTP 请求中的 input，验证每条记录或等待每个并发结果。
            boolean worker=false;for(var input:request.path("input"))if(input.asText().contains(PRODUCT_MARKER))worker=true;
            // 按 (worker) 条件决定是否处理当前请求或退出等待。
            // 按 (n==1) 条件决定是否处理当前请求或退出等待。
            // 等待独立工作进程到达故障注入点。
            // 处理前一条件不成立的请求体、状态或故障路径。
            // 释放对应信号闩，让等待线程继续处理。
            if(worker){int n=WORKER_REQUESTS.incrementAndGet();if(n==1){FIRST_ENTERED.countDown();awaitGate(FIRST_RELEASE);}else if(n==2){secondArrivalMillis=System.currentTimeMillis();SECOND_ENTERED.countDown();awaitGate(SECOND_RELEASE);}else throw new java.io.IOException("Unexpected extra worker request");}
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
