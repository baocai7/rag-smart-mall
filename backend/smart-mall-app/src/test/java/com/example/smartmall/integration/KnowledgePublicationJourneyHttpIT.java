package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;

// 核对真实 ES 文档、别名及索引结果。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 KnowledgeIndexJobExecutor，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobExecutor;
// 引入 KnowledgeIndexJobWorkerService，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobWorkerService;
// 引入 KnowledgeSearchIndexProvisioner，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入 RagKnowledgeSourceMetadataPort，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 跨线程统计模型调用、预算或故障发生次数。
import java.util.concurrent.atomic.AtomicInteger;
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
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 等待容器提供可用接口后再启动测试。
import org.testcontainers.containers.wait.strategy.Wait;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Actual FAQ HTTP, indexing executor, ES/IK retrieval and RAG SSE; synthetic model HTTP only. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "springdoc.api-docs.enabled=true", "spring.main.banner-mode=off", "logging.level.root=WARN", "smart-mall.rag.recovery.enabled=false",
        "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.knowledge.index-worker.enabled=true", "smart-mall.knowledge.index-worker.initial-delay-ms=3600000",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic-access",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=kb-journey-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2", "smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2", "smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.max-retries=0",
        "smart-mall.embedding.request-timeout=2s", "smart-mall.chat.model-name=synthetic-chat",
        "smart-mall.chat.api-key=synthetic-placeholder", "smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=3s", "spring.elasticsearch.socket-timeout=1s",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证 FAQ 审核与索引成功仍不足以成为证据，发布验证通过才可检索，停用后旧 ES 文档也不能提供引用。
class KnowledgePublicationJourneyHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成查询文本场景常量，为后续业务输入与断言提供稳定基准。
    static final String QUERY = "保修期限是多少？";
    // 定义合成回答场景常量，为后续业务输入与断言提供稳定基准。
    static final String ANSWER = "合成商品的保修期限为七天。请保留购买凭证，发生故障时联系客服按售后规则申请处理。";
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticKnowledge123!";
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger EMBEDDINGS = new AtomicInteger(), CHATS = new AtomicInteger();
    // 定义实际发送的模型提示词场景常量，为后续业务输入与断言提供稳定基准。
    static final Queue<String> PROMPTS = new ConcurrentLinkedQueue<>();
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS = Executors.newCachedThreadPool();
    // 定义模拟模型 HTTP 服务场景常量，为后续业务输入与断言提供稳定基准。
    static final HttpServer MODEL = model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("knowledge_publication_journey_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 启动隔离的搜索服务容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 声明动态属性入口，将容器映射端口和测试用配置注入 Spring。
    @DynamicPropertySource
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 连接本场景 ES 容器。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 passwords 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder passwords;
    // 注入 leases 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired KnowledgeIndexJobWorkerService leases;
    // 注入 worker 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired KnowledgeIndexJobExecutor worker;
    // 注入 indexes 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired KnowledgeSearchIndexProvisioner indexes;
    // 注入 es 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ElasticsearchClient es;
    // 注入 metadata 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired RagKnowledgeSourceMetadataPort metadata;
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 保存知识版本生命周期仓储，供后续步骤读取、传递或核对本次业务结果。
    com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionLifecycleRepository lifecycle;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 保存verification，供后续步骤读取、传递或核对本次业务结果。
    com.example.smartmall.search.application.KnowledgeVersionIndexVerificationAdapter verification;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 保存发布，供后续步骤读取、传递或核对本次业务结果。
    com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService publication;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    // 保存操作Receipts，供后续步骤读取、传递或核对本次业务结果。
    com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository actionReceipts;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations = new ArrayList<>();
    // 保存运营人员令牌，供后续步骤读取、传递或核对本次业务结果。
    String operator;
    // 创建历史Citations，保存本步骤需要的状态或隔离测试对象。
    final KnowledgeHistoricalCitationHttpScenario historicalCitations = new KnowledgeHistoricalCitationHttpScenario(this);
    // 停止本地模拟模型服务并关闭它的线程池。
    @AfterAll static void closeModel() { MODEL.stop(0); THREADS.shutdownNow(); }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(210)
    // 验证 FAQ 审核与索引成功仍不足以成为证据，发布验证通过才可检索，停用后旧 ES 文档也不能提供引用。
    void reviewedFaqIsInvisibleUntilVerifiedPublicationAndDisableRevokesStaleEsEvidence() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seedUsers();
        // 通过真实登录取得顾客身份，后续持续复用该令牌检验授权变化。
        String author=login(0), reviewer=login(1), customer=login(3); operator=login(2);
        // 调用/admin/cs/faqs 接口并保存结果供后续验证。
        var created=json("create-faq","POST","/admin/cs/faqs",author,
                Map.of("title","Synthetic warranty","question",QUERY,"answer",ANSWER),201);
        // 调用场景业务接口并保存结果供后续验证。
        String faq=created.path("faq").path("id").asText(), version=created.path("versions").get(0).path("id").asText();
        // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
        String path="/admin/cs/faqs/"+faq+"/versions/"+version;
        // 调用/submit 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        json("submit-faq","POST",path+"/submit",author,Map.of("expectedFaqVersion",0),200);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 409（状态或版本冲突）。
        json("self-review-denied","POST",path+"/approve",author,Map.of("expectedFaqVersion",1),409);
        // 调用/approve 接口并保存结果供后续验证，预期 202（接受异步处理）。
        json("approve-faq","POST",path+"/approve",reviewer,Map.of("expectedFaqVersion",1),202);
        // 查询FAQ 版本的实际数据，供接口结果或业务状态断言使用。
        long kb=jdbc.queryForObject("SELECT knowledge_version_id FROM ai_faq_version WHERE id=?",Long.class,version);
        // 查询知识版本的实际数据，供接口结果或业务状态断言使用。
        long source=jdbc.queryForObject("SELECT source_id FROM ai_knowledge_version WHERE id=?",Long.class,kb);
        // 核对业务状态快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(state(kb)).isEqualTo("UPLOADED");
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertNoEvidence("before-indexing");
        // 保存任务或履约认领仓储，供后续步骤读取、传递或核对本次业务结果。
        var claims=leases.claim("knowledge-journey-worker",10);
        // 核对任务或履约认领仓储与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(claims).hasSize(1); assertThat(claims.getFirst().versionId()).isEqualTo(kb);
        // 驱动真实任务执行器处理已领取工作，随后核对持久化状态与副作用。
        worker.execute(claims.getFirst(),"knowledge-journey-worker");
        // 断言数据库事实：读取索引任务的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,claims.getFirst().id())).isEqualTo("SUCCEEDED");
        // 核对业务状态快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(state(kb)).isEqualTo("INDEXING");
        // 断言数据库事实：查询知识版本的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT chunk_count FROM ai_knowledge_version WHERE id=?",Integer.class,kb)).isEqualTo(1);
        // 保存物理索引名，供后续步骤读取、传递或核对本次业务结果。
        String physical=indexes.configuredContract().physicalIndexName();
        // 核对es与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(es.count(r->r.index(physical)).count()).isEqualTo(1);
        // 核对es的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isTrue();
        // 断言元数据为空，确认无匹配数据或不应暴露业务结果。
        assertThat(metadata.findActiveChunksByDocumentIds(List.of(kb+":1"))).isEmpty();
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertNoEvidence("indexed-but-not-published");
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        action("anonymous-publish-denied",kb,"publish",0,null,401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        action("customer-publish-denied",kb,"publish",0,customer,403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        action("faq-reviewer-without-publish-authority",kb,"publish",0,reviewer,403);
        // 保存测试容器控制客户端，供后续步骤读取、传递或核对本次业务结果。
        var docker=DockerClientFactory.instance().client();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            action("verification-unavailable",kb,"publish",0,operator,503);
            // 核对业务状态快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(state(kb)).isEqualTo("INDEXING");
            // 断言数据库事实：读取知识源的乐观锁版本，确认成功时递增、拒绝时保持原值。
            assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source)).isZero();
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        } finally { docker.unpauseContainerCmd(ES.getContainerId()).exec(); }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var published=action("publish-verified",kb,"publish",0,operator,200);
        // 核对 JSON 中的知识源标识版本，确认实际业务数据符合本场景的期望值。
        assertThat(published.path("sourceVersion").asInt()).isEqualTo(1);
        // 核对业务状态快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(state(kb)).isEqualTo("ACTIVE");
        // 查询知识分块的实际数据，供接口结果或业务状态断言使用。
        long registeredChunk=jdbc.queryForObject("SELECT id FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Long.class,kb);
        // 核对元数据与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(metadata.findActiveChunksByDocumentIds(List.of(kb+":1")).get(kb+":1").chunkId()).isEqualTo(registeredChunk);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        action("stale-publication-denied",kb,"publish",0,operator,409);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAnswer("published-answer",kb);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        action("disable",kb,"disable",1,operator,200);
        // 核对业务状态快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(state(kb)).isEqualTo("DISABLED");
        // 断言元数据为空，确认无匹配数据或不应暴露业务结果。
        assertThat(metadata.findActiveChunksByDocumentIds(List.of(kb+":1"))).isEmpty();
        // 核对es与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(es.count(r->r.index(physical)).count()).isEqualTo(1);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertNoEvidence("disabled-with-stale-es-document");
        // 把当前回答或知识版本状态交给历史引用场景，验证后续变更不改写已保存证据。
        historicalCitations.verify("published-answer", "original-version-disabled");
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        action("stale-rollback-denied",kb,"rollback",1,operator,409);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        action("rollback-verified",kb,"rollback",2,operator,200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAnswer("rollback-answer",kb);
        // 把当前回答或知识版本状态交给历史引用场景，验证后续变更不改写已保存证据。
        historicalCitations.verify("published-answer", "original-version-reactivated");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CHATS.get()).isEqualTo(2);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(EMBEDDINGS.get()).isGreaterThanOrEqualTo(3);
        // 检查实际模型提示词及引用输入，确认已发布配置和证据进入真实调用。
        assertThat(PROMPTS).hasSize(2).allSatisfy(prompt->assertThat(prompt).contains(ANSWER));
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(2);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=?",Integer.class,Long.toString(kb))).isEqualTo(3);
        // 断言数据库事实：读取知识源的乐观锁版本，确认成功时递增、拒绝时保持原值。
        assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source)).isEqualTo(3);
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path output=Path.of(System.getProperty("smartmall.gate.knowledge-output","target/gates/knowledge-publication-journey.json"));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Actual FAQ review HTTP, production indexing executor/leases, MySQL, Redis, ES/IK, local synthetic embedding/chat HTTP and actual RAG SSE with real retrieval",
                "limitations","Synthetic two-dimensional vectors and model answer; explicit executor invocation, not scheduler timing or formal provider/data/quality acceptance; no MinIO file upload path",
                "requests",observations,"facts",Map.of("knowledgeChunks",1,"physicalEsDocuments",1,"sourceVersion",3,
                        "knowledgeAudits",3,"persistedCitations",2,"chatHttpCalls",CHATS.get(),"embeddingHttpCalls",EMBEDDINGS.get())));
        // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
        new KnowledgePublicationAuthorityHttpScenario(this).run(kb,source,reviewer);
        // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
        new KnowledgePublicationConsentHttpScenario(this).run(kb,source,faq,author,reviewer);
        // 把当前回答或知识版本状态交给历史引用场景，验证后续变更不改写已保存证据。
        historicalCitations.verifyBoth("replacement-version-active");
        // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
        new KnowledgeActionResultHttpScenario(this).run(source,reviewer);
        // 把当前回答或知识版本状态交给历史引用场景，验证后续变更不改写已保存证据。
        historicalCitations.finish(kb, source, customer);
    }

    // 验证未发布或已停用的知识不能形成回答证据，并且不调用聊天模型。
    void assertNoEvidence(String name) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        int before=CHATS.get(); String body=stream(name);
        // 核对请求或响应体的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(body).contains("RAG_NO_EVIDENCE");
        // 核对 SSE 事件类型及顺序，验证是否允许输出 token、引用和完成事件。
        assertThat(eventTypes(body)).doesNotContain("token","citation");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CHATS.get()).isEqualTo(before);
    }
    // 检查流式回答、引用与持久化记录，确认生成结果满足本场景要求。
    void assertAnswer(String name,long kb) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        String body=stream(name);
        // 核对请求或响应体的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(body).contains(ANSWER);
        // 核对 SSE 事件类型及顺序，验证是否允许输出 token、引用和完成事件。
        assertThat(eventTypes(body)).contains("token","citation","done").doesNotContain("error");
        // 断言数据库事实：统计AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE status='COMPLETED'",Integer.class)).isEqualTo(CHATS.get());
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(CHATS.get());
        // 把当前回答或知识版本状态交给历史引用场景，验证后续变更不改写已保存证据。
        historicalCitations.capture(name, kb);
    }
    // 封装响应或文件输入流的业务调用与数据读取，供场景组合真实接口并检查响应。
    String stream(String name) throws Exception {
        // 调用/assistant/sessions 接口并保存结果供后续验证，预期 201（成功创建记录）。
        var session=call(name+"-session","POST","/assistant/sessions",null,Map.of(),201,null);
        // 保存访客会话 Cookie，供后续步骤读取、传递或核对本次业务结果。
        String cookie=session.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0];
        // 保存当前业务标识，供后续步骤读取、传递或核对本次业务结果。
        String id=data(session).path("sessionId").asText();
        // 调用/assistant/chat/stream 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        String body = call(name,"POST","/assistant/chat/stream",null,Map.of("sessionId",id,"message",QUERY),200,cookie).body();
        // 把当前回答或知识版本状态交给历史引用场景，验证后续变更不改写已保存证据。
        historicalCitations.remember(name, id, cookie, body);
        // 返回请求或响应体，供调用方继续业务验证。
        return body;
    }
    // 封装操作的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode action(String name,long kb,String action,int version,String token,int status) throws Exception {
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return json(name,"POST","/admin/knowledge/versions/"+kb+"/"+action,token,com.example.smartmall.test.KnowledgeActionPayloads.body(kb,action,version),status);
    }
    // 封装业务状态快照的业务调用与数据读取，供场景组合真实接口并检查响应。
    String state(long kb) { return jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,kb); }
    // 解析 SSE 中的 event 字段，校验事件顺序及是否产生 token、引用或完成事件。
    List<String> eventTypes(String body) { return body.lines().filter(line->line.startsWith("event:")).map(line->line.substring(6).strip()).toList(); }
    // 创建合成用户并分配各自角色，供真实登录和权限测试使用。
    void seedUsers() {
        // 保存测试参与者角色集合，供后续步骤读取、传递或核对本次业务结果。
        String[] roles={"CUSTOMER_SERVICE","CUSTOMER_SERVICE","PRODUCT_OPERATOR","CUSTOMER"};
        // 逐个准备参与者或角色关联，覆盖不同授权范围。
        for(int i=0;i<roles.length;i++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic knowledge','ACTIVE')",924001+i,"knowledge_journey_"+i,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",924001+i,roles[i]);
        }
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int i) throws Exception { return json("login-"+i,"POST","/auth/login",null,Map.of("account","knowledge_journey_"+i,"password",PASSWORD),200).path("accessToken").asText(); }
    // 发送业务请求并解析 JSON 结果，让场景直接读取响应中的业务数据。
    JsonNode json(String name,String method,String path,String token,Object body,int status) throws Exception { return data(call(name,method,path,token,body,status,null)); }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、状态、访客会话 Cookie。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int status,String cookie) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)req.header("Authorization","Bearer "+token);
        // 附加访客会话 Cookie，维持匿名会话归属。
        if(cookie!=null)req.header("Cookie",cookie);
        // 声明 JSON 请求体格式。
        if(body!=null)req.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name).isEqualTo(status); return response;
    }
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model() {
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
            var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0); server.setExecutor(THREADS);
            // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
            server.createContext("/v1/embeddings",exchange->{try(exchange){
                // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
                EMBEDDINGS.incrementAndGet(); var input=JSON.readTree(exchange.getRequestBody()).path("input");
                // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
                var entries=new ArrayList<Map<String,Object>>();
                // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
                for(int i=0;i<input.size();i++)entries.add(Map.of("index",i,"embedding",List.of(0.9,0.1)));
                // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                byte[] bytes=JSON.writeValueAsBytes(Map.of("data",entries)); exchange.getResponseHeaders().set("Content-Type","application/json");
                // 发送模拟响应状态与长度；流式响应允许后续分段写出字节。
                exchange.sendResponseHeaders(200,bytes.length); exchange.getResponseBody().write(bytes);
            }});
            // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
            server.createContext("/v1/chat/completions",exchange->{try(exchange){
                // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
                CHATS.incrementAndGet(); PROMPTS.add(JSON.readTree(exchange.getRequestBody()).path("messages").toString());
                // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
                String frame="data: "+JSON.writeValueAsString(Map.of("choices",List.of(Map.of("delta",Map.of("content",ANSWER)))))+"\n\ndata: [DONE]\n\n";
                // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                byte[] bytes=frame.getBytes(StandardCharsets.UTF_8); exchange.getResponseHeaders().set("Content-Type","text/event-stream");
                // 发送模拟响应状态与长度；流式响应允许后续分段写出字节。
                exchange.sendResponseHeaders(200,0); exchange.getResponseBody().write(bytes);
            }});
            // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
            server.start();return server;
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        } catch(Exception ex) { throw new ExceptionInInitializerError(ex); }
    }
}
