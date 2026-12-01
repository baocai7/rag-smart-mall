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
        "smart-mall.knowledge.index-worker.enabled=true","smart-mall.knowledge.index-worker.initial-delay-ms=0",
        "smart-mall.knowledge.index-worker.scan-interval-ms=1000","smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000","smart-mall.knowledge.index-worker.max-run-time=30s",
        "smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initial-delay-ms=0",
        "smart-mall.search.product-worker.scan-interval-ms=1000","smart-mall.search.product-worker.heartbeat-interval-ms=1000","smart-mall.search.product-worker.max-run-time=30s","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.connect-timeout=2s","smart-mall.infrastructure.minio.read-timeout=3s","smart-mall.infrastructure.minio.write-timeout=3s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=exhausted-index-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试反复制造服务商故障，验证真实重试预算耗尽后任务保持终态。
class ExhaustedIndexJobsHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义ORIGIN场景常量，为后续业务输入与断言提供稳定基准。
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    // 定义访问场景常量，为后续业务输入与断言提供稳定基准。
    static final String ACCESS="synthetic-exhausted-index",SECRET="synthetic-exhausted-index-secret",BUCKET="synthetic-exhausted-index";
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
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicBoolean PROVIDER_HEALTHY=new AtomicBoolean(false);
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger FAILURE_RESPONSES=new AtomicInteger();
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    record Attempt(int number,long arrivalMillis,CountDownLatch release) { }
    // 本集成测试反复制造服务商故障，验证真实重试预算耗尽后任务保持终态。
    static class FailurePlan {
        // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
        final String marker;final AtomicInteger requests=new AtomicInteger(),failures=new AtomicInteger();
        // 创建服务商已进入的同步信号，保存本步骤需要的状态或隔离测试对象。
        final BlockingQueue<Attempt> entered=new LinkedBlockingQueue<>();
        // 创建all，保存本步骤需要的状态或隔离测试对象。
        final List<Attempt> all=new CopyOnWriteArrayList<>();
        // 保存故障计划标识，供合成服务选择对应的失败响应。
        FailurePlan(String marker){this.marker=marker;}
        // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
        void close(){all.forEach(a->a.release().countDown());}
    }
    // 定义商品FAULT场景常量，为后续业务输入与断言提供稳定基准。
    static final FailurePlan PRODUCT_FAULT=new FailurePlan(PRODUCT_MARKER),KNOWLEDGE_FAULT=new FailurePlan(KNOWLEDGE_MARKER);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("exhausted_index_jobs_it").withUsername("test").withPassword("synthetic-test");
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
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 连接本场景 ES 容器。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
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
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    @AfterAll static void close(){PRODUCT_FAULT.close();KNOWLEDGE_FAULT.close();MODEL.stop(0);THREADS.shutdownNow();}
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    record Guest(String id,String cookie) { }
    // 保存上次观测结果轮次，供后续步骤读取、传递或核对本次业务结果。
    Map<String,Object> lastTurn;

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(330)
    // 反复制造服务商故障，验证真实重试预算耗尽后任务保持终态。
    void repeatedProviderFailuresExhaustRealBudgetsAndStayTerminalAfterRecovery()throws Exception{
        // 核对应用上下文的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).hasSize(1);
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        // 调用/admin/products 接口并保存结果供后续验证，预期 201（成功创建记录）。
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","EXHAUST-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        // 保存文件元数据，供后续步骤读取、传递或核对本次业务结果。
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 201（成功创建记录）。
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 201（成功创建记录）。
        json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","EXHAUST-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201);
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);
        // 查询商品的实际数据，供接口结果或业务状态断言使用。
        await("review-auto-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        // 保存访客会话夹具，供后续步骤读取、传递或核对本次业务结果。
        var guest=guest();confirmPreferences(guest);
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);
        // 调用/admin/knowledge/sources 接口并保存结果供后续验证，预期 201（成功创建记录）。
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","EXHAUST_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
        var reception=upload("upload-first-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);
        // 保存乐观锁版本，供后续步骤读取、传递或核对本次业务结果。
        String version=reception.path("versionId").asText(),knowledgeJob=reception.path("jobId").asText();long productJob=0;long productDue=0,knowledgeDue=0;
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        Set<String> productOwners=new HashSet<>(),knowledgeOwners=new HashSet<>();
        // 逐轮提交导购请求，验证轮次递增、快照稳定及上限约束。
        for(int round=1;round<=4;round++){
            // 保存attemptNumber，供后续步骤读取、传递或核对本次业务结果。
            int attemptNumber=round;long waitSeconds=round==1?15:((30L<<(round-2))+15);
            // 保存pa，供后续步骤读取、传递或核对本次业务结果。
            Attempt pa=null,ka=null;
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try{
                // 核对pa的数量、字段或状态约束，验证当前场景的业务结果。
                pa=PRODUCT_FAULT.entered.poll(waitSeconds,TimeUnit.SECONDS);assertThat(pa).as("Product attempt "+round).isNotNull();
                // 核对ka的数量、字段或状态约束，验证当前场景的业务结果。
                ka=KNOWLEDGE_FAULT.entered.poll(15,TimeUnit.SECONDS);assertThat(ka).as("Knowledge attempt "+round).isNotNull();
                // 核对pa与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(pa.number()).isEqualTo(round);assertThat(ka.number()).isEqualTo(round);
                // 核对pa的数量、字段或状态约束，验证当前场景的业务结果。
                if(round>1){assertThat(pa.arrivalMillis()).isGreaterThanOrEqualTo(productDue);assertThat(ka.arrivalMillis()).isGreaterThanOrEqualTo(knowledgeDue);}
                // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
                long currentJob=jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product);
                // 核对当前业务状态任务与预期一致，检查业务状态或持久化结果是否按约定变化。
                if(round==1)productJob=currentJob;else assertThat(currentJob).isEqualTo(productJob);
                // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
                String po=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,productJob),ko=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,knowledgeJob);
                // 核对po的数量、字段或状态约束，验证当前场景的业务结果。
                assertThat(po).startsWith("product-");assertThat(ko).startsWith("knowledge-");assertThat(productOwners.add(po)).isTrue();assertThat(knowledgeOwners.add(ko)).isTrue();
                // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
                assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,productJob)).isEqualTo(round-1);
                // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
                assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,knowledgeJob)).isEqualTo(round-1);
                // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
                work.add(Map.of("stage","automatic-attempt","attempt",round,"sameJobs",true,"freshOwners",true,"afterStoredDeadlines",true));
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            }finally{if(pa!=null)pa.release().countDown();if(ka!=null)ka.release().countDown();}
            // 保存pj，供后续步骤读取、传递或核对本次业务结果。
            final long pj=productJob;String expected=round<4?"RETRY_WAIT":"FAILED";
            // 读取索引任务的实际状态，核对生命周期转换和失败回滚。
            await("product-after-attempt-"+round,()->expected.equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,pj)));
            // 读取索引任务的实际状态，核对生命周期转换和失败回滚。
            await("knowledge-after-attempt-"+round,()->expected.equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));
            // 保存记录数量，供后续步骤读取、传递或核对本次业务结果。
            int count=Math.min(round,3);assertJob(operator,"/admin/catalog/index-jobs/",productJob,expected,count);assertJob(operator,"/admin/knowledge/jobs/",Long.parseLong(knowledgeJob),expected,count);
            // 断言数据库事实：统计知识分块的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
            // 断言数据库事实：读取知识版本的实际状态，核对生命周期转换和失败回滚。
            assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("FAILED");
            // 断言数据库事实：查询商品的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
            // 按导购轮次选择当前分支，验证轮次上限或不同消息状态。
            if(round<4){productDue=retryDeadline(productJob,30L<<(round-1));knowledgeDue=retryDeadline(Long.parseLong(knowledgeJob),30L<<(round-1));}
            // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            if(round==1){noCandidates(plan(turn(guest)));action("pending-failure-not-publishable",version,"publish",0,operator,409);}
        }
        // 断言数据库事实：读取ops_outbox_event的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product)).isEqualTo("DEAD");
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertTerminal(productJob);assertTerminal(Long.parseLong(knowledgeJob));
        // 断言数据库事实：查询ops_outbox_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product)).isNull();
        // 核对失败RESPONSES与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(FAILURE_RESPONSES.get()).isEqualTo(8);assertThat(PRODUCT_FAULT.requests.get()).isEqualTo(4);assertThat(KNOWLEDGE_FAULT.requests.get()).isEqualTo(4);
        // 调用/admin/catalog/index-jobs/ 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        json("exhausted-product-retry-rejected","POST","/admin/catalog/index-jobs/"+productJob+"/retry",operator,null,null,409);
        // 调用/admin/knowledge/jobs/ 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        json("exhausted-knowledge-retry-rejected","POST","/admin/knowledge/jobs/"+knowledgeJob+"/retry",operator,null,null,409);
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        action("exhausted-knowledge-not-publishable",version,"publish",0,operator,409);noCandidates(plan(turn(guest)));
        // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
        var productFinished=jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,productJob);var knowledgeFinished=jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,knowledgeJob);
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        PROVIDER_HEALTHY.set(true);
        // New work proves both schedulers still run after old exhausted work has become terminal.
        // 调用/admin/products/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        json("off-sale-new-event","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",4),200);
        // 查询商品的实际数据，供接口结果或业务状态断言使用。
        await("new-product-event-succeeded",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==5);
        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
        var recovery=upload("upload-new-version-after-provider-recovery","/admin/knowledge/sources/"+source+"/versions",operator,"guide-v2.txt","text/plain",(CONTENT+"恢复后新版本资料。").getBytes(StandardCharsets.UTF_8),202);
        // 核对 JSON 中的索引任务标识 / 知识版本标识，确认实际业务数据符合本场景的期望值。
        String newJob=recovery.path("jobId").asText(),newVersion=recovery.path("versionId").asText();assertThat(newJob).isNotEqualTo(knowledgeJob);assertThat(newVersion).isNotEqualTo(version);
        // 读取索引任务的实际状态，核对生命周期转换和失败回滚。
        await("new-knowledge-job-succeeded",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,newJob)));
        // 断言数据库事实：统计知识分块的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,newVersion)).isEqualTo(1);
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,newJob)).isZero();action("publish-new-verified-version",newVersion,"publish",0,operator,200);
        // 保存恢复轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);int observations=0;
        // 核对商品FAULT与预期一致，检查业务状态或持久化结果是否按约定变化。
        while(System.nanoTime()<until){assertTerminal(productJob);assertTerminal(Long.parseLong(knowledgeJob));assertThat(PRODUCT_FAULT.requests.get()).isEqualTo(4);assertThat(KNOWLEDGE_FAULT.requests.get()).isEqualTo(5);observations++;Thread.sleep(100);}
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        work.add(Map.of("stage","terminal-observation-after-recovery","minimumSeconds",10,"observations",observations,"newProductEventSucceeded",true,"newKnowledgeJobSucceeded",true,"oldJobsResumed",false));
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,productJob)).isEqualTo(productFinished);assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,knowledgeJob)).isEqualTo(knowledgeFinished);
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        noCandidates(plan(turn(guest)));assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isZero();
        // 断言数据库事实：统计知识分块的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();assertThat(es.count(r->r.index(knowledgeIndexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        // 断言数据库事实：统计索引任务的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isEqualTo(5);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='FAILED'",Integer.class)).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(3);
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT SUM(retry_count) FROM ops_index_job",Integer.class)).isEqualTo(6);assertThat(FAILURE_RESPONSES.get()).isEqualTo(8);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of("target/gates/exhausted-index-jobs-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                "facts",Map.of("injectedProvider503",8,"productFailedAttempts",4,"knowledgeFailedAttempts",4,"jobRetries",6,"terminalJobs",2,"newSuccessfulJobs",2,"persistedCitations",0,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0),
                "scope","Automatic retry exhaustion under unchanged 30/60/120s backoff; provider recovery does not restart old jobs; actual new API work confirms schedulers remain operational",
                "limitations","Single JVM, 1s scan, local synthetic models and 10s post-recovery observation, no default latency/capacity/crash/lease-stealing/multi-instance or real-provider acceptance"));
    }
    // 验证知识或商品证据不可用时不会返回可用候选，也不会误触发聊天生成。
    void noCandidates(JsonNode p){assertThat(p.path("candidateCount").asInt()).isZero();assertThat(p.path("products").size()).isZero();}
    // 核对任务，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertJob(String operator,String path,long job,String status,int retries)throws Exception{
        // 核对 JSON 中的重试数量 / max重试 / 错误编码，确认实际业务数据符合本场景的期望值。
        var j=json("job-"+status+"-"+retries,"GET",path+job,operator,null,null,200);assertThat(j.path("status").asText()).isEqualTo(status);assertThat(j.path("retryCount").asInt()).isEqualTo(retries);assertThat(j.path("maxRetry").asInt()).isEqualTo(3);assertThat(j.path("errorCode").asText()).isEqualTo("EMBEDDING_UNAVAILABLE");
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(Optional.ofNullable(jdbc.queryForObject("SELECT error_message FROM ops_index_job WHERE id=?",String.class,job)).orElse("")).doesNotContain(UPSTREAM_MARKER);
    }
    // 确认耗尽预算后的任务保持终态，依赖恢复不会自动重启。
    void assertTerminal(long job){assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("FAILED");assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(3);for(String col:List.of("lease_owner","lease_until","next_retry_at"))assertThat(jdbc.queryForObject("SELECT "+col+" FROM ops_index_job WHERE id=?",Object.class,job)).isNull();assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNotNull();}
    // 提取或构造重试Deadline，供后续业务断言准确定位当前场景数据。
    long retryDeadline(long job,long seconds){var updated=jdbc.queryForObject("SELECT updated_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);var due=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);assertThat(Duration.between(updated,due).toSeconds()).isEqualTo(seconds);work.add(Map.of("stage","stored-backoff","seconds",seconds));return due.toInstant(ZoneOffset.UTC).toEpochMilli();}
    // 在限定时间内反复检查条件，等待异步任务或容器恢复达到目标状态。
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting exhaustion state: "+phase);}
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
            // 保存active，供后续步骤读取、传递或核对本次业务结果。
            FailurePlan active=null;for(var input:request.path("input")){if(input.asText().contains(PRODUCT_MARKER))active=PRODUCT_FAULT;if(input.asText().contains(KNOWLEDGE_MARKER))active=KNOWLEDGE_FAULT;}
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            if(active!=null){active.requests.incrementAndGet();if(!PROVIDER_HEALTHY.get()){
                // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
                int n=active.failures.incrementAndGet();var attempt=new Attempt(n,System.currentTimeMillis(),new CountDownLatch(1));active.all.add(attempt);active.entered.add(attempt);awaitGate(attempt.release());
                // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
                reply(e,503,Map.of("error",Map.of("message",UPSTREAM_MARKER,"type","service_unavailable")));FAILURE_RESPONSES.incrementAndGet();return;
            }}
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
