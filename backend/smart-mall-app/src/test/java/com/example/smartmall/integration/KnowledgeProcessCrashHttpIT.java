package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入知识管理的领域或应用类型，供本集成场景使用。
import com.example.smartmall.knowledge.application.*;
// 引入搜索索引的领域或应用类型，供本集成场景使用。
import com.example.smartmall.search.application.*;
// 引入搜索索引的领域或应用类型，供本集成场景使用。
import com.example.smartmall.search.infrastructure.*;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 核对真实 ES 文档、别名及索引结果。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.atomic.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 等待容器提供可用接口后再启动测试。
import org.testcontainers.containers.wait.strategy.Wait;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Only identities/reference category/prompts are seeded; product/media/SKU/knowledge/chunks/citations use production flows. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.knowledge.index-worker.initial-delay-ms=0",
        "smart-mall.knowledge.index-worker.scan-interval-ms=1000","smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000","smart-mall.knowledge.index-worker.max-run-time=30s",
        "smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initial-delay-ms=0",
        "smart-mall.search.product-worker.scan-interval-ms=1000","smart-mall.search.product-worker.heartbeat-interval-ms=1000","smart-mall.search.product-worker.max-run-time=30s","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.connect-timeout=2s","smart-mall.infrastructure.minio.read-timeout=3s","smart-mall.infrastructure.minio.write-timeout=3s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=knowledge-crash-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试终止真实知识工作进程，验证旧租约到期前不能抢占，重启后恢复索引并发布知识。
class KnowledgeProcessCrashHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义ORIGIN场景常量，为后续业务输入与断言提供稳定基准。
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    // 定义访问场景常量，为后续业务输入与断言提供稳定基准。
    static final String ACCESS="synthetic-knowledge-crash",SECRET="synthetic-knowledge-crash-secret",BUCKET="synthetic-knowledge-crash";
    // 定义商品MARKER场景常量，为后续业务输入与断言提供稳定基准。
    static final String PRODUCT_MARKER="ProductRetryPayloadXYZ",KNOWLEDGE_MARKER="KnowledgeRetryPayloadXYZ",UPSTREAM_MARKER="SYNTHETIC_PROVIDER_FAILURE_DO_NOT_PERSIST";
    // 定义槽位提示词场景常量，为后续业务输入与断言提供稳定基准。
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    // 定义消息场景常量，为后续业务输入与断言提供稳定基准。
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    // 定义内容场景常量，为后续业务输入与断言提供稳定基准。
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。"+KNOWLEDGE_MARKER;
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger WORKER_REQUESTS=new AtomicInteger();
    // 建立同步信号，控制并发请求在目标业务边界进入和释放。
    static final CountDownLatch FIRST_ENTERED=new CountDownLatch(1),FIRST_RELEASE=new CountDownLatch(1),SECOND_ENTERED=new CountDownLatch(1),SECOND_RELEASE=new CountDownLatch(1);
    // 保存第二次请求结果ArrivalMillis，供后续步骤读取、传递或核对本次业务结果。
    static volatile long secondArrivalMillis;
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("knowledge_process_crash_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    // 启动隔离的对象存储容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z").withImagePullPolicy(n->false)
            .withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 启动隔离的搜索服务容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false)
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 组合工作进程所需的合成配置，连接本测试容器和模拟服务商。
    static Map<String,String> configuration(){
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        var values=new LinkedHashMap<String,String>();
        // 调用场景业务接口并保存结果供后续验证。
        for(String entry:KnowledgeProcessCrashHttpIT.class.getAnnotation(SpringBootTest.class).properties()){int i=entry.indexOf('=');values.put(entry.substring(0,i),entry.substring(i+1));}
        // 调用场景业务接口并保存结果供后续验证。
        values.put("spring.datasource.url",MYSQL.getJdbcUrl());values.put("spring.datasource.username",MYSQL.getUsername());values.put("spring.datasource.password",MYSQL.getPassword());
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        values.put("spring.data.redis.host",REDIS.getHost());values.put("spring.data.redis.port",String.valueOf(REDIS.getMappedPort(6379)));values.put("spring.data.redis.password","");
        // 调用场景业务接口并保存结果供后续验证。
        values.put("spring.elasticsearch.uris","http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 调用场景业务接口并保存结果供后续验证。
        values.put("smart-mall.infrastructure.minio.endpoint","http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));values.put("smart-mall.infrastructure.minio.access-key",ACCESS);values.put("smart-mall.infrastructure.minio.secret-key",SECRET);values.put("smart-mall.infrastructure.minio.bucket",BUCKET);
        // 调用/v1 接口并保存结果供后续验证。
        values.put("smart-mall.embedding.base-url","http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");values.put("smart-mall.chat.base-url","http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 调用场景业务接口并保存结果供后续验证。
        values.put("smart-mall.security.secrets.jwt-private-key",JwtTestKeys.privateKey());values.put("smart-mall.security.secrets.jwt-public-key",JwtTestKeys.publicKey());return values;
    }
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){configuration().forEach((k,v)->r.add(k,()->v));}
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@Autowired io.minio.MinioClient minio;
    // 注入 productIndexes 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ProductSearchIndexProvisioner productIndexes;
    // 注入 productProperties 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ProductOutboxWorkerProperties productProperties;@Autowired KnowledgeIndexWorkerProperties knowledgeProperties;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.context.ApplicationContext context;
    // 注入 knowledgeIndexes 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    // 注入 es 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ElasticsearchClient es;@Autowired ModelCallBudgetStatusPort budget;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();final List<Map<String,Object>> requests=new ArrayList<>(),work=new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Process> children=new ArrayList<>();Path fixtureDirectory;
    // 终止本测试启动的工作子进程并释放同步信号。
    @AfterEach void stopChildren()throws Exception{FIRST_RELEASE.countDown();SECOND_RELEASE.countDown();for(Process child:children)if(child.isAlive()){child.destroy();if(!child.waitFor(10,TimeUnit.SECONDS)){child.destroyForcibly();assertThat(child.waitFor(10,TimeUnit.SECONDS)).isTrue();}}}
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    @AfterAll static void close(){FIRST_RELEASE.countDown();SECOND_RELEASE.countDown();MODEL.stop(0);THREADS.shutdownNow();}
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    record Guest(String id,String cookie) { }
    // 保存上次观测结果轮次，供后续步骤读取、传递或核对本次业务结果。
    Map<String,Object> lastTurn;

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(240)
    // 终止真实知识工作进程，验证旧租约到期前不能抢占，重启后恢复索引并发布知识。
    void realWorkerDeathKeepsLeaseUntilExpiryThenRestartRecoversAndPublishes()throws Exception{
        // 断言应用上下文为空，确认无匹配数据或不应暴露业务结果。
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();
        // 核对应用上下文的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        // 调用/admin/products 接口并保存结果供后续验证，预期 201（成功创建记录）。
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","CRASH-GUIDE-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        // 保存文件元数据，供后续步骤读取、传递或核对本次业务结果。
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 201（成功创建记录）。
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 201（成功创建记录）。
        String sku=json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","CRASH-GUIDE-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        // 查询商品的实际数据，供接口结果或业务状态断言使用。
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);await("review-auto-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        // 查询商品的实际数据，供接口结果或业务状态断言使用。
        json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);await("product-auto-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==4);
        // 保存cover，供后续步骤读取、传递或核对本次业务结果。
        String cover="/api/v1/files/"+file+"/content";var guest=guest();confirmPreferences(guest);assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 调用/admin/knowledge/sources 接口并保存结果供后续验证，预期 201（成功创建记录）。
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","CRASH_GUIDE_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        // 保存首次请求结果，供后续步骤读取、传递或核对本次业务结果。
        Process first=startWorker(1);
        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
        var reception=upload("upload-real-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);String version=reception.path("versionId").asText(),job=reception.path("jobId").asText();
        // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
        assertThat(FIRST_ENTERED.await(10,TimeUnit.SECONDS)).isTrue();assertThat(first.isAlive()).isTrue();
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        String originalOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job);assertThat(originalOwner).startsWith("knowledge-");
        // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
        var firstHeartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
        await("child-heartbeat-renewed",()->jdbc.queryForObject("SELECT heartbeat_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job).isAfter(firstHeartbeat));
        // 断言数据库事实：读取索引任务的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("RUNNING");assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isZero();
        // 强制终止本测试创建的工作子进程，模拟进程崩溃而不是普通业务异常。
        first.destroyForcibly();assertThat(first.waitFor(10,TimeUnit.SECONDS)).isTrue();assertThat(first.isAlive()).isFalse();FIRST_RELEASE.countDown();
        // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
        var lastHeartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);var oldExpiry=jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        // 核对Duration与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(Duration.between(lastHeartbeat,oldExpiry).toMillis()).isEqualTo(60000);long dueMillis=oldExpiry.toInstant(ZoneOffset.UTC).toEpochMilli();assertThat(dueMillis).isGreaterThan(System.currentTimeMillis());
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo(originalOwner);
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        action("crashed-job-not-publishable",version,"publish",0,operator,409);assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 核对restarted的数量、字段或状态约束，验证当前场景的业务结果。
        Process restarted=startWorker(2);assertThat(restarted.pid()).isNotEqualTo(first.pid());assertThat(System.currentTimeMillis()).as("Restart must become ready before old lease expires").isLessThan(dueMillis);
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(80);int beforeExpiryChecks=0;
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 在截止时间内重复检查异步结果或依赖恢复，超时后由断言明确失败。
            while(SECOND_ENTERED.getCount()>0 && System.nanoTime()<deadline){
                // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
                if(System.currentTimeMillis()+250<dueMillis){assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo(originalOwner);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isZero();beforeExpiryChecks++;}
                // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                Thread.sleep(100);
            }
            // 断言SECONDENTERED为零，确认失败或拒绝路径没有额外副作用。
            assertThat(SECOND_ENTERED.getCount()).isZero();assertThat(beforeExpiryChecks).isPositive();assertThat(secondArrivalMillis).isGreaterThanOrEqualTo(dueMillis);
            // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
            String replacement=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job);assertThat(replacement).startsWith("knowledge-").isNotEqualTo(originalOwner);
            // 断言数据库事实：统计知识分块、索引任务的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
            // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
            work.add(Map.of("stage","real-process-reclaimed","forcedProcessDeath",true,"differentProcess",true,"sameJob",true,"newOwner",true,"leaseSeconds",60,"beforeExpiryChecks",beforeExpiryChecks,"requestAfterStoredExpiry",true,"retryCount",1));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        }finally{SECOND_RELEASE.countDown();}
        // 读取索引任务的实际状态，核对生命周期转换和失败回滚。
        await("restart-auto-completed",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)));
        // 断言数据库事实：统计知识分块的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isEqualTo(1);assertThat(es.count(r->r.index(knowledgeIndexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        // 断言数据库事实：读取知识版本、索引任务的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(json("recovered-job-query","GET","/admin/knowledge/jobs/"+job,operator,null,null,200).path("status").asText()).isEqualTo("SUCCEEDED");assertCandidate(plan(turn(guest)),product,sku,cover,false);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        action("publish-recovered-knowledge",version,"publish",0,operator,200);var response=turn(guest);var published=plan(response);assertCandidate(published,product,sku,cover,true);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        int beforeEmbedding=EMBEDDINGS.get(),beforeChat=CHATS.get();assertThat(rawTurn(guest,lastTurn,200).body()).isEqualTo(response.body());
        // 核对 JSON 中的业务明细 / 导购计划，确认实际业务数据符合本场景的期望值。
        var history=json("restarted-guide-history","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(history.get(7).path("guidePlan")).isEqualTo(published);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(EMBEDDINGS.get()).isEqualTo(beforeEmbedding);assertThat(CHATS.get()).isEqualTo(beforeChat);assertThat(WORKER_REQUESTS.get()).isEqualTo(2);
        // 断言数据库事实：统计消息引用快照、索引任务的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE job_type='KNOWLEDGE_INDEX'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();assertThat(restarted.isAlive()).isTrue();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of("target/gates/knowledge-process-crash-http.json");Files.createDirectories(output.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                "facts",Map.of("workerProcessesStarted",2,"forcedWorkerDeaths",1,"workerEmbeddingRequests",2,"jobRetries",1,"knowledgeJobs",1,"persistedChunks",1,"persistedCitations",1,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0),
                "scope","Actual owned worker JVM death/restart with unchanged 60s SQL lease; no time rewrites or manual worker calls; real upload and explicit publication to guide/history",
                "limitations","One crash before ES write, sequential worker JVMs with API host alive, 1s scan/heartbeat and local synthetic models; not concurrent multi-instance, repeated crash exhaustion, whole-API restart, late ES write or default latency/capacity acceptance"));
    }
    // 启动本场景拥有的知识索引工作子进程，保存句柄供崩溃与重启验证。
    Process startWorker(int number)throws Exception{
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        if(fixtureDirectory==null){Files.createDirectories(Path.of("target/gates"));fixtureDirectory=Files.createTempDirectory(Path.of("target/gates"),"knowledge-crash-").toAbsolutePath();}
        // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
        Path helper=fixtureDirectory.resolve("classes/processfixture/KnowledgeWorkerProcess.class");if(!Files.exists(helper)){Files.createDirectories(helper.getParent());try(var input=getClass().getClassLoader().getResourceAsStream("processfixture/KnowledgeWorkerProcess.class")){if(input==null)throw new IllegalStateException("Missing worker launcher class");Files.copy(input,helper);}}
        // 调用场景业务接口并保存结果供后续验证。
        var values=configuration();values.put("server.port","0");values.put("smart-mall.knowledge.index-worker.enabled","true");values.put("smart-mall.search.product-worker.enabled","false");
        // 填充请求或证据字段，将当前步骤的业务值传给后续调用和断言。
        var settings=new Properties();settings.putAll(values);Path config=fixtureDirectory.resolve("worker-"+number+".properties");try(var output=Files.newOutputStream(config,StandardOpenOption.CREATE_NEW)){settings.store(output,"Only synthetic isolated fixture values; never archive as evidence");}
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        String raw=System.getProperty("surefire.test.class.path",System.getProperty("java.class.path"));var entries=new ArrayList<String>();entries.add(helper.getParent().getParent().toString());
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        for(String entry:raw.split(java.io.File.pathSeparator)){Path path=Path.of(entry).toAbsolutePath().normalize();if(!path.endsWith("test-classes"))entries.add(path.toString());}
        // 核对向量结果条目的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(entries).noneMatch(e->e.endsWith("/target/test-classes"));Path log=fixtureDirectory.resolve("worker-"+number+".log");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path childTemp=fixtureDirectory.resolve("tmp");Files.createDirectories(childTemp);
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        var builder=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin/java").toString(),"-Xmx384m","-Duser.home="+fixtureDirectory,"-Djava.io.tmpdir="+childTemp,"-cp",String.join(java.io.File.pathSeparator,entries),"processfixture.KnowledgeWorkerProcess",config.toUri().toString());
        // 核对child的数量、字段或状态约束，验证当前场景的业务结果。
        builder.environment().clear();builder.directory(fixtureDirectory.toFile());builder.redirectErrorStream(true);builder.redirectOutput(log.toFile());Process child=builder.start();children.add(child);assertThat(child.pid()).isNotEqualTo(ProcessHandle.current().pid());
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);while(System.nanoTime()<deadline){if(!child.isAlive())throw new AssertionError("Synthetic worker exited before readiness; inspect its local fixture log");if(Files.exists(log)&&Files.readString(log).contains("SYNTHETIC_KNOWLEDGE_WORKER_READY")){work.add(Map.of("stage","worker-ready","instance",number,"environmentCleared",true,"productionClasspathOnly",true));return child;}Thread.sleep(100);}
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        throw new AssertionError("Synthetic worker readiness deadline exceeded");
    }
    // 在限定时间内反复检查条件，等待异步任务或容器恢复达到目标状态。
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting process state: "+phase);}
    // 通过业务接口准备商品、知识及参与者，作为端到端场景的基础。
    void bootstrap(){
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(int n=0;n<2;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic published guide','ACTIVE')",944001+n,"published_guide_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",944001+n,n==0?"PRODUCT_OPERATOR":"CUSTOMER");}
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (944101,'PUBLISHED-GUIDE-C','实时耳机')");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        for(int n=0;n<2;n++){String prompt=n==0?SLOT_PROMPT:QUESTION_PROMPT;long template=944201+n*2; jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (?,?,?,'Synthetic guide workflow',944001)",template,n==0?"GUIDE_SLOT_EXTRACTION":"GUIDE_FOLLOW_UP","Synthetic guide");jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',944001)",template+1,template,prompt,prompt);}
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception{return json("login-"+n,"POST","/auth/login",null,null,Map.of("account","published_guide_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    // 创建访客身份与会话夹具，保存 Cookie 供归属验证。
    Guest guest()throws Exception{var response=call("create-guest","POST","/assistant/sessions",null,null,Map.of(),201);return new Guest(data(response).path("sessionId").asText(),response.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    // 封装业务状态快照的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode state(Guest guest)throws Exception{return json("guide-state","GET","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),null,200);}
    // 通过偏好接口显式初始化导购条件，为后续回合和候选测试建立修订号。
    void confirmPreferences(Guest guest)throws Exception{var preview=json("model-preference-preview","POST","/assistant/sessions/"+guest.id()+"/guide-proposals",null,guest.cookie(),Map.of("message",MESSAGE,"updateMode","MERGE"),200);assertThat(preview.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");var state=json("confirm-preferences","POST","/assistant/sessions/"+guest.id()+"/guide-proposals/confirm",null,guest.cookie(),Map.of("proposalToken",preview.path("proposalToken").asText(),"expectedRevision",preview.path("expectedRevision").asText(),"confirmed",true),200);assertThat(state.path("guideRound").asInt()).isZero();assertThat(state.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    Map<String,Object> body(Guest guest)throws Exception{return Map.of("sessionId",guest.id(),"message","推荐CreatedGuide耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state(guest).path("revision").asText()));}
    // 封装轮次的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> turn(Guest guest)throws Exception{lastTurn=body(guest);return rawTurn(guest,lastTurn,200);}
    // 封装原始状态内容轮次的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> rawTurn(Guest guest,Map<String,Object> body,int status)throws Exception{return call("guide-turn","POST","/assistant/chat/stream",null,guest.cookie(),body,status);}
    // 封装计划的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode plan(HttpResponse<String> response)throws Exception{assertThat(response.body()).as(response.body()).contains("event:done").doesNotContain("event:error");for(String block:response.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))return JSON.readTree(line.substring(5)).path("guide");throw new AssertionError("Missing guide plan");}
    // 核对Candidate，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertCandidate(JsonNode plan,String product,String sku,String cover,boolean evidence){assertThat(plan.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(plan.path("candidateCount").asInt()).isEqualTo(1);var p=plan.path("products").get(0);assertThat(p.path("product").path("id").asText()).isEqualTo(product);assertThat(p.path("product").path("defaultSkuId").asText()).isEqualTo(sku);assertThat(p.path("product").path("cover").asText()).isEqualTo(cover);assertThat(p.path("matchingPrice").decimalValue()).isEqualByComparingTo("99");assertThat(p.path("recommendation").path("state").asText()).isEqualTo(evidence?"AVAILABLE":"UNAVAILABLE");if(evidence)assertThat(p.path("recommendation").path("quote").asText()).contains("本商品适合通勤");}
    // 封装操作的业务调用与数据读取，供场景组合真实接口并检查响应。
    void action(String name,String version,String action,int sourceVersion,String token,int status)throws Exception{json(name,"POST","/admin/knowledge/versions/"+version+"/"+action,token,null,com.example.smartmall.test.KnowledgeActionPayloads.body(version,action,sourceVersion),status);}
    // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
    JsonNode upload(String name,String path,String token,String filename,String mime,byte[] bytes,int status)throws Exception{String boundary="PublishedGuideMultipart";var b=new java.io.ByteArrayOutputStream();b.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));b.write(bytes);b.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(b.toByteArray()));var response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return data(response);}
    // 生成合成 PNG 测试字节，用于验证媒体上传和对象内容完整性。
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 发送业务请求并解析 JSON 结果，让场景直接读取响应中的业务数据。
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、访客会话 Cookie、请求或响应体、状态。
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return response;}
    // 将请求或工作进程观测值追加到报告，供最终校验追溯。
    void record(String name,HttpResponse<String> response,int status){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey","password_hash",UPSTREAM_MARKER);}
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            // 保存任务执行器，供后续步骤读取、传递或核对本次业务结果。
            boolean worker=false;for(var input:request.path("input"))if(input.asText().contains(KNOWLEDGE_MARKER))worker=true;
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            if(worker){int n=WORKER_REQUESTS.incrementAndGet();if(n==1){FIRST_ENTERED.countDown();awaitGate(FIRST_RELEASE);}else if(n==2){secondArrivalMillis=System.currentTimeMillis();SECOND_ENTERED.countDown();awaitGate(SECOND_RELEASE);}else throw new java.io.IOException("Unexpected extra worker request");}
            // 调用场景业务接口并保存结果供后续验证。
            int count=request.path("input").isArray()?request.path("input").size():1;var vectors=new ArrayList<Map<String,Object>>();for(int n=0;n<count;n++)vectors.add(Map.of("index",n,"embedding",List.of(1.0,0.0)));send(e,Map.of("data",vectors));}});
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHATS.incrementAndGet();var messages=request.path("messages");var user=JSON.readTree(messages.get(1).path("content").asText());String content;
            // 调用场景业务接口并保存结果供后续验证。
            if(messages.get(0).path("content").asText().endsWith("Approved template:\n"+SLOT_PROMPT)){
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(user.size()!=1 || !MESSAGE.equals(user.path("message").asText()))MODEL_REQUESTS_VALID.set(false);
                // 调用场景业务接口并保存结果供后续验证。
                var output=new LinkedHashMap<String,Object>();output.put("category",Map.of("value","实时耳机","quote","实时耳机"));output.put("budget",Map.of("min",80,"max",120,"quote","预算80到120元"));output.put("scenario",Map.of("value","通勤","quote","场景通勤"));output.put("specs",List.of());output.put("excludeBrands",List.of());content=JSON.writeValueAsString(output);
            // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
            }else{var topics=new ArrayList<String>();for(var topic:user.path("allowedTopics")){if(topics.size()==2)break;topics.add(topic.asText());}if(topics.isEmpty())MODEL_REQUESTS_VALID.set(false);content=JSON.writeValueAsString(Map.of("topics",topics));}
            // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
            send(e,Map.of("choices",List.of(Map.of("message",Map.of("role","assistant","content",content),"finish_reason","stop"))));}});server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    // 等待测试同步信号进入指定阶段，确定故障注入发生在目标边界。
    static void awaitGate(CountDownLatch gate)throws java.io.IOException{try{if(!gate.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic retry gate timed out");}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic retry gate interrupted",ex);}}
    // 按指定状态码、内容类型和字节内容返回模拟服务商响应。
    static void reply(com.sun.net.httpserver.HttpExchange e,int status,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);}
    // 发送测试请求并保留响应，供成功、拒绝和依赖异常路径的断言使用。 参数依次提供请求或响应体。
    static void send(com.sun.net.httpserver.HttpExchange e,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}
}
