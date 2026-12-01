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
        // This long business journey shares one synthetic peer; quota behavior has its own HTTP/Redis gate.
        "smart-mall.rag.request-rate.guest-requests-per-hour=1000","smart-mall.rag.request-rate.user-requests-per-hour=2000",
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=guide-shopping-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=5s","smart-mall.rag.stream.timeout=10s",
        "smart-mall.embedding.request-timeout=2s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证确认后的偏好缩小真实候选范围，并在轮次上限停止追问。
class GuideShoppingJourneyHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();static final String ORIGIN="http://localhost:5173";
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger EMBEDDING=new AtomicInteger(),CHAT=new AtomicInteger();
    // 定义MODE场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> MODE=new AtomicReference<>("SUCCESS");
    // 定义提取提示词场景常量，为后续业务输入与断言提供稳定基准。
    static final String EXTRACTION_PROMPT="Extract only explicit current-message guide slots.";
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicInteger EXTRACTIONS=new AtomicInteger();static final AtomicBoolean EXTRACTION_REQUESTS_VALID=new AtomicBoolean(true);
    // 定义提取消息场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> EXTRACTION_MESSAGE=new AtomicReference<>(),EXTRACTION_OUTPUT=new AtomicReference<>();
    // 建立同步信号，控制并发请求在目标业务边界进入和释放。
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withCommand("--log-bin-trust-function-creators=1").withDatabaseName("smart_mall_guide_shopping_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 启动隔离的搜索服务容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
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
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired ElasticsearchClient es;@Autowired ProductSearchIndexProvisioner indexes;@Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();final List<Map<String,Object>> observations=Collections.synchronizedList(new ArrayList<>());
    // 停止本地模拟模型服务并关闭它的线程池。
    @AfterAll static void closeModel(){release.countDown();MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证确认后的偏好缩小真实候选范围，并在轮次上限停止追问。
    void confirmedPreferencesNarrowRealCandidatesAndQuestionsStopAtTheRoundLimit()throws Exception{
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();var contract=indexes.provision();var writer=new ElasticsearchProductIndexStore(es);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=25;n++)writer.upsert(contract,document(n));indexes.switchReadAlias(null);
        // 保存当前会话夹具，供后续步骤读取、传递或核对本次业务结果。
        var s=session();slots(s,Map.of());
        // 核对 JSON 中的outcome / questions，确认实际业务数据符合本场景的期望值。
        var first=turn(s);var p=plan(first);assertThat(p.path("outcome").asText()).isEqualTo("CLARIFY");assertThat(p.path("questions").size()).isBetween(1,2);
        // 核对 JSON 中的查询Performed，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("queryPerformed").asBoolean()).isFalse();assertThat(EMBEDDING.get()).isZero();assertThat(CHAT.get()).isEqualTo(1);
        // 显式替换会话导购槽位，取得下一轮可使用的修订号。
        slots(s,Map.of("categoryId","933001"));
        // 核对 JSON 中的检索候选证据数量 / outcome，确认实际业务数据符合本场景的期望值。
        p=plan(turn(s));assertThat(p.path("candidateCount").asInt()).isEqualTo(25);assertThat(p.path("outcome").asText()).isEqualTo("CLARIFY");
        // 核对 JSON 中的检索候选证据数量 / reason，确认实际业务数据符合本场景的期望值。
        slots(s,narrow(false,"black"));p=plan(turn(s,"预算80到120元，通勤"));assertThat(p.path("candidateCount").asInt()).isGreaterThan(20);assertThat(p.path("reason").asText()).isEqualTo("NEEDS_NARROWING");
        // 准备可引用知识及检索别名，为导购回答提供真实索引证据。
        knowledgeFixtures();slots(s,narrow(true,"black"));var ready=turn(s);p=plan(ready);
        // 核对 JSON 中的outcome / 检索候选证据数量，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(p.path("candidateCount").asInt()).isEqualTo(3);
        // 核对 JSON 中的商品检索存储 / questions / 索引Stale，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("products").size()).isEqualTo(3);assertThat(p.path("questions").size()).isZero();assertThat(p.path("indexStale").asBoolean()).isTrue();
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=0;n<3;n++){
            // 调用场景业务接口并保存结果供后续验证。
            var card=p.path("products").get(n);long product=933101+n;
            // 核对 JSON 中的商品 / 业务标识，确认实际业务数据符合本场景的期望值。
            assertThat(card.path("product").path("id").asText()).isEqualTo(Long.toString(product));
            // 核对 JSON 中的商品 / defaultSku标识，确认实际业务数据符合本场景的期望值。
            assertThat(card.path("product").path("defaultSkuId").asText()).isEqualTo(Long.toString(product*10+2));
            // 核对 JSON 中的matchingPrice，确认实际业务数据符合本场景的期望值。
            assertThat(card.path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        }
        // 核对 JSON 中的商品检索存储 / recommendation / reason，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("products").get(0).path("recommendation").path("reason").asText()).isEqualTo("EXACT_PRODUCT_QUOTE");
        // 核对 JSON 中的商品检索存储 / recommendation / quote，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("products").get(0).path("recommendation").path("quote").asText()).isEqualTo("Synthetic guide headphones 适合commute，采用柔软头梁。");
        // 核对 JSON 中的assessment / scenarioMatches / 业务状态快照，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("assessment").path("scenarioMatches").get(0).path("state").asText()).isEqualTo("AVAILABLE");
        // 核对 JSON 中的商品检索存储 / recommendation / reason，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("products").get(1).path("recommendation").path("reason").asText()).isEqualTo("NO_PRODUCT_EVIDENCE");
        // 核对 JSON 中的商品检索存储 / recommendation / reason，确认实际业务数据符合本场景的期望值。
        assertThat(p.path("products").get(2).path("recommendation").path("reason").asText()).isEqualTo("INVALID_EVIDENCE");
        // 核对events的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(events(ready)).containsExactly("accepted","status","retrieval","status","token","citation","done");
        // 核对聊天与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(CHAT.get()).isEqualTo(3);assertThat(EMBEDDING.get()).isEqualTo(6);
        // 核对重放与预期一致，检查业务状态或持久化结果是否按约定变化。
        var replay=rawTurn(s,lastBody,200);assertThat(replay.body()).isEqualTo(ready.body());assertThat(CHAT.get()).isEqualTo(3);assertThat(EMBEDDING.get()).isEqualTo(6);
        // 核对 JSON 中的outcome / reason / questions，确认实际业务数据符合本场景的期望值。
        slots(s,narrow(true,"green"));p=plan(turn(s));assertThat(p.path("outcome").asText()).isEqualTo("SEARCH_FALLBACK");assertThat(p.path("reason").asText()).isEqualTo("ROUND_LIMIT");assertThat(p.path("questions").size()).isZero();
        // 核对聊天与预期一致，检查业务状态或持久化结果是否按约定变化。
        rawTurn(s,body(s),409);assertThat(CHAT.get()).isEqualTo(3);assertThat(EMBEDDING.get()).isEqualTo(7);
        // 断言数据库事实：统计聊天会话、聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=?",Integer.class,s.no())).isEqualTo(10);
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        // 断言数据库事实：查询消息引用快照的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT chunk_id FROM ai_message_citation",Long.class)).isEqualTo(933401);
        // 断言数据库事实：查询消息引用快照的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT product_id FROM ai_message_citation",Long.class)).isEqualTo(933101);
        // 断言数据库事实：统计AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE evidence_count=1",Integer.class)).isEqualTo(1);
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message WHERE JSON_EXTRACT(metadata_json,'$.guidePlan.outcome')='CANDIDATES'",Integer.class)).isEqualTo(1);
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var generatedHistory=call("generated-plans-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200);
        // 核对 JSON 中的业务数据节点 / 业务明细，确认实际业务数据符合本场景的期望值。
        var history=JSON.readTree(generatedHistory.body()).path("data").path("items");assertThat(history.size()).isEqualTo(10);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=0;n<10;n++){
            // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
            assertThat(history.get(n).path("guidePlanState").asText()).isEqualTo(n%2==0?"NONE":"AVAILABLE");
            // 核对 JSON 中的导购计划历史 / 导购计划 / 导购轮次，确认实际业务数据符合本场景的期望值。
            if(n%2==1){assertThat(history.get(n).path("guidePlanHistorical").asBoolean()).isTrue();assertThat(history.get(n).path("guidePlan").path("guideRound").asInt()).isEqualTo(n/2+1);}
        }
        // 核对 JSON 中的导购计划 / 商品检索存储，确认实际业务数据符合本场景的期望值。
        assertThat(history.get(7).path("guidePlan").path("products").size()).isEqualTo(3);
        // 核对generated历史的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(generatedHistory.body()).contains("\"matchingPrice\":100.00").doesNotContain("guideSlots","metadata_json");
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(state(s).path("guideRound").asInt()).isEqualTo(5);assertThat(EMBEDDING.get()).isEqualTo(7);assertThat(CHAT.get()).isEqualTo(3);

        // 核对 JSON 中的citations，确认实际业务数据符合本场景的期望值。
        assertThat(history.get(7).path("citations").size()).isEqualTo(1);
        // 保存atomic，供后续步骤读取、传递或核对本次业务结果。
        var atomic=session();slots(atomic,narrow(true,"black"));
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("CREATE TRIGGER guide_citation_failure BEFORE INSERT ON ai_message_citation FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic guide citation failure'");
        // 保存回滚后的结果，供后续步骤读取、传递或核对本次业务结果。
        HttpResponse<String> rolledBack;
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        try{rolledBack=turn(atomic);}finally{jdbc.execute("DROP TRIGGER guide_citation_failure");}
        // 核对events的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(events(rolledBack)).contains("error").doesNotContain("token","citation","done");
        // 保存rolledBack消息，供后续步骤读取、传递或核对本次业务结果。
        String rolledBackMessage=rolledBack.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
        // 断言数据库事实：读取聊天消息的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?",String.class,rolledBackMessage)).isEqualTo("FAILED");
        // 断言数据库事实：查询聊天消息的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT JSON_EXTRACT(metadata_json,'$.guidePlan') IS NULL FROM ai_chat_message WHERE message_no=?",Boolean.class,rolledBackMessage)).isTrue();
        // 断言数据库事实：统计聊天消息、AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE assistant_message_id=(SELECT id FROM ai_chat_message WHERE message_no=?)",Integer.class,rolledBackMessage)).isZero();
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        // 直接改变知识源的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id=933201");
        // 调用场景业务接口并保存结果供后续验证。
        int beforeHistoryEmbedding=EMBEDDING.get();
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var historicalAgain=JSON.readTree(call("disabled-source-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        assertThat(historicalAgain.get(7).path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(EMBEDDING.get()).isEqualTo(beforeHistoryEmbedding);
        // 直接改变聊天消息的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_message SET metadata_json=JSON_SET(metadata_json,'$.guidePlan.products[0].recommendation.quote','Synthetic corrupted excerpt') WHERE message_no=?",ready.headers().firstValue("X-Assistant-Message-Id").orElseThrow());
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var corruptHistory=JSON.readTree(call("citation-mismatch-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        // 核对 JSON 中的导购计划状态 / citations，确认实际业务数据符合本场景的期望值。
        assertThat(corruptHistory.get(7).path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(corruptHistory.get(7).path("citations").size()).isEqualTo(1);

        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var fault=session();slots(fault,narrow(true,"black"));var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 保存失败，供后续步骤读取、传递或核对本次业务结果。
        HttpResponse<String> failed;
        // 核对events的数量、字段或状态约束，验证当前场景的业务结果。
        try{failed=turn(fault);assertThat(events(failed)).contains("error").doesNotContain("done");assertThat(failed.body()).contains("GUIDE_DEPENDENCY_UNAVAILABLE");}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        // 核对错误重放与预期一致，检查业务状态或持久化结果是否按约定变化。
        int afterFailure=EMBEDDING.get();var errorReplay=rawTurn(fault,lastBody,200);assertThat(errorReplay.body()).isEqualTo(failed.body());assertThat(EMBEDDING.get()).isEqualTo(afterFailure);
        // 核对 JSON 中的检索候选证据数量，确认实际业务数据符合本场景的期望值。
        var recovered=plan(turn(fault));assertThat(recovered.path("candidateCount").asInt()).isEqualTo(3);
        // 核对 JSON 中的商品检索存储 / recommendation / reason，确认实际业务数据符合本场景的期望值。
        assertThat(recovered.path("products").get(0).path("recommendation").path("reason").asText()).isEqualTo("NO_PRODUCT_EVIDENCE");
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        // 保存bad，供后续步骤读取、传递或核对本次业务结果。
        var bad=session();var partial=narrow(true,"black");partial.remove("scenario");slots(bad,partial);MODE.set("BAD");var invalid=plan(turn(bad,"headphones"));MODE.set("SUCCESS");
        // 核对 JSON 中的reason / questions，确认实际业务数据符合本场景的期望值。
        assertThat(invalid.path("reason").asText()).isEqualTo("INVALID_OUTPUT");assertThat(invalid.path("questions").size()).isZero();
        // 核对 JSON 中的ordinarySearch / 业务状态快照，确认实际业务数据符合本场景的期望值。
        var ordinary=invalid.path("ordinarySearch");assertThat(ordinary.path("state").asText()).isEqualTo("EXECUTED");
        // 核对 JSON 中的检索候选证据数量 / 记录数量Scope，确认实际业务数据符合本场景的期望值。
        assertThat(ordinary.path("candidateCount").asInt()).isEqualTo(3);assertThat(ordinary.path("countScope").asText()).isEqualTo("REVALIDATED_BM25_TOP_100_WINDOW");
        // 核对 JSON 中的filtered / 商品检索存储，确认实际业务数据符合本场景的期望值。
        assertThat(ordinary.path("filtered").asBoolean()).isTrue();assertThat(ordinary.path("products").size()).isEqualTo(3);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=0;n<3;n++){
            // 核对 JSON 中的商品检索存储 / 商品 / 业务标识，确认实际业务数据符合本场景的期望值。
            var product=ordinary.path("products").get(n);assertThat(product.path("product").path("id").asText()).isEqualTo(""+(933101+n));
            // 核对 JSON 中的商品 / defaultSku标识，确认实际业务数据符合本场景的期望值。
            assertThat(product.path("product").path("defaultSkuId").asText()).isEqualTo(""+((933101+n)*10+2));
            // 核对 JSON 中的matchingPrice，确认实际业务数据符合本场景的期望值。
            assertThat(product.path("matchingPrice").decimalValue()).isEqualByComparingTo("100");assertThat(product.hasNonNull("recommendation")).isFalse();
        }
        // 调用场景业务接口并保存结果供后续验证。
        int beforeFallbackEmbedding=EMBEDDING.get();
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var fallbackHistory=JSON.readTree(call("ordinary-search-history","GET","/assistant/sessions/"+bad.no()+"/messages?limit=100",bad.cookie(),null,200).body()).path("data").path("items");
        // 核对 JSON 中的导购计划 / ordinarySearch / 商品检索存储，确认实际业务数据符合本场景的期望值。
        assertThat(fallbackHistory.get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(fallbackHistory.get(1).path("guidePlan").path("ordinarySearch").path("products").size()).isEqualTo(3);
        // 核对向量生成与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);
        // 直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        var missing=session();slots(missing,Map.of());int before=CHAT.get();jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE template_code='GUIDE_FOLLOW_UP'");
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        var noPrompt=plan(turn(missing,"headphones"));assertThat(noPrompt.path("reason").asText()).isEqualTo("PROMPT_UNAVAILABLE");
        // 核对 JSON 中的检索候选证据数量 / ordinarySearch / 商品检索存储，确认实际业务数据符合本场景的期望值。
        assertThat(noPrompt.path("ordinarySearch").path("candidateCount").asInt()).isEqualTo(25);assertThat(noPrompt.path("ordinarySearch").path("products").size()).isEqualTo(10);
        // 断言数据库事实：直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);assertThat(CHAT.get()).isEqualTo(before);jdbc.update("UPDATE ai_prompt_template SET status='ENABLED' WHERE template_code='GUIDE_FOLLOW_UP'");
        // 直接改变提示词版本的测试状态，构造并发修改、过期或业务前提变化。
        var corrupt=session();slots(corrupt,Map.of());jdbc.update("UPDATE ai_prompt_version SET content_hash=UNHEX(REPEAT('00',32)) WHERE id=933007");
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        assertThat(plan(turn(corrupt)).path("reason").asText()).isEqualTo("PROMPT_UNAVAILABLE");assertThat(CHAT.get()).isEqualTo(before);
        // 直接改变提示词版本的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_version SET content_hash=UNHEX(SHA2(content,256)) WHERE id=933007");
        // 直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
        var stale=session();slots(stale,narrow(true,"black"));int beforeEmbedding=EMBEDDING.get();jdbc.update("UPDATE mall_category SET status='DISABLED' WHERE id=933001");
        // 核对events的数量、字段或状态约束，验证当前场景的业务结果。
        var invalidCatalog=turn(stale);assertThat(events(invalidCatalog)).contains("error").doesNotContain("done");assertThat(invalidCatalog.body()).contains("GUIDE_PREFERENCES_STALE");
        // 断言数据库事实：直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
        assertThat(EMBEDDING.get()).isEqualTo(beforeEmbedding);jdbc.update("UPDATE mall_category SET status='ENABLED' WHERE id=933001");
        // 调用场景业务接口并保存结果供后续验证。
        var scoped=session();slots(scoped,narrow(true,"black"));var unsupported=new LinkedHashMap<String,Object>(body(scoped));unsupported.put("constraints","Unconfirmed client conditions");
        // 核对 JSON 中的reason / ordinarySearch / 业务状态快照，确认实际业务数据符合本场景的期望值。
        var unsupportedPlan=plan(rawTurn(scoped,unsupported,200));assertThat(unsupportedPlan.path("reason").asText()).isEqualTo("UNSUPPORTED_REQUEST_SCOPE");assertThat(unsupportedPlan.path("ordinarySearch").path("state").asText()).isEqualTo("NOT_EXECUTED");assertThat(EMBEDDING.get()).isEqualTo(beforeEmbedding);

        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var fallbackFault=session();slots(fallbackFault,Map.of());MODE.set("BAD");docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 核对 JSON 中的ordinarySearch / 业务状态快照，确认实际业务数据符合本场景的期望值。
            var unavailable=plan(turn(fallbackFault,"headphones"));assertThat(unavailable.path("ordinarySearch").path("state").asText()).isEqualTo("UNAVAILABLE");
            // 核对 JSON 中的reason / ordinarySearch / 商品检索存储，确认实际业务数据符合本场景的期望值。
            assertThat(unavailable.path("ordinarySearch").path("reason").asText()).isEqualTo("DEPENDENCY_UNAVAILABLE");assertThat(unavailable.path("ordinarySearch").path("products").size()).isZero();
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        }finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        // 核对 JSON 中的ordinarySearch / 业务状态快照，确认实际业务数据符合本场景的期望值。
        var searchRecovered=plan(turn(fallbackFault,"headphones"));assertThat(searchRecovered.path("ordinarySearch").path("state").asText()).isEqualTo("EXECUTED");
        // 核对 JSON 中的ordinarySearch / 检索候选证据数量，确认实际业务数据符合本场景的期望值。
        assertThat(searchRecovered.path("ordinarySearch").path("candidateCount").asInt()).isEqualTo(25);assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);MODE.set("SUCCESS");
        // 保存long查询，供后续步骤读取、传递或核对本次业务结果。
        var longQuery=session();slots(longQuery,narrow(true,"black"));
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        var unsupportedQuery=plan(turn(longQuery,"x".repeat(201)));assertThat(unsupportedQuery.path("reason").asText()).isEqualTo("UNSUPPORTED_QUERY_LENGTH");
        // 核对 JSON 中的ordinarySearch / 业务状态快照，确认实际业务数据符合本场景的期望值。
        assertThat(unsupportedQuery.path("ordinarySearch").path("state").asText()).isEqualTo("NOT_EXECUTED");assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);

        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var reset=session();slots(reset,Map.of());MODE.set("STALL");var executor=Executors.newSingleThreadExecutor();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            var work=executor.submit(()->turn(reset));assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
            // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            call("reset-during-followup","POST","/assistant/sessions/"+reset.no()+"/guide-state/reset",reset.cookie(),Map.of("expectedRevision",state(reset).path("revision").asText()),200);
            // 核对events的数量、字段或状态约束，验证当前场景的业务结果。
            release.countDown();var cancelled=work.get();assertThat(events(cancelled)).doesNotContain("done","token");
            // 保存消息，供后续步骤读取、传递或核对本次业务结果。
            String message=cancelled.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
            // 断言数据库事实：读取聊天消息的实际状态，核对生命周期转换和失败回滚。
            assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?",String.class,message)).isEqualTo("CANCELLED");
            // 断言数据库事实：查询聊天消息的实际数据，供接口结果或业务状态断言使用。
            assertThat(jdbc.queryForObject("SELECT JSON_EXTRACT(metadata_json,'$.guidePlan') IS NULL FROM ai_chat_message WHERE message_no=?",Boolean.class,message)).isTrue();
        // 无论场景是否成功都关闭执行器，释放测试线程。
        }finally{release.countDown();executor.shutdownNow();MODE.set("SUCCESS");}
        // 核对提取请求记录有效的数量、字段或状态约束，验证当前场景的业务结果。
        var incremental=incrementalConfirmationJourney();assertThat(EXTRACTION_REQUESTS_VALID.get()).isTrue();
        // 保存assessment，供后续步骤读取、传递或核对本次业务结果。
        var assessment=assessmentJourney();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of("target/gates/guide-explicit-edit-shopping-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Real guide HTTP, MySQL/Redis, ES/IK vector and current SKU facts; local synthetic production Chat/Embedding clients; no business mocks",
                "limitations","Synthetic catalog/alias and provider; questions are model-selected topics with server-rendered text; extractive product evidence only, no generated suitability/ranking reasons, bounded BM25 fallback rather than complete catalog search, UI, production semantic quality or capacity",
                "requests",observations,"facts",Map.of("syntheticProducts",25,"finalMatchingCandidates",3,"embeddingHttpCalls",EMBEDDING.get(),"chatHttpCalls",CHAT.get(),"firstSessionRounds",5,"persistedCitations",jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class),"knowledgeDocuments",5,"atomicCitationRollback",true,"incrementalJourney",incremental,"assessmentJourney",assessment)));
    }
    // 覆盖偏好匹配质量与候选解释，确认系统根据实际商品事实给出导购结果。
    Map<String,Object> assessmentJourney()throws Exception{
        // The matching second SKU changes while the older index price remains 100; comparisons must use current SQL facts.
        // 直接改变SKU的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_sku SET sale_price=110 WHERE id=9331022");
        // 保存合成内容，供后续步骤读取、传递或核对本次业务结果。
        String content="Synthetic guide headphones 不适合commute。";
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,product_id,source_type,title,status,created_by) VALUES (933205,'GUIDE-EVIDENCE-5',933102,'PRODUCT_SPEC','Synthetic negative scenario source','ENABLED',933000)");
        // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (933305,933205,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",content,content);
        // 插入知识分块夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (933405,933205,933305,1,'933305:1',1,1,UNHEX(SHA2(?,256)),'INDEXED')",content);
        // 创建索引契约，保存本步骤需要的状态或隔离测试对象。
        var contract=knowledgeIndexes.provision();var store=new ElasticsearchKnowledgeIndexStore(es);
        // 创建索引文档，保存本步骤需要的状态或隔离测试对象。
        var document=new KnowledgeIndexDocument("933205","933305","933102",1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0));
        // 创建快照，保存本步骤需要的状态或隔离测试对象。
        var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);
        // 保存当前会话夹具，供后续步骤读取、传递或核对本次业务结果。
        var s=session();slots(s,narrow(true,"black"));var response=turn(s);var result=plan(response);var assessment=result.path("assessment");
        // 核对 JSON 中的检索候选证据数量 / 商品检索存储 / matchingPrice，确认实际业务数据符合本场景的期望值。
        assertThat(result.path("candidateCount").asInt()).isEqualTo(3);assertThat(result.path("products").get(1).path("matchingPrice").decimalValue()).isEqualByComparingTo("110");
        // 核对 JSON 中的basis / comparisonScope，确认实际业务数据符合本场景的期望值。
        assertThat(assessment.path("basis").asText()).isEqualTo("CURRENT_CATALOG_SAME_SKU");assertThat(assessment.path("comparisonScope").asText()).isEqualTo("DISPLAYED_MATCHING_SKUS");
        // 核对 JSON 中的specification数量 / constraints / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(assessment.path("constraints").path("specificationCount").asInt()).isEqualTo(1);assertThat(assessment.path("constraints").path("onlyInStock").asBoolean()).isTrue();
        // 核对 JSON 中的scenarioMatches / 业务状态快照 / 引用证据Ordinal，确认实际业务数据符合本场景的期望值。
        var scenarios=assessment.path("scenarioMatches");assertThat(scenarios.get(0).path("state").asText()).isEqualTo("AVAILABLE");assertThat(scenarios.get(0).path("citationOrdinal").asInt()).isEqualTo(1);
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        assertThat(scenarios.get(1).path("reason").asText()).isEqualTo("AMBIGUOUS_SOURCE_STATEMENT");assertThat(scenarios.get(1).hasNonNull("citationOrdinal")).isFalse();
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        assertThat(scenarios.get(2).path("reason").asText()).isEqualTo("NO_PRODUCT_EVIDENCE");
        // 核对 JSON 中的priceComparisons，确认实际业务数据符合本场景的期望值。
        var comparisons=assessment.path("priceComparisons");assertThat(comparisons.size()).isEqualTo(3);
        // 核对 JSON 中的relation / difference，确认实际业务数据符合本场景的期望值。
        assertThat(comparisons.get(0).path("relation").asText()).isEqualTo("LESS");assertThat(comparisons.get(0).path("difference").decimalValue()).isEqualByComparingTo("10");
        // 核对 JSON 中的relation / relation，确认实际业务数据符合本场景的期望值。
        assertThat(comparisons.get(1).path("relation").asText()).isEqualTo("EQUAL");assertThat(comparisons.get(2).path("relation").asText()).isEqualTo("GREATER");
        // 核对HTTP 响应的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(response.body()).contains("低10.00元","高10.00元","场景适配需核对");
        // 核对events与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(events(response).stream().filter("citation"::equals).count()).isEqualTo(2);
        // 调用场景业务接口并保存结果供后续验证。
        int beforeEmbedding=EMBEDDING.get(),beforeChat=CHAT.get();
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var historical=JSON.readTree(call("assessment-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        // 核对 JSON 中的导购计划状态 / 导购计划 / assessment，确认实际业务数据符合本场景的期望值。
        assertThat(historical.path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(historical.path("guidePlan").path("assessment")).isEqualTo(assessment);
        // 核对原始状态内容轮次与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(rawTurn(s,lastBody,200).body()).isEqualTo(response.body());assertThat(EMBEDDING.get()).isEqualTo(beforeEmbedding);assertThat(CHAT.get()).isEqualTo(beforeChat);
        // 保存消息，供后续步骤读取、传递或核对本次业务结果。
        String message=response.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
        // 直接改变聊天消息的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_message SET metadata_json=JSON_SET(metadata_json,'$.guidePlan.assessment.priceComparisons[0].difference',999) WHERE message_no=?",message);
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var damaged=JSON.readTree(call("corrupt-assessment-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        // 核对 JSON 中的导购计划状态 / citations，确认实际业务数据符合本场景的期望值。
        assertThat(damaged.path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(damaged.path("citations").size()).isEqualTo(2);
        // 保存quality，供后续步骤读取、传递或核对本次业务结果。
        var quality=scenarioQualityJourney();
        // 保存explicit，供后续步骤读取、传递或核对本次业务结果。
        var explicit=explicitEditShoppingJourney();
        // 返回Mapof，供调用方继续业务验证。
        return Map.of("currentPrices",List.of(100,110,100),"displayedComparisons",3,"positiveScenarioEvidence",1,"ambiguousScenarioEvidence",1,"missingScenarioEvidence",1,"citations",2,"corruptHistoryFailsClosed",true,"additionalChatCalls",0,"scenarioQuality",quality,"explicitEditJourney",explicit);
    }
    // 在购物流程中显式编辑偏好，核对候选变化与旧修订的失效。
    Map<String,Object> explicitEditShoppingJourney()throws Exception{
        // 核对 JSON 中的检索候选证据数量，确认实际业务数据符合本场景的期望值。
        var s=session();slots(s,narrow(true,"black"));var first=plan(turn(s));assertThat(first.path("candidateCount").asInt()).isEqualTo(3);
        // 调用场景业务接口并保存结果供后续验证。
        var before=state(s);int beforeChat=CHAT.get();var applied=explicitEdit(s,before,"不限库存");
        // 核对 JSON 中的导购轮次 / 导购Slots / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideRound").asInt()).isEqualTo(1);assertThat(applied.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();assertThat(CHAT.get()).isEqualTo(beforeChat);
        // 核对 JSON 中的assessment / constraints / onlyInStock，确认实际业务数据符合本场景的期望值。
        var withOutOfStock=plan(turn(s));assertThat(withOutOfStock.path("candidateCount").asInt()).isEqualTo(4);assertThat(withOutOfStock.path("assessment").path("constraints").path("onlyInStock").asBoolean()).isFalse();
        // 核对 JSON 中的导购轮次 / 导购Slots / specs，确认实际业务数据符合本场景的期望值。
        beforeChat=CHAT.get();applied=explicitEdit(s,state(s),"删除规格「Color」");assertThat(applied.path("guideRound").asInt()).isEqualTo(2);assertThat(applied.path("guideSlots").path("specs").size()).isZero();assertThat(CHAT.get()).isEqualTo(beforeChat);
        // 核对 JSON 中的检索候选证据数量 / outcome，确认实际业务数据符合本场景的期望值。
        var widened=plan(turn(s));assertThat(widened.path("candidateCount").asInt()).isEqualTo(23);assertThat(widened.path("outcome").asText()).isEqualTo("CLARIFY");
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        beforeChat=CHAT.get();applied=explicitEdit(s,state(s),"清空预算，清空场景");assertThat(applied.path("guideRound").asInt()).isEqualTo(3);assertThat(CHAT.get()).isEqualTo(beforeChat);
        // 核对 JSON 中的reason / 检索候选证据数量，确认实际业务数据符合本场景的期望值。
        var missing=plan(turn(s));assertThat(missing.path("reason").asText()).isEqualTo("MISSING_PREFERENCES");assertThat(missing.path("candidateCount").asInt()).isEqualTo(24);
        // 核对 JSON 中的questions / 导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(missing.path("questions").size()).isEqualTo(2);assertThat(state(s).path("guideRound").asInt()).isEqualTo(4);
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var history=JSON.readTree(call("explicit-edits-shopping-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        // 核对 JSON 中的检索候选证据数量 / 导购计划 / 检索候选证据数量，确认实际业务数据符合本场景的期望值。
        assertThat(history.size()).isEqualTo(8);assertThat(history.get(1).path("guidePlan").path("candidateCount").asInt()).isEqualTo(3);assertThat(history.get(3).path("guidePlan").path("candidateCount").asInt()).isEqualTo(4);
        // 查询聊天会话、聊天消息的实际数据，供接口结果或业务状态断言使用。
        var snapshots=jdbc.queryForList("SELECT JSON_UNQUOTE(JSON_EXTRACT(m.metadata_json,'$.guideSlots.onlyInStock')) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=? AND m.sender_type='USER' ORDER BY m.sequence_no",String.class,s.no());
        // 核对snapshots的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(snapshots).containsExactly("true","false","false","false");
        // 断言数据库事实：查询聊天会话、聊天消息的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT JSON_EXTRACT(m.metadata_json,'$.guideSlots.budgetMin') IS NULL FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=? AND m.sequence_no=7",Boolean.class,s.no())).isTrue();
        // 返回Mapof，供调用方继续业务验证。
        return Map.of("candidateCounts",List.of(3,4,23,24),"finalRound",4,"confirmationAdvancesRound",false,"extraChatForEdits",0,"stockSnapshots",snapshots,"clearedBudgetAndScenarioAskAgain",true);
    }
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    JsonNode explicitEdit(Session s,JsonNode current,String message)throws Exception{
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var proposal=JSON.readTree(call("explicit-edit-shopping-preview","POST","/assistant/sessions/"+s.no()+"/guide-proposals",s.cookie(),Map.of("expectedRevision",current.path("revision").asText(),"message",message,"updateMode","MERGE"),200).body()).path("data");
        // 核对 JSON 中的偏好提案知识源 / outcome，确认实际业务数据符合本场景的期望值。
        assertThat(proposal.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(proposal.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(proposal.hasNonNull("promptVersionId")).isFalse();
        // 核对业务状态快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(state(s)).isEqualTo(current);return confirmMerge(s,proposal,200);
    }
    // 用不同场景条件检查候选质量，避免缺少可靠匹配时仍给出确定推荐。
    Map<String,Object> scenarioQualityJourney()throws Exception{
        // 保存合成内容，供后续步骤读取、传递或核对本次业务结果。
        String content="Synthetic guide headphones 可能适合commute，效果尚待验证。";
        // 直接改变知识版本的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_knowledge_version SET status='DISABLED' WHERE id=933301");
        // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (933306,933201,2,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",content,content);
        // 插入知识分块夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (933406,933201,933306,1,'933306:1',1,1,UNHEX(SHA2(?,256)),'INDEXED')",content);
        // 创建索引契约，保存本步骤需要的状态或隔离测试对象。
        var contract=knowledgeIndexes.provision();var store=new ElasticsearchKnowledgeIndexStore(es);
        // 创建索引文档，保存本步骤需要的状态或隔离测试对象。
        var document=new KnowledgeIndexDocument("933201","933306","933101",1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0));
        // 创建快照，保存本步骤需要的状态或隔离测试对象。
        var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);
        // 保存当前会话夹具，供后续步骤读取、传递或核对本次业务结果。
        var s=session();slots(s,narrow(true,"black"));var response=turn(s);var assessment=plan(response).path("assessment");
        // 核对 JSON 中的scenarioPolicy，确认实际业务数据符合本场景的期望值。
        assertThat(assessment.path("scenarioPolicy").asText()).isEqualTo("GUIDE_SCENARIO_LITERAL_V2");
        // 核对 JSON 中的scenarioMatches / 业务状态快照，确认实际业务数据符合本场景的期望值。
        assertThat(assessment.path("scenarioMatches").get(0).path("state").asText()).isEqualTo("UNAVAILABLE");
        // 核对 JSON 中的scenarioMatches / reason，确认实际业务数据符合本场景的期望值。
        assertThat(assessment.path("scenarioMatches").get(0).path("reason").asText()).isEqualTo("AMBIGUOUS_SOURCE_STATEMENT");
        // 核对 JSON 中的scenarioMatches，确认实际业务数据符合本场景的期望值。
        assertThat(assessment.path("scenarioMatches").get(0).hasNonNull("citationOrdinal")).isFalse();
        // 核对HTTP 响应的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(response.body()).contains("资料含否定或不确定表述").doesNotContain("资料明确写有适合当前场景");
        // 调用场景业务接口并保存结果供后续验证。
        int embeddingBefore=EMBEDDING.get(),chatBefore=CHAT.get();
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var history=JSON.readTree(call("uncertain-scenario-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        // 核对 JSON 中的导购计划状态 / citations，确认实际业务数据符合本场景的期望值。
        assertThat(history.path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(history.path("citations").size()).isEqualTo(2);
        // 核对原始状态内容轮次与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(rawTurn(s,lastBody,200).body()).isEqualTo(response.body());
        // 保存消息，供后续步骤读取、传递或核对本次业务结果。
        String message=response.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
        // 直接改变聊天消息的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_message SET metadata_json=JSON_SET(metadata_json,'$.guidePlan.assessment.scenarioPolicy','GUIDE_SCENARIO_LITERAL_V1','$.guidePlan.assessment.scenarioMatches[0].state','AVAILABLE','$.guidePlan.assessment.scenarioMatches[0].reason','EXPLICIT_POSITIVE_SOURCE_STATEMENT','$.guidePlan.assessment.scenarioMatches[0].citationOrdinal',1) WHERE message_no=?",message);
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var legacy=JSON.readTree(call("legacy-unsafe-scenario-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        // 核对 JSON 中的导购计划状态 / citations，确认实际业务数据符合本场景的期望值。
        assertThat(legacy.path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(legacy.path("citations").size()).isEqualTo(2);
        // 核对 JSON 中的合成内容 / 合成内容，确认实际业务数据符合本场景的期望值。
        assertThat(legacy.path("content")).isEqualTo(history.path("content"));assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);assertThat(CHAT.get()).isEqualTo(chatBefore);
        // 返回Mapof，供调用方继续业务验证。
        return Map.of("policyVersion","GUIDE_SCENARIO_LITERAL_V2","uncertainStatementAcceptedAsFit",false,"citationsRetained",2,"legacyUnsafePlan","UNAVAILABLE","historyAndReplayRegenerate",false);
    }
    // 逐次提取并确认新增偏好，验证未确认提案不改变当前生效槽位。
    Map<String,Object> incrementalConfirmationJourney()throws Exception{
        // 直接改变知识源的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED' WHERE id=933201");
        // 保存当前会话夹具，供后续步骤读取、传递或核对本次业务结果。
        var s=session();slots(s,Map.of("onlyInStock",true));
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        String initial="Guide headphones，预算80到120元，场景commute，排除Excluded";
        // 调用场景业务接口并保存结果供后续验证。
        var extracted=emptyExtraction();extracted.put("category",Map.of("value","Guide headphones","quote","Guide headphones"));
        // 调用场景业务接口并保存结果供后续验证。
        extracted.put("budget",Map.of("min",80,"max",120,"quote","预算80到120元"));extracted.put("scenario",Map.of("value","commute","quote","场景commute"));
        // 调用场景业务接口并保存结果供后续验证。
        extracted.put("excludeBrands",List.of(Map.of("value","Excluded","quote","排除Excluded")));
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        var initialProposal=merge(s,initial,extracted);
        // 核对 JSON 中的导购Slots，确认实际业务数据符合本场景的期望值。
        assertThat(state(s).path("guideSlots").hasNonNull("categoryId")).isFalse();
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        var confirmed=confirmMerge(s,initialProposal,200);assertThat(confirmed.path("guideRound").asInt()).isZero();
        // 核对 JSON 中的导购Slots / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(confirmed.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();
        // 核对 JSON 中的outcome / 检索候选证据数量，确认实际业务数据符合本场景的期望值。
        var broad=plan(turn(s));assertThat(broad.path("outcome").asText()).isEqualTo("CLARIFY");assertThat(broad.path("candidateCount").asInt()).isEqualTo(22);

        // 调用场景业务接口并保存结果供后续验证。
        var black=emptyExtraction();black.put("specs",List.of(Map.of("name","Color","value","black","quote","Color改为black")));
        // 保存待投影的提交，供后续步骤读取、传递或核对本次业务结果。
        var pending=merge(s,"Color改为black",black);
        // 核对 JSON 中的proposedSlots / specs / color，确认实际业务数据符合本场景的期望值。
        assertThat(pending.path("proposedSlots").path("specs").path("color").asText()).isEqualTo("black");
        // 核对 JSON 中的导购Slots / specs，确认实际业务数据符合本场景的期望值。
        assertThat(state(s).path("guideSlots").path("specs").size()).isZero();
        // 核对 JSON 中的检索候选证据数量 / outcome，确认实际业务数据符合本场景的期望值。
        var stillBroad=plan(turn(s));assertThat(stillBroad.path("candidateCount").asInt()).isEqualTo(22);assertThat(stillBroad.path("outcome").asText()).isEqualTo("CLARIFY");
        // 提交偏好合并确认；已接受回合推进修订号后，旧提案必须按冲突拒绝。
        confirmMerge(s,pending,409); // An accepted chat turn changes the revision even when slots remain unchanged.
        // 保存已应用的状态，供后续步骤读取、传递或核对本次业务结果。
        var applied=confirmMerge(s,merge(s,"Color改为black",black),200);
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideRound").asInt()).isEqualTo(2);
        // 核对 JSON 中的导购Slots / 模型调用预算接口Min，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideSlots").path("budgetMin").decimalValue()).isEqualByComparingTo("80");
        // 核对 JSON 中的导购Slots / 模型调用预算接口Max，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideSlots").path("budgetMax").decimalValue()).isEqualByComparingTo("120");
        // 核对 JSON 中的导购Slots / scenario，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideSlots").path("scenario").asText()).isEqualTo("commute");
        // 核对 JSON 中的导购Slots / excludeBrands，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideSlots").path("excludeBrands")).isEqualTo(JSON.valueToTree(List.of("Excluded")));
        // 核对 JSON 中的导购Slots / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();
        // 核对 JSON 中的检索候选证据数量 / outcome，确认实际业务数据符合本场景的期望值。
        var narrowed=turn(s);var selected=plan(narrowed);assertThat(selected.path("candidateCount").asInt()).isEqualTo(3);assertThat(selected.path("outcome").asText()).isEqualTo("CANDIDATES");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=0;n<3;n++){
            // 核对 JSON 中的商品检索存储 / 商品 / 业务标识，确认实际业务数据符合本场景的期望值。
            var p=selected.path("products").get(n);assertThat(p.path("product").path("id").asText()).isEqualTo(""+(933101+n));
            // 核对 JSON 中的商品 / defaultSku标识 / matchingPrice，确认实际业务数据符合本场景的期望值。
            assertThat(p.path("product").path("defaultSkuId").asText()).isEqualTo(""+((933101+n)*10+2));assertThat(p.path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        }
        // 核对events的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(events(narrowed)).contains("citation");
        // 调用场景业务接口并保存结果供后续验证。
        int chatBefore=CHAT.get(),embeddingBefore=EMBEDDING.get();
        // 核对原始状态内容轮次与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(rawTurn(s,lastBody,200).body()).isEqualTo(narrowed.body());assertThat(CHAT.get()).isEqualTo(chatBefore);assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);
        // 调用场景业务接口并保存结果供后续验证。
        var blue=emptyExtraction();blue.put("specs",List.of(Map.of("name","Color","value","blue","quote","Color改为blue")));
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        applied=confirmMerge(s,merge(s,"Color改为blue",blue),200);assertThat(applied.path("guideRound").asInt()).isEqualTo(3);
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var oldHistory=JSON.readTree(call("incremental-history-before-next-turn","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        assertThat(oldHistory.size()).isEqualTo(6);assertThat(oldHistory.get(5).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        // 核对 JSON 中的导购计划，确认实际业务数据符合本场景的期望值。
        assertThat(oldHistory.get(5).path("guidePlan")).isEqualTo(JSON.readTree(JSON.writeValueAsString(selected)));
        // 核对 JSON 中的citations，确认实际业务数据符合本场景的期望值。
        assertThat(oldHistory.get(5).path("citations").size()).isEqualTo(1);assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);
        // 核对 JSON 中的outcome / 检索候选证据数量，确认实际业务数据符合本场景的期望值。
        var changed=plan(turn(s));assertThat(changed.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(changed.path("candidateCount").asInt()).isEqualTo(19);
        // 核对 JSON 中的商品检索存储 / 商品 / 业务标识，确认实际业务数据符合本场景的期望值。
        for(var p:changed.path("products"))assertThat(Long.parseLong(p.path("product").path("id").asText())).isBetween(933106L,933124L);
        // 查询聊天会话、聊天消息的实际数据，供接口结果或业务状态断言使用。
        var snapshots=jdbc.queryForList("SELECT JSON_UNQUOTE(JSON_EXTRACT(m.metadata_json,'$.guideSlots.specs.color')) AS color FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=? AND m.sender_type='USER' ORDER BY m.sequence_no",String.class,s.no());
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(snapshots).containsExactly(null,null,"black","blue");assertThat(state(s).path("guideRound").asInt()).isEqualTo(4);
        // 核对EXTRACTIONS与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(EXTRACTIONS.get()).isEqualTo(4);
        // 返回Mapof，供调用方继续业务验证。
        return Map.of("rounds",4,"beforeConfirmationCandidates",22,"blackConfirmedCandidates",3,"blueConfirmedCandidates",19,"extractionHttpCalls",EXTRACTIONS.get(),"staleProposalAfterChatRejected",true,"historicalPlanPreserved",true,"userMessageSnapshots",snapshots.stream().map(v->v==null?"UNSET":v).toList());
    }
    // 构造无可应用字段的槽位提取结果，验证不会擅自改变偏好。
    LinkedHashMap<String,Object> emptyExtraction(){var m=new LinkedHashMap<String,Object>();m.put("category",null);m.put("budget",null);m.put("scenario",null);m.put("specs",List.of());m.put("excludeBrands",List.of());return m;}
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    JsonNode merge(Session s,String message,Map<String,Object> extraction)throws Exception{
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        EXTRACTION_MESSAGE.set(message);EXTRACTION_OUTPUT.set(JSON.writeValueAsString(extraction));
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var result=JSON.readTree(call("incremental-preview","POST","/assistant/sessions/"+s.no()+"/guide-proposals",s.cookie(),Map.of("message",message,"expectedRevision",state(s).path("revision").asText(),"updateMode","MERGE"),200).body()).path("data");
        // 核对 JSON 中的outcome，确认实际业务数据符合本场景的期望值。
        assertThat(result.path("outcome").asText()).as(result.toString()).isEqualTo("REVIEW_REQUIRED");return result;
    }
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    JsonNode confirmMerge(Session s,JsonNode proposal,int expected)throws Exception{
        // 解析并返回业务 data 节点，供后续字段读取和断言。
        return JSON.readTree(call("incremental-confirm","POST","/assistant/sessions/"+s.no()+"/guide-proposals/confirm",s.cookie(),Map.of("proposalToken",proposal.path("proposalToken").asText(),"expectedRevision",proposal.path("expectedRevision").asText(),"confirmed",true),expected).body()).path("data");
    }
    // 保存上次观测结果请求体，供后续步骤读取、传递或核对本次业务结果。
    Map<String,Object> lastBody;
    // 构造更严格的商品筛选条件，验证向量召回后的硬条件过滤。
    Map<String,Object> narrow(boolean specs,String color){var m=new LinkedHashMap<String,Object>();m.put("categoryId","933001");m.put("budgetMin",80);m.put("budgetMax",120);m.put("scenario","commute");m.put("excludeBrands",List.of("Excluded"));m.put("onlyInStock",true);if(specs)m.put("specs",Map.of("color",color));return m;}
    // 封装会话夹具的业务调用与数据读取，供场景组合真实接口并检查响应。
    Session session()throws Exception{var r=call("create-session","POST","/assistant/sessions",null,Map.of(),201);return new Session(JSON.readTree(r.body()).path("data").path("sessionId").asText(),r.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    // 封装业务状态快照的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode state(Session s)throws Exception{return JSON.readTree(call("current-state","GET","/assistant/sessions/"+s.no()+"/guide-state",s.cookie(),null,200).body()).path("data");}
    // 显式替换会话导购槽位，取得下一轮可使用的修订号。
    void slots(Session s,Map<String,Object> slots)throws Exception{var current=state(s);var m=new LinkedHashMap<String,Object>();m.put("guideSlots",slots);if(current.hasNonNull("revision"))m.put("expectedRevision",current.path("revision").asText());call("explicit-preferences","PUT","/assistant/sessions/"+s.no()+"/guide-state",s.cookie(),m,200);}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    Map<String,Object> body(Session s)throws Exception{return Map.of("sessionId",s.no(),"message","推荐耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state(s).path("revision").asText()));}
    // 封装轮次的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> turn(Session s)throws Exception{lastBody=body(s);return rawTurn(s,lastBody,200);}
    // 封装轮次的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> turn(Session s,String message)throws Exception{var input=new LinkedHashMap<String,Object>(body(s));input.put("message",message);lastBody=input;return rawTurn(s,input,200);}
    // 封装原始状态内容轮次的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> rawTurn(Session s,Object body,int status)throws Exception{return call("shopping-turn","POST","/assistant/chat/stream",s.cookie(),body,status);}
    // 封装计划的业务调用与数据读取，供场景组合真实接口并检查响应。
    JsonNode plan(HttpResponse<String> r)throws Exception{
        // 核对events的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(events(r).stream().filter(e->!e.equals("citation")).toList()).containsExactly("accepted","status","retrieval","status","token","done");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String block:r.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))return JSON.readTree(line.substring(5)).path("guide");
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        throw new AssertionError("Missing guide plan");
    }
    // 解析流式响应中的事件，验证真实 SSE 输出的内容和顺序。
    List<String> events(HttpResponse<String> r){return r.body().lines().filter(l->l.startsWith("event:")).map(l->l.substring(6).strip()).toList();}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访客会话 Cookie、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String cookie,Object body,int expected)throws Exception{
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15));if(cookie!=null)b.header("Cookie",cookie);if(!method.equals("GET"))b.header("Origin",ORIGIN);if(body!=null)b.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var r=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        observations.add(Map.of("case",name,"status",r.statusCode(),"events",events(r)));assertThat(r.statusCode()).as(name).isEqualTo(expected);return r;
    }
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures(){
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (933000,'guide_shopping_fixture','unused','Synthetic','ACTIVE')");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (933001,'GUIDE-HTTP-C','Guide headphones')");
        // 插入品牌夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (933002,'GUIDE-HTTP-A','Allowed'),(933003,'GUIDE-HTTP-X','Excluded')");
        // 插入仓库夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (933004,'GUIDE-HTTP-W','Synthetic','ENABLED')");
        // 插入属性定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (933005,'color','Color','OPTION',JSON_ARRAY('black','white','blue','green'))");
        // 插入分类属性关联夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (933001,933005,1)");
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (933006,'GUIDE_FOLLOW_UP','Synthetic guide followup','Select authorized topics',933000)");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (933007,933006,1,'Choose authorized topics.',UNHEX(SHA2('Choose authorized topics.',256)),JSON_OBJECT(),'ACTIVE',933000)");
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (933008,'GUIDE_SLOT_EXTRACTION','Synthetic incremental extraction','Extract current message only',933000)");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (933009,933008,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',933000)",EXTRACTION_PROMPT,EXTRACTION_PROMPT);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=25;n++){
            // 插入商品夹具，建立本场景需要的关联关系和初始状态。
            long p=933100+n;jdbc.update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,created_by,updated_by) VALUES (?,?,933001,?,'Synthetic guide headphones','ON_SALE',933000,933000)",p,"GUIDE-HTTP-P-"+n,n==25?933003:933002);
            // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
            for(int suffix=1;suffix<=2;suffix++)jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT('color',?),UNHEX(SHA2(?,256)),?,'ENABLED')",p*10+suffix,p,"GUIDE-HTTP-S-"+n+"-"+suffix,suffix==1?"white":n<=5?"black":"blue","spec-"+suffix,suffix==1?50:n==4?150:100);
            // 插入仓库库存夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (?,933004,?,?,0)",p*10+3,p*10+2,n==5?0:5);
        }
    }
    // 准备可引用知识及检索别名，为导购回答提供真实索引证据。
    void knowledgeFixtures()throws Exception{
        // 创建索引契约，保存本步骤需要的状态或隔离测试对象。
        var contract=knowledgeIndexes.provision();var store=new ElasticsearchKnowledgeIndexStore(es);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=4;n++){
            // 保存知识源标识，供后续步骤读取、传递或核对本次业务结果。
            long source=933200+n,version=933300+n,chunk=933400+n;String product=n==1?"933101":n==4?"933102":null;
            // 保存projected商品，供后续步骤读取、传递或核对本次业务结果。
            String projectedProduct=n==3?"933103":product;
            // 保存合成内容，供后续步骤读取、传递或核对本次业务结果。
            String content=n==1?"Synthetic guide headphones 适合commute，采用柔软头梁。":n==4?"Disabled product source must never be used.":"General synthetic guide headphones buying information.";
            // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,product_id,source_type,title,status,created_by) VALUES (?,?,?,'PRODUCT_SPEC','Synthetic product source',?,933000)",source,"GUIDE-EVIDENCE-"+n,product,n==4?"DISABLED":"ENABLED");
            // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",version,source,content,content);
            // 插入知识分块夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (?,?,?,1,?,1,1,UNHEX(SHA2(?,256)),'INDEXED')",chunk,source,version,version+":1",content);
            // 创建索引文档，保存本步骤需要的状态或隔离测试对象。
            var document=new KnowledgeIndexDocument(""+source,""+version,projectedProduct,1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0));
            // 创建快照，保存本步骤需要的状态或隔离测试对象。
            var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);
        }
        // 为测试搜索索引设置读取别名，使真实检索查询当前准备的文档。
        knowledgeIndexes.ensureReadAlias(contract.physicalIndexName());
    }
    // 构造合成检索文档，明确商品、SKU、向量与过滤属性的对应关系。
    ProductIndexDocument document(int n){long p=933100+n;BigDecimal low=new BigDecimal("50"),high=new BigDecimal(n==4?"150":"100");return new ProductIndexDocument(""+p,"GUIDE-HTTP-P-"+n,"Synthetic guide headphones","",List.of(),"Synthetic",n==25?"933003":"933002",n==25?"Excluded":"Allowed","933001",List.of("933001"),List.of(),List.of(new ProductIndexDocument.SkuSummary(""+(p*10+1),"first",low,Map.of("color","white")),new ProductIndexDocument.SkuSummary(""+(p*10+2),"second",high,Map.of("color",n<=5?"black":"blue"))),low,high,true,"ON_SALE",0,LocalDateTime.of(2026,10,24,0,0),List.of(1.0,n/100.0));}
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        var s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);s.setExecutor(MODEL_THREADS);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        s.createContext("/v1/embeddings",e->{try(e){e.getRequestBody().readAllBytes();EMBEDDING.incrementAndGet();byte[] b=JSON.writeValueAsBytes(Map.of("data",List.of(Map.of("index",0,"embedding",List.of(1.0,0.0)))));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,b.length);e.getResponseBody().write(b);}});
        // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
        s.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHAT.incrementAndGet();if(MODE.get().equals("STALL")){entered.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
            // 调用场景业务接口并保存结果供后续验证。
            var user=JSON.readTree(request.path("messages").get(1).path("content").asText());var topics=new ArrayList<String>();for(var topic:user.path("allowedTopics")){if(topics.size()==2)break;topics.add(topic.asText());}
            // 保存合成内容，供后续步骤读取、传递或核对本次业务结果。
            String content;
            // 调用场景业务接口并保存结果供后续验证。
            if(request.path("messages").get(0).path("content").asText().endsWith("Approved template:\n"+EXTRACTION_PROMPT)){
                // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
                EXTRACTIONS.incrementAndGet();if(user.size()!=1 || !user.path("message").asText().equals(EXTRACTION_MESSAGE.get()))EXTRACTION_REQUESTS_VALID.set(false);content=EXTRACTION_OUTPUT.get();
            // 调用场景业务接口并保存结果供后续验证。
            }else content=MODE.get().equals("BAD")?"{\"topics\":[\"INVENTED\"]}":JSON.writeValueAsString(Map.of("topics",topics));
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            byte[] b=JSON.writeValueAsBytes(Map.of("choices",List.of(Map.of("message",Map.of("role","assistant","content",content),"finish_reason","stop"))));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,b.length);e.getResponseBody().write(b);}});s.start();return s;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    record Session(String no,String cookie){}
}
