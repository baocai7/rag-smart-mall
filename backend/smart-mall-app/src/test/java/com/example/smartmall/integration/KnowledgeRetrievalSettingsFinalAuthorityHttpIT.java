package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 核对真实 ES 文档、别名及索引结果。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ProductIndexDocument 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入 KnowledgeIndexDocument 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入 KnowledgeIndexSnapshot 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
// 引入搜索索引的领域或应用类型，供本集成场景使用。
import com.example.smartmall.search.infrastructure.*;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 AccessTokenIssuer 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 精确表达金额、预算或数值偏好，避免浮点误差。
import java.math.BigDecimal;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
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
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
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

/** No business mocks: HTTP owner/slots/SQL messages, real ES/IK and production local synthetic Chat/Embedding clients. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=knowledge-retrieval-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=5s","smart-mall.rag.stream.timeout=10s",
        "smart-mall.embedding.request-timeout=2s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证检索策略发布后改变实际检索路径和余弦门槛，并将策略保存在完整回答快照中。
class KnowledgeRetrievalSettingsFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();static final String ORIGIN="http://localhost:5173";
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger EMBEDDING=new AtomicInteger(),CHAT=new AtomicInteger();
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicBoolean HOLD=new AtomicBoolean();
    // 定义向量场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<List<Double>> VECTOR=new AtomicReference<>(List.of(1.0,0.0));
    // 定义提示词计数场景常量，为后续业务输入与断言提供稳定基准。
    static final List<Integer> PROMPT_COUNTS=new CopyOnWriteArrayList<>();
    // 建立同步信号，控制并发请求在目标业务边界进入和释放。
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("knowledge_retrieval_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    // 启动隔离的搜索服务容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(name->false)
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 连接本场景 ES 容器。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 es 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ElasticsearchClient es;
    // 注入 products 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ProductSearchIndexProvisioner products;
    // 注入 knowledge 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired KnowledgeSearchIndexProvisioner knowledge;
    // 注入 passwords 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder passwords;
    // 注入 issuer 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AccessTokenIssuer issuer;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> routeFacts=Collections.synchronizedList(new ArrayList<>());
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    final AtomicBoolean changeGroupDuringRead=new AtomicBoolean(),changeCitationDuringRead=new AtomicBoolean(),changeGroupDuringGuide=new AtomicBoolean();
    // 保存管理员令牌令牌，供后续步骤读取、传递或核对本次业务结果。
    String adminToken;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ElasticsearchKnowledgeSearchStore searchStore;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean com.example.smartmall.admin.infrastructure.JdbcKnowledgeRetrievalSettingsRepository policyRepository;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean com.example.smartmall.admin.infrastructure.JdbcAnswerCitationSettingsRepository citationRepository;
    // 定义配置键场景常量，为后续业务输入与断言提供稳定基准。
    static final String KEY="rag.knowledge-retrieval-policy",PASSWORD="SyntheticKnowledgeRetrievalFence123!",SETTINGS="/admin/platform/knowledge-retrieval-settings";
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;
    // 停止本地模拟模型服务并关闭它的线程池。
    @AfterAll static void closeModel(){release.countDown();MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证检索策略发布后改变实际检索路径和余弦门槛，并将策略保存在完整回答快照中。
    void publishedPolicyControlsRealRoutesCosineGateAndWholeAnswerSnapshots()throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();adminToken=login(1);String admin=adminToken,customer=login(2),operator=login(3),secondAdmin=login(4);
        // 在实际检索端口安装观测探针，记录已发布策略采用的检索路径和数量。
        installObservers();
        // 不携带身份调用，检查匿名访问边界，预期 403（当前权限不足）。
        call("anonymous-read","GET",SETTINGS,null,null,401);call("customer-read","GET",SETTINGS,customer,null,403);call("operator-publish","POST",SETTINGS,operator,body(0,"0.5",2,7),403);
        // 核对 JSON 中的知识源标识 / effective / 版本号，确认实际业务数据符合本场景的期望值。
        var initial=data(call("legacy-reference-baseline","GET",SETTINGS,admin,null,200));assertThat(initial.path("effective").path("source").asText()).isEqualTo("LEGACY_ACTIVE_KEY_SET");assertThat(initial.path("effective").path("version").asInt()).isZero();
        // 保存会话夹具，供后续步骤读取、传递或核对本次业务结果。
        var session=session(customer);answer("legacy-default-five",session,customer,5);citation(admin,0,10);
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        VECTOR.set(List.of(.6,.8));refused("cosine-point-six-below-default-point-seven-two",session,customer);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('value',0.5) WHERE config_key='rag.similarity_threshold' AND status='ACTIVE'");
        // 提交问答或导购请求并检查返回事件，验证发布的配置对真实生成生效。
        answer("legacy-keys-consumed-before-group-publication",session,customer,10);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        int beforeModel=CHAT.get()+EMBEDDING.get(),beforeRoutes=routeFacts.size();jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('value',0) WHERE config_key='rag.knn_top_k' AND status='ACTIVE'");
        // 核对聊天与预期一致，检查业务状态或持久化结果是否按约定变化。
        call("partial-invalid-legacy-withheld","GET",SETTINGS,admin,null,503);dependency("bad-legacy-stops-before-model",session,customer);assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('value',10) WHERE config_key='rag.knn_top_k' AND status='ACTIVE'");
        // 通过管理接口发布设置或知识版本，并校验发布动作的版本与权限。
        publish(admin,0,"0.5",2,7);answer("independent-route-limits-seven-semantic-evidence",session,customer,7);checkRoutes(2,7);
        // 通过管理接口发布设置或知识版本，并校验发布动作的版本与权限。
        publish(admin,1,"0.7",2,7);refused("raised-cosine-threshold-withholds-chat",session,customer);checkRoutes(2,7);
        // 通过管理接口发布设置或知识版本，并校验发布动作的版本与权限。
        publish(admin,2,"0.5",9,1);answer("one-semantic-hit-despite-nine-keyword-hits",session,customer,1);checkRoutes(9,1);
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        publish(admin,3,"0.5",10,10);HOLD.set(true);entered=new CountDownLatch(1);release=new CountDownLatch(1);
        // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
        var inFlight=http.sendAsync(build("POST","/assistant/chat/stream",customer,chat(session)),HttpResponse.BodyHandlers.ofString());assertThat(entered.await(8,TimeUnit.SECONDS)).isTrue();assertThat(PROMPT_COUNTS.getLast()).isEqualTo(10);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        try{publish(admin,4,"0.7",1,1);}finally{HOLD.set(false);release.countDown();}
        // 断言 HTTP 200，确认成功返回业务结果。
        var ten=inFlight.get(10,TimeUnit.SECONDS);requests.add(Map.of("case","inflight-answer-retains-policy-and-ten-citations","status",ten.statusCode()));assertThat(ten.statusCode()).isEqualTo(200);assertAnswer(ten,10);
        // 保存ten消息，供后续步骤读取、传递或核对本次业务结果。
        String tenMessage=event(ten,"accepted").path("messageId").asText();var oldTen=message(history("ten-history-before-source-disable",session,customer),tenMessage).deepCopy();
        // 验证检索门槛未通过时拒绝形成回答，避免无可靠证据触发模型。
        refused("next-answer-adopts-raised-threshold",session,customer);checkRoutes(1,1);
        // 核对changeGroupDuring读取与预期一致，检查业务状态或持久化结果是否按约定变化。
        beforeModel=CHAT.get()+EMBEDDING.get();beforeRoutes=routeFacts.size();changeGroupDuringRead.set(true);dependency("group-change-during-snapshot-withheld",session,customer);assertThat(changeGroupDuringRead).isFalse();assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        // 核对change引用证据During读取与预期一致，检查业务状态或持久化结果是否按约定变化。
        changeCitationDuringRead.set(true);dependency("citation-change-during-snapshot-withheld",session,customer);assertThat(changeCitationDuringRead).isFalse();assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        // 提交问答或导购请求并检查返回事件，验证发布的配置对真实生成生效。
        answer("next-answer-uses-coherent-new-policy-and-citation-one",session,customer,1);citation(admin,2,3);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('similarityThreshold',1.1,'bm25TopK',2,'knnTopK',7) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 核对聊天与预期一致，检查业务状态或持久化结果是否按约定变化。
        beforeModel=CHAT.get()+EMBEDDING.get();beforeRoutes=routeFacts.size();call("bad-group-withheld","GET",SETTINGS,admin,null,503);dependency("bad-group-stops-before-model",session,customer);assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('similarityThreshold',0.5,'bm25TopK',2,'knnTopK',7) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 直接改变知识源的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id BETWEEN 998201 AND 998212");
        // 保存导购会话，供后续步骤读取、传递或核对本次业务结果。
        var guideSession=session(customer);preferences(guideSession,customer);changeGroupDuringGuide.set(true);
        // 核对 JSON 中的消息标识，确认实际业务数据符合本场景的期望值。
        var guideLow=guide(guideSession,customer,3);assertThat(changeGroupDuringGuide).isFalse();String guideMessage=event(guideLow,"accepted").path("messageId").asText();var originalGuide=message(history("guide-low-policy-history",guideSession,customer),guideMessage).deepCopy();
        // 核对消息与预期一致，检查业务状态或持久化结果是否按约定变化。
        guide(guideSession,customer,0);assertThat(message(history("guide-old-history-after-raised-policy",guideSession,customer),guideMessage)).isEqualTo(originalGuide);assertThat(message(history("normal-old-ten-history-after-source-disable",session,customer),tenMessage)).isEqualTo(oldTen);
        // 断言数据库事实：查询聊天消息的实际数据，供接口结果或业务状态断言使用。
        int models=CHAT.get()+EMBEDDING.get();String trace=jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?",String.class,guideMessage);assertThat(call("old-guide-replay-retains-policy","GET","/assistant/chat/stream/"+trace+"/replay",customer,null,200).body()).isEqualTo(guideLow.body());assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(models);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("unknown-query","GET",SETTINGS+"?key=other",admin,null,400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        for(Object invalid:List.of(Map.of(),Map.of("confirmed",false,"expectedVersion",7,"similarityThreshold",.5,"bm25TopK",2,"knnTopK",7),body(7,"-0.1",2,7),body(7,"1.1",2,7),body(7,"0.1234567",2,7),body(7,"0.5",0,7),body(7,"0.5",2,11),Map.of("confirmed",true,"expectedVersion",7,"similarityThreshold",.5,"bm25TopK",2.0,"knnTopK",7)))call("strict-body-"+requests.size(),"POST",SETTINGS,admin,invalid,400);
        // 保留原始 HTTP 响应，便于检查状态码、响应头或完整事件流。
        raw("decimal-not-rounded-to-six-places",admin,"{\"confirmed\":true,\"expectedVersion\":7,\"similarityThreshold\":0.72000000000000001,\"bm25TopK\":2,\"knnTopK\":7}",400);
        // 保留原始 HTTP 响应，便于检查状态码、响应头或完整事件流。
        raw("duplicate-json",admin,"{\"confirmed\":true,\"expectedVersion\":7,\"similarityThreshold\":0.5,\"bm25TopK\":2,\"knnTopK\":7,\"knnTopK\":3}",400);raw("trailing-json",admin,JSON.writeValueAsString(body(7,"0.5",2,7))+" {}",400);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        call("stale-version","POST",SETTINGS,admin,body(6,"0.5",2,7),409);
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var a=http.sendAsync(build("POST",SETTINGS,admin,body(7,"0.5",3,7)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build("POST",SETTINGS,secondAdmin,body(7,"0.6",2,5)),HttpResponse.BodyHandlers.ofString());var ra=a.get(8,TimeUnit.SECONDS);var rb=b.get(8,TimeUnit.SECONDS);assertThat(List.of(ra.statusCode(),rb.statusCode())).containsExactlyInAnyOrder(200,409);requests.add(Map.of("case","concurrent-policy-publication-a","status",ra.statusCode()));requests.add(Map.of("case","concurrent-policy-publication-b","status",rb.statusCode()));
        // 断言数据库事实：切换数据库故障开关，在指定写入或审计边界触发可控失败。
        var before=sqlSnapshot();jdbc.update("UPDATE synthetic_citation_fault SET enabled=1 WHERE id=1");call("audit-rejection-full-rollback","POST",SETTINGS,admin,body(8,"0.5",2,7),503);assertThat(sqlSnapshot()).usingRecursiveComparison().isEqualTo(before);jdbc.update("UPDATE synthetic_citation_fault SET enabled=0 WHERE id=1");
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 998001)).isEqualTo(1);try{call("same-jwt-actor-role-revoked-read","GET",SETTINGS,admin,null,403);call("same-jwt-actor-role-revoked-publish","POST",SETTINGS,admin,body(8,"0.5",2,7),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 998001);}
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int expected=8;expected<24;expected++)publish(admin,expected,"0.5",1+expected%10,1+(expected+3)%10);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        var last=data(call("bounded-history-final","GET",SETTINGS,admin,null,200));assertThat(last.path("history").size()).isEqualTo(20);assertThat(last.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY)).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='KNOWLEDGE_RETRIEVAL_SETTINGS'",Integer.class)).isEqualTo(24);
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(PROMPT_COUNTS).containsExactly(5,10,7,1,10,1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(37);
        // 把normal提示词Evidence计数、导购引用证据计数、cosineFixture写入校验报告，供统一验收核对。
        facts.put("normalPromptEvidenceCounts",List.copyOf(PROMPT_COUNTS));facts.put("guideCitationCounts",List.of(3,0));facts.put("cosineFixture",.6);facts.put("elasticRawScoreFixture",.8);facts.put("combinedConfigurationRacesWithheld",2);facts.put("configurationFailuresAddModelCalls",0);facts.put("historyAndReplayPreserved",true);facts.put("inflightNormalAndGuideSnapshotsPreserved",true);facts.put("persistedCitations",37);facts.put("versions",24);facts.put("auditRows",24);facts.put("chatHttp",CHAT.get());facts.put("embeddingHttp",EMBEDDING.get());completed=true;
    }
    // 在实际检索端口安装观测探针，记录已发布策略采用的检索路径和数量。
    void installObservers(){
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        org.mockito.Mockito.doAnswer(inv->{Object page=inv.callRealMethod();var q=(com.example.smartmall.search.domain.KnowledgeSearchQuery)inv.getArgument(1);var p=(com.example.smartmall.search.domain.KnowledgeSearchPage)page;routeFacts.add(Map.of("route",q.retriever().name(),"limit",q.limit(),"hits",p.items().size()));if(q.productId()!=null && q.vectorQuery() && changeGroupDuringGuide.compareAndSet(true,false))CompletableFuture.runAsync(()->{try{publish(adminToken,6,"0.7",2,7);}catch(Exception e){throw new CompletionException(e);}}).get(8,TimeUnit.SECONDS);return page;}).when(searchStore).search(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        org.mockito.Mockito.doAnswer(inv->{Object value=inv.callRealMethod();if(changeGroupDuringRead.compareAndSet(true,false))CompletableFuture.runAsync(()->{try{publish(adminToken,5,"0.5",2,7);}catch(Exception e){throw new CompletionException(e);}}).get(8,TimeUnit.SECONDS);return value;}).when(policyRepository).active();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        org.mockito.Mockito.doAnswer(inv->{Object value=inv.callRealMethod();if(changeCitationDuringRead.compareAndSet(true,false))CompletableFuture.runAsync(()->{try{citation(adminToken,1,1);}catch(Exception e){throw new CompletionException(e);}}).get(8,TimeUnit.SECONDS);return value;}).when(citationRepository).active();
    }
    // 核对真实检索路径与候选数，确认检索策略已经进入执行链路。
    void checkRoutes(int bm25,int knn){assertThat(routeFacts.subList(routeFacts.size()-2,routeFacts.size())).containsExactlyInAnyOrder(Map.of("route","BM25","limit",bm25,"hits",bm25),Map.of("route","KNN","limit",knn,"hits",knn));}
    // 通过配置入口调整或读取引用上限，验证回答引用和持久化快照一致。
    void citation(String admin,int version,int count)throws Exception{call("publish-citation-v"+(version+1),"POST","/admin/platform/answer-citation-settings",admin,Map.of("confirmed",true,"expectedVersion",version,"maxCitations",count),200);}
    // 验证检索门槛未通过时拒绝形成回答，避免无可靠证据触发模型。
    void refused(String name,String session,String token)throws Exception{int before=CHAT.get();var r=call(name,"POST","/assistant/chat/stream",token,chat(session),200);assertThat(r.body()).contains("RAG_NO_EVIDENCE");assertThat(events(r,"citation")).isEmpty();assertThat(events(r,"done")).isEmpty();assertThat(CHAT.get()).isEqualTo(before);}
    // 切换或检查检索依赖的故障状态，验证系统按安全策略拒绝。
    void dependency(String name,String session,String token)throws Exception{var r=call(name,"POST","/assistant/chat/stream",token,chat(session),200);assertThat(r.body()).contains("RAG_DEPENDENCY_UNAVAILABLE");assertThat(events(r,"citation")).isEmpty();assertThat(events(r,"done")).isEmpty();}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    Map<String,Object> body(int version,String score,int bm25,int knn){return Map.of("confirmed",true,"expectedVersion",version,"similarityThreshold",new BigDecimal(score),"bm25TopK",bm25,"knnTopK",knn);}
    // 通过管理接口发布设置或知识版本，并校验发布动作的版本与权限。
    void publish(String admin,int version,String score,int bm25,int knn)throws Exception{var r=call("publish-policy-v"+(version+1),"POST",SETTINGS,admin,body(version,score,bm25,knn),200);assertThat(data(r).path("version").asInt()).isEqualTo(version+1);var audit=jdbc.queryForMap("SELECT actor_user_id,trace_id FROM sys_audit_log WHERE target_type='KNOWLEDGE_RETRIEVAL_SETTINGS' ORDER BY created_at DESC,id DESC LIMIT 1");assertThat(audit.get("actor_user_id").toString()).isEqualTo("998001");assertThat(audit.get("trace_id")).isEqualTo(JSON.readTree(r.body()).path("traceId").asText());}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,Map.of("account","citation_settings_"+n,"password",PASSWORD),200)).path("accessToken").asText();}
    // 封装会话夹具的业务调用与数据读取，供场景组合真实接口并检查响应。
    String session(String token)throws Exception{return data(call("create-session","POST","/assistant/sessions",token,Map.of(),201)).path("sessionId").asText();}
    // 调用或构造聊天路径，验证模型响应、预算或配置在真实调用中的行为。
    Map<String,Object> chat(String session){return Map.of("sessionId",session,"message","退货政策");}
    // 提交问答或导购请求并检查返回事件，验证发布的配置对真实生成生效。
    HttpResponse<String> answer(String name,String session,String token,int expected)throws Exception {var r=call(name,"POST","/assistant/chat/stream",token,chat(session),200);assertAnswer(r,expected);return r;}
    // 检查流式回答、引用与持久化记录，确认生成结果满足本场景要求。
    void assertAnswer(HttpResponse<String> response,int expected)throws Exception {
        // 断言events为空，确认无匹配数据或不应暴露业务结果。
        assertThat(events(response,"error")).isEmpty();assertThat(events(response,"done")).hasSize(1);assertThat(events(response,"citation")).hasSize(expected);
        // 断言数据库事实：统计消息引用快照、聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        String message=event(response,"accepted").path("messageId").asText();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m ON m.id=c.message_id WHERE m.message_no=?",Integer.class,message)).isEqualTo(expected);
        // 断言数据库事实：查询聊天消息、AI 调用链路的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT t.evidence_count FROM ai_trace t JOIN ai_chat_message m ON m.id=t.assistant_message_id WHERE m.message_no=?",Integer.class,message)).isEqualTo(expected);
        // 断言数据库事实：统计聊天消息、AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit h JOIN ai_trace t ON t.id=h.trace_pk JOIN ai_chat_message m ON m.id=t.assistant_message_id WHERE m.message_no=?",Integer.class,message)).isEqualTo(expected);
    }
    // 封装preferences的业务调用与数据读取，供场景组合真实接口并检查响应。
    void preferences(String session,String token)throws Exception {var state=data(call("guide-state","GET","/assistant/sessions/"+session+"/guide-state",token,null,200));var body=new LinkedHashMap<String,Object>();body.put("guideSlots",Map.of("categoryId","998101","budgetMin",80,"budgetMax",120,"scenario","commute","onlyInStock",true));if(state.hasNonNull("revision"))body.put("expectedRevision",state.path("revision").asText());call("confirm-guide-preferences","PUT","/assistant/sessions/"+session+"/guide-state",token,body,200);}
    // 封装导购的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> guide(String session,String token,int limit)throws Exception {var state=data(call("guide-state-before-turn","GET","/assistant/sessions/"+session+"/guide-state",token,null,200));var input=Map.of("sessionId",session,"message","推荐耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state.path("revision").asText()));var response=call("guide-answer-cap-"+limit,"POST","/assistant/chat/stream",token,input,200);assertAnswer(response,limit);assertThat(event(response,"done").path("guide").path("outcome").asText()).isEqualTo("CANDIDATES");return response;}
    // 封装历史的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode history(String name,String session,String token)throws Exception{return data(call(name,"GET","/assistant/sessions/"+session+"/messages?limit=100",token,null,200)).path("items");}
    // 封装消息的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode message(JsonNode history,String id){for(JsonNode value:history)if(value.path("messageId").asText().equals(id))return value;throw new AssertionError("Expected historical message missing.");}
    // 解析流式响应中的事件，验证真实 SSE 输出的内容和顺序。
    List<JsonNode> events(HttpResponse<String> response,String type)throws Exception {var values=new ArrayList<JsonNode>();String name="";for(String line:response.body().lines().toList()){if(line.startsWith("event:"))name=line.substring(6).strip();else if(line.startsWith("data:")&&name.equals(type))values.add(JSON.readTree(line.substring(5).strip()));}return values;}
    // 从 SSE 结果提取指定事件的数据，以便校验协议载荷。
    JsonNode event(HttpResponse<String> response,String type)throws Exception{return events(response,type).getFirst();}
    // 读取数据库中的模型链路、消息或引用事实，检查被拒请求没有额外写入。
    Object sqlSnapshot(){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",KEY),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type='KNOWLEDGE_RETRIEVAL_SETTINGS' ORDER BY id"));}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 按指定故障计划构造测试配置或依赖，使工作进程使用独立且可控的运行参数。
    HttpRequest build(String method,String path,String token,Object body)throws Exception {var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20)).header("Origin",ORIGIN);if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int expected)throws Exception {var response=http.send(build(method,path,token,body),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(expected);if(path.startsWith("/admin/")&&expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(!path.equals("/auth/login"))assertThat(response.body()).doesNotContain(PASSWORD,"jdbc:","SQLSTATE","value_cipher","value_json","synthetic citation audit rejected");return response;}
    // 保留原始 HTTP 响应，便于检查状态码、响应头或完整事件流。
    void raw(String name,String token,String body,int expected)throws Exception {var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+SETTINGS)).header("Authorization","Bearer "+token).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();var response=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(expected);}
    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    @AfterEach void archive()throws Exception {var out=Path.of("target/gates/knowledge-retrieval-settings-actor-final-authority-http.json");Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"routeObservations",routeFacts,"scope","Real HTTP/current RBAC/settings/MySQL/Redis/ES/IK/RAG/guide with production local synthetic Chat and Embedding clients; manual knowledge/catalog/index fixtures; store/repository spies delegate real SQL and ES, only adding observation/publication barriers","limitations","No upload/parser/publisher worker coverage in this scenario, no real provider or semantic quality/capacity/UI acceptance; replay/history and configuration snapshots checked separately."));}
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures()throws Exception {
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(int n=1;n<=4;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic citations','ACTIVE')",998000+n,"citation_settings_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",998000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));}
        // Use the migrated ACTIVE SHOPPING_RAG template unchanged.
        // 插入品牌、商品分类、仓库夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (998101,'CITATION-CATEGORY','Headphones')");jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (998102,'CITATION-BRAND','Synthetic')");jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (998103,'CITATION-WAREHOUSE','Synthetic','ENABLED')");
        // 创建商品契约，保存本步骤需要的状态或隔离测试对象。
        var productContract=products.provision();var productStore=new ElasticsearchProductIndexStore(es);
        // 插入仓库库存、SKU、商品夹具，建立本场景需要的关联关系和初始状态。
        for(int n=1;n<=3;n++){long id=998110+n,sku=id*10;jdbc.update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,created_by,updated_by) VALUES (?,?,998101,998102,'Synthetic headphones','ON_SALE',998001,998001)",id,"CITATION-P-"+n);jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT(),UNHEX(SHA2('{}',256)),100,'ENABLED')",sku,id,"CITATION-S-"+n);jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (?,998103,?,5,0)",sku+1,sku);
            // 写入具有合成向量和明确 SKU 属性的真实索引文档，供召回与硬过滤测试。
            productStore.upsert(productContract,new ProductIndexDocument(""+id,"CITATION-P-"+n,"Synthetic headphones","",List.of(),"Synthetic","998102","Synthetic","998101",List.of("998101"),List.of(),List.of(new ProductIndexDocument.SkuSummary(""+sku,"default",new BigDecimal("100"),Map.of())),new BigDecimal("100"),new BigDecimal("100"),true,"ON_SALE",0,LocalDateTime.of(2026,10,30,0,0),List.of(1.0,0.0)));}
        // 为测试搜索索引设置读取别名，使真实检索查询当前准备的文档。
        products.switchReadAlias(null);
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        var contract=knowledge.provision();var store=new ElasticsearchKnowledgeIndexStore(es);var documents=new ArrayList<KnowledgeIndexDocument>();
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=15;n++){long source=998200+n,version=998300+n,chunk=998400+n;Long product=n<=12?null:998110L+n-12;String content=n<=12?"退货政策 Synthetic policy "+n:"Synthetic headphones 适合commute，采用柔软头梁。";
            // 插入知识源、知识版本、知识分块夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,product_id,source_type,title,status,created_by) VALUES (?,?,?,'PRODUCT_SPEC','Synthetic citation source','ENABLED',998001)",source,"CITATION-K-"+n,product);jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",version,source,content,content);jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (?,?,?,1,?,1,1,UNHEX(SHA2(?,256)),'INDEXED')",chunk,source,version,version+":1",content);
            // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
            documents.add(new KnowledgeIndexDocument(""+source,""+version,product==null?null:product.toString(),1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0)));}
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var document:documents){var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);}knowledge.ensureReadAlias(contract.physicalIndexName());
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("CREATE TABLE synthetic_citation_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_citation_fault VALUES (1,0)");jdbc.execute("CREATE TRIGGER synthetic_citation_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='KNOWLEDGE_RETRIEVAL_SETTINGS' AND (SELECT enabled FROM synthetic_citation_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic citation audit rejected'; END IF; END");
    }
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try {var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/embeddings",e->{try(e){var input=JSON.readTree(e.getRequestBody()).path("input");EMBEDDING.incrementAndGet();var data=new ArrayList<Map<String,Object>>();for(int i=0;i<input.size();i++)data.add(Map.of("index",i,"embedding",VECTOR.get()));byte[] out=JSON.writeValueAsBytes(Map.of("data",data));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,out.length);e.getResponseBody().write(out);}});
        // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHAT.incrementAndGet();int count=0;for(var message:request.path("messages"))count+=message.path("content").asText().lines().filter(l->l.startsWith("- source=")).count();PROMPT_COUNTS.add(count);if(HOLD.get()){entered.countDown();try {release.await(8,TimeUnit.SECONDS);}catch(InterruptedException failure){Thread.currentThread().interrupt();}}String frame="data: "+JSON.writeValueAsString(Map.of("choices",List.of(Map.of("delta",Map.of("content","Synthetic cited answer.")))))+"\n\ndata: [DONE]\n\n";e.getResponseHeaders().set("Content-Type","text/event-stream");e.sendResponseHeaders(200,0);e.getResponseBody().write(frame.getBytes(StandardCharsets.UTF_8));}});server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception failure){throw new ExceptionInInitializerError(failure);}}
}
