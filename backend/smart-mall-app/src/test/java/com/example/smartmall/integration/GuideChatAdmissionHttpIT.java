package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 匹配 Mockito 调用参数，使故障探针覆盖目标服务调用。
import static org.mockito.ArgumentMatchers.any;
// 配置模拟返回值或调用探针，隔离本场景需要控制的边界。
import static org.mockito.Mockito.when;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.application.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.domain.*;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入测试辅助能力，构造合成数据或固定协议载荷。
import com.example.smartmall.test.TestAccessTokens;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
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
// 引入 ApplicationContext，为本场景提供所需的运行或测试能力。
import org.springframework.context.ApplicationContext;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 替换目标 Bean，隔离模型或不可控外部边界。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real HTTP/JWT/owner/MySQL/Redis/Chat transport. Retrieval is an explicitly synthetic registered evidence fixture. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false","smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.rag.stream.timeout=8s","smart-mall.rag.stream.pool-size=2","smart-mall.rag.stream.queue-capacity=4",
        "smart-mall.chat.model-name=synthetic-model","smart-mall.chat.api-key=synthetic-placeholder",
        "smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=6s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证访客导购准入绑定全部输入、精确重放事件并限制总轮次。
class GuideChatAdmissionHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义ORIGIN场景常量，为后续业务输入与断言提供稳定基准。
    static final String ORIGIN="http://localhost:5173",CONTENT="Synthetic guide warranty evidence.";
    // 定义用户场景常量，为后续业务输入与断言提供稳定基准。
    static final long USER=932001;
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger CALLS=new AtomicInteger();
    // 定义MODE场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> MODE=new AtomicReference<>("SUCCESS");
    // 建立同步信号，控制并发请求在目标业务边界进入和释放。
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();
    // 定义模拟模型 HTTP 服务场景常量，为后续业务输入与断言提供稳定基准。
    static final HttpServer MODEL=model();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    static final List<Map<String,Object>> OBSERVATIONS=new ArrayList<>();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("smart_mall_guide_chat_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ApplicationContext context;
    // 注入 transactions 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideTurnTransactionService transactions;
    // 注入 recovery 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired RagStreamRecoveryService recovery;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @MockitoBean RagKnowledgeRetrievalPort retrieval;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 保存用户身份，供后续步骤读取、传递或核对本次业务结果。
    String user;

    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    @BeforeEach void fixtures(){
        // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
        release.countDown();entered=new CountDownLatch(1);release=new CountDownLatch(1);MODE.set("SUCCESS");CALLS.set(0);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT IGNORE INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,'guide_chat_owner','unused','Synthetic owner','ACTIVE')",USER);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER'",USER);
        // 生成不携带角色声明的测试 JWT，迫使应用从当前数据库读取角色与权限。
        user=TestAccessTokens.bearerWithoutRoleClaims(context,USER);
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT IGNORE INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (932003,'guide-chat-fixture','FAQ','Synthetic guide manual',?)",USER);
        // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT IGNORE INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (932004,932003,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",CONTENT,CONTENT);
        // 插入知识分块夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT IGNORE INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,content_hash,status) VALUES (932005,932003,932004,1,'932004:1',UNHEX(SHA2(?,256)),'INDEXED')",CONTENT);
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) SELECT 932006,'SHOPPING_RAG','Synthetic guide prompt','Admission test',? WHERE NOT EXISTS(SELECT 1 FROM ai_prompt_template WHERE template_code='SHOPPING_RAG')",USER);
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) SELECT 932007,t.id,999,'Answer from {{context}}.',UNHEX(SHA2('fixture',256)),JSON_OBJECT(),'ACTIVE',? FROM ai_prompt_template t WHERE t.template_code='SHOPPING_RAG' AND NOT EXISTS(SELECT 1 FROM ai_prompt_version v WHERE v.template_id=t.id AND v.status='ACTIVE')",USER);
        // 查询知识分块的实际数据，供接口结果或业务状态断言使用。
        String hash=jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=932005",String.class);
        // 配置本场景需要控制的身份或检索结果，使其余应用组件仍按真实路径执行。
        when(retrieval.retrieve(any(),any())).thenReturn(new RetrievalResult(1,1,new Decision(DecisionType.ALLOW,List.of(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new Candidate("932003","932004","932005",1,1,hash,CONTENT,0.9,true,null,CONTENT,"Synthetic guide manual",1)),"synthetic")));
    }
    // 复位故障开关和同步信号，清除线程身份，避免影响下一测试。
    @AfterEach void unblock(){release.countDown();}
    // 完成辅助场景最后的状态核对并归档观测，保留验收证据。
    @AfterAll static void finish()throws Exception{
        // 关闭测试创建的连接、线程或本地服务，释放本场景资源。
        MODEL.stop(0);MODEL_THREADS.shutdownNow();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of("target/gates/guide-chat-admission-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Real HTTP/JWT/MySQL ownership and durable generation claim, Redis state/replay and local synthetic Chat; registered synthetic retrieval fixture",
                "limitations","No actual ES candidate retrieval, guide prompt slots, questions/Top-3/reasons, browser, live provider, real process crash, multi-instance or exactly-once provider request guarantee",
                "requests",OBSERVATIONS));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证访客导购准入绑定全部输入、精确重放事件并限制总轮次。
    void guestAdmissionReplaysExactEventsBindsAllInputAndEnforcesRoundLimit()throws Exception{
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var s=session(null);var foreign=session(null);String revision=initialize(s);String id=UUID.randomUUID().toString();var body=body(s,id,revision);
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 401（未认证）。
        send("guide-missing-owner",s,null,null,body,null,401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        send("guide-guest-origin-required",s,null,s.cookie(),body,null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        send("guide-foreign-owner",s,null,foreign.cookie(),body,ORIGIN,404);
        // 调用场景业务接口并保存结果供后续验证。
        var malformed=new LinkedHashMap<String,Object>(body);malformed.put("guideTurn",Map.of("requestId",id,"expectedRevision",revision,"guideRound",99));
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        send("guide-client-round-rejected",s,null,s.cookie(),malformed,ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var first=send("guide-first-completion",s,null,s.cookie(),body,ORIGIN,200);
        // 核对 SSE 事件类型及顺序，验证是否允许输出 token、引用和完成事件。
        assertThat(eventTypes(first)).containsExactly("accepted","status","retrieval","status","token","citation","done");
        // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        String message=header(first,"X-Assistant-Message-Id");assertThat(status(message)).isEqualTo("COMPLETED");
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 200（成功返回业务结果）。
        var replay=send("guide-idempotent-replay",s,null,s.cookie(),body,ORIGIN,200);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(replay.body()).isEqualTo(first.body());assertThat(CALLS.get()).isEqualTo(1);assertThat(count(s)).isEqualTo(2);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertSnapshot(message,1,id);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String field:List.of("message","constraints","productId")){
            // 调用场景业务接口并保存结果供后续验证。
            var changed=new LinkedHashMap<String,Object>(body);changed.put(field,field.equals("productId")?"1":"Changed synthetic input");
            // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            send("guide-same-id-different-"+field,s,null,s.cookie(),changed,ORIGIN,409);
        }
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        var current=state(s);reset(s,current.path("revision").asText());
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 200（成功返回业务结果）。
        send("guide-historical-replay-after-reset",s,null,s.cookie(),body,ORIGIN,200);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(state(s).path("guideRound").asInt()).isZero();assertThat(CALLS.get()).isEqualTo(1);
        // 显式初始化当前会话的导购偏好，建立新的修订号和轮次起点。
        initialize(s); // Explicitly re-enter preferences; replay after reset must not restore them.
        // 逐轮提交导购请求，验证轮次递增、快照稳定及上限约束。
        for(int round=1;round<=5;round++){
            // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
            String token=state(s).path("revision").asText();String turn=UUID.randomUUID().toString();
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var answer=send("guide-round-"+round,s,null,s.cookie(),body(s,turn,token),ORIGIN,200);assertSnapshot(header(answer,"X-Assistant-Message-Id"),round,turn);
        }
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        send("guide-sixth-turn-conflict",s,null,s.cookie(),body(s,UUID.randomUUID().toString(),state(s).path("revision").asText()),ORIGIN,409);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(6);assertThat(count(s)).isEqualTo(12);
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 验证运行中的重复请求只回放，新请求并发争用修订号时仅一个准入。
    void duplicateInflightRequestOnlyReplaysAndConcurrentNewIdsAdmitOne()throws Exception{
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var s=session(user);String revision=initialize(s);var body=body(s,UUID.randomUUID().toString(),revision);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        MODE.set("STALL");var executor=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var original=executor.submit(()->send("guide-inflight-original",s,user,null,body,null,200));
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
            // 重复调用已接受请求，验证幂等结果或事件重放，预期 200（成功返回业务结果）。
            var replay=send("guide-inflight-replay",s,user,null,body,null,200);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(eventTypes(replay)).contains("accepted").doesNotContain("done");assertThat(CALLS.get()).isEqualTo(1);
            // 核对 SSE 事件类型及顺序，验证是否允许输出 token、引用和完成事件。
            release.countDown();assertThat(eventTypes(original.get())).contains("done");
            // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
            assertThat(count(s)).isEqualTo(2);
            // 保存race，供后续步骤读取、传递或核对本次业务结果。
            var race=session(user);String base=initialize(race);
            // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
            var one=executor.submit(()->send("guide-race-one",race,user,null,body(race,UUID.randomUUID().toString(),base),null,-1));
            // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
            var two=executor.submit(()->send("guide-race-two",race,user,null,body(race,UUID.randomUUID().toString(),base),null,-1));
            // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
            assertThat(List.of(one.get().statusCode(),two.get().statusCode())).containsExactlyInAnyOrder(200,409);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(count(race)).isEqualTo(2);assertThat(CALLS.get()).isEqualTo(2);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        }finally{release.countDown();executor.shutdownNow();}
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(90)
    // 验证待投影提交可恢复，而已经领取但结果不确定的生成不会被再次启动。
    void retriesPendingProjectionButNeverReclaimsAnAmbiguousGenerationStart()throws Exception{
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var s=session(user);String revision=initialize(s),id=UUID.randomUUID().toString();var body=body(s,id,revision);
        // 定义本场景会话所有者，以用户 ID 或访客身份约束会话读写。
        var owner=new ConversationOwner(USER,null);
        // 切换当前线程为测试用户身份，确保内部应用调用使用当前权限与会话所有权。
        asOwner();transactions.prepareChat(s.no(),owner,id,revision,"保修是什么",null,null);
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        try{send("guide-redis-outage-after-sql-admission",s,user,null,body,null,503);}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        send("guide-exact-retry-after-redis-recovery",s,user,null,body,null,200);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(1);assertThat(count(s)).isEqualTo(2);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var lost=session(user);String base=initialize(lost),request=UUID.randomUUID().toString();
        // 切换当前线程为测试用户身份，确保内部应用调用使用当前权限与会话所有权。
        asOwner();transactions.prepareChat(lost.no(),owner,request,base,"保修是什么",null,null);transactions.project(lost.no(),owner,request);
        // 核对claimed的数量、字段或状态约束，验证当前场景的业务结果。
        var claimed=transactions.claimGeneration(lost.no(),owner,request);assertThat(claimed.claimed()).isTrue();
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        var ambiguous=send("guide-claimed-before-stream-no-automatic-regeneration",lost,user,null,body(lost,request,base),null,409);
        // 核对header与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(header(ambiguous,"X-Assistant-Message-Id")).isEqualTo(claimed.assistant().messageNo());
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(1);assertThat(count(lost)).isEqualTo(2);
        // 直接改变聊天消息的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_message SET created_at=UTC_TIMESTAMP(3)-INTERVAL 1 HOUR WHERE message_no=?",claimed.assistant().messageNo());
        // 核对恢复与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(recovery.recoverBatch()).isEqualTo(1);assertThat(status(claimed.assistant().messageNo())).isEqualTo("FAILED");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        send("guide-failed-claim-with-no-replay-stays-conflict",lost,user,null,body(lost,request,base),null,409);assertThat(CALLS.get()).isEqualTo(1);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var superseded=session(user);String old=initialize(superseded),pendingId=UUID.randomUUID().toString();
        // 切换当前线程为测试用户身份，确保内部应用调用使用当前权限与会话所有权。
        asOwner();transactions.prepareChat(superseded.no(),owner,pendingId,old,"保修是什么",null,null);
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        reset(superseded,state(superseded).path("revision").asText());
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        send("guide-pending-generation-fenced-by-reset",superseded,user,null,body(superseded,pendingId,old),null,409);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(1);
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(90)
    // 验证生成期间重置或认领访客会话会取消旧生成，不保存引用和链路事实。
    void resetAndGuestClaimDuringProviderCallPreventAnswerFactsAndNeverRestart()throws Exception{
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(boolean claim:List.of(false,true)){
            // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
            var s=session(null);String revision=initialize(s),id=UUID.randomUUID().toString();var body=body(s,id,revision);
            // 建立同步信号，控制并发请求在目标业务边界进入和释放。
            MODE.set("STALL");entered=new CountDownLatch(1);release=new CountDownLatch(1);
            // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
            var executor=Executors.newSingleThreadExecutor();
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try{
                // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
                var answer=executor.submit(()->send(claim?"guide-claimed-during-provider":"guide-reset-during-provider",s,null,s.cookie(),body,ORIGIN,200));
                // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
                assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
                // 查询导购轮次提交记录的实际数据，供接口结果或业务状态断言使用。
                String message=jdbc.queryForObject("SELECT assistant_message_no FROM ai_guide_turn_commit WHERE request_id=?",String.class,id);
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(claim) callJson("guide-claim-while-generating","POST","/assistant/sessions/"+s.no()+"/claim",user,s.cookie(),Map.of(),null,200);
                // 通过真实状态入口重置导购偏好，验证旧修订号和旧工作被隔离。
                else reset(s,state(s).path("revision").asText());
                // 核对 SSE 事件类型及顺序，验证是否允许输出 token、引用和完成事件。
                release.countDown();assertThat(eventTypes(answer.get())).doesNotContain("done","citation");
                // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(status(message)).isEqualTo("CANCELLED");assertSnapshot(message,1,id);
                // 断言数据库事实：统计消息引用快照、聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE message_id=(SELECT id FROM ai_chat_message WHERE message_no=?)",Integer.class,message)).isZero();
                // 断言数据库事实：统计聊天消息、AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE assistant_message_id=(SELECT id FROM ai_chat_message WHERE message_no=?)",Integer.class,message)).isZero();
                // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
                send(claim?"guide-old-owner-after-claim":"guide-reset-cancelled-replay",s,null,s.cookie(),body,ORIGIN,claim?404:200);
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(claim){
                    // 创建now，保存本步骤需要的状态或隔离测试对象。
                    var now=new Session(s.no(),null,user);
                    // 核对 JSON 中的夹具初始化标志，确认实际业务数据符合本场景的期望值。
                    assertThat(state(now).path("initialized").asBoolean()).isFalse();
                    // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
                    send("guide-new-owner-cannot-import-guest-turn",now,user,null,body,null,409);
                }
            // 无论场景是否成功都关闭执行器，释放测试线程。
            }finally{release.countDown();executor.shutdownNow();}
        }
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(2);
    }

    // 设置会话所有者身份，供绕过 HTTP 的内部应用服务测试使用。
    private void asOwner(){
        // 保存原始状态内容，供后续步骤读取、传递或核对本次业务结果。
        String raw=user.startsWith("Bearer ")?user.substring(7):user;
        // 保存jwt，供后续步骤读取、传递或核对本次业务结果。
        var jwt=context.getBean(org.springframework.security.oauth2.jwt.JwtDecoder.class).decode(raw);
        // 取得当前线程安全上下文，供内部服务调用使用测试用户身份。
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,java.util.List.of()));
    }
    // 封装会话夹具的业务调用与数据读取，供场景组合真实接口并检查响应。
    private Session session(String token)throws Exception{
        // 保存HTTP 响应，供后续步骤读取、传递或核对本次业务结果。
        var response=callJson("guide-create-session","POST","/assistant/sessions",token,null,Map.of(),null,201);
        // 解析 JSON 并保存公开业务编号，供后续读取业务字段或构造断言。
        String no=JSON.readTree(response.body()).path("data").path("sessionId").asText();
        // 返回本场景构造的不可变输入或夹具，绑定当前用户、状态与依赖。
        return new Session(no,response.headers().firstValue("Set-Cookie").map(v->v.split(";",2)[0]).orElse(null),token);
    }
    // 显式初始化当前会话的导购偏好，建立新的修订号和轮次起点。
    private String initialize(Session s)throws Exception{
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        var current=state(s);var input=new LinkedHashMap<String,Object>();
        // 调用场景业务接口并保存结果供后续验证。
        if (!current.path("revision").isNull() && !current.path("revision").isMissingNode()) input.put("expectedRevision",current.path("revision").asText());
        // 调用场景业务接口并保存结果供后续验证。
        input.put("guideSlots",Map.of("categoryId","7","scenario","commute"));
        // 保存HTTP 响应，供后续步骤读取、传递或核对本次业务结果。
        var response=callJson("guide-initialize-state","PUT","/assistant/sessions/"+s.no()+"/guide-state",s.token(),s.cookie(),input,s.cookie()==null?null:ORIGIN,200);
        // 解析并返回业务 data 节点，供后续字段读取和断言。
        return JSON.readTree(response.body()).path("data").path("revision").asText();
    }
    // 封装业务状态快照的业务调用与数据读取，供场景组合真实接口并检查响应。
    private JsonNode state(Session s)throws Exception{return JSON.readTree(callJson("guide-current-state","GET","/assistant/sessions/"+s.no()+"/guide-state",s.token(),s.cookie(),null,null,200).body()).path("data");}
    // 通过真实状态入口重置导购偏好，验证旧修订号和旧工作被隔离。
    private void reset(Session s,String revision)throws Exception{callJson("guide-reset","POST","/assistant/sessions/"+s.no()+"/guide-state/reset",s.token(),s.cookie(),Map.of("expectedRevision",revision),s.cookie()==null?null:ORIGIN,200);}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    private Map<String,Object> body(Session s,String id,String revision){return Map.of("sessionId",s.no(),"message","保修是什么","guideTurn",Map.of("requestId",id,"expectedRevision",revision));}
    // 发送测试请求并保留响应，供成功、拒绝和依赖异常路径的断言使用。 参数依次提供场景名称、访问令牌、访客会话 Cookie、请求或响应体、状态。
    private HttpResponse<String> send(String name,Session s,String token,String cookie,Object body,String origin,int status)throws Exception{return callJson(name,"POST","/assistant/chat/stream",token,cookie,body,origin,status);}
    // 发送真实 HTTP 请求并解析业务 JSON，复用统一身份与响应校验。
    private HttpResponse<String> callJson(String name,String method,String path,String token,String cookie,Object body,String origin,int status)throws Exception{
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(12));
        // 仅有令牌时附加认证头，空令牌保留匿名路径；附加访客会话 Cookie，维持匿名会话归属；提供测试来源，经过跨域或访客写入检查。
        if(token!=null)request.header("Authorization",token);if(cookie!=null)request.header("Cookie",cookie);if(origin!=null)request.header("Origin",origin);
        // 声明 JSON 请求体格式。
        if(body!=null)request.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        synchronized(OBSERVATIONS){OBSERVATIONS.add(Map.of("case",name,"status",response.statusCode(),"events",eventTypes(response)));}
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        if(status!=-1)assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        if(response.statusCode()>=400)assertThat(JSON.readTree(response.body()).path("code").asText()).startsWith("ERR-");return response;
    }
    // 解析 SSE 中的 event 字段，校验事件顺序及是否产生 token、引用或完成事件。
    private List<String> eventTypes(HttpResponse<String> response){return response.body().lines().filter(l->l.startsWith("event:")).map(l->l.substring(6).strip()).toList();}
    // 提取或构造header，供后续业务断言准确定位当前场景数据。
    private String header(HttpResponse<?> response,String name){return response.headers().firstValue(name).orElseThrow();}
    // 查询记录数量的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    private int count(Session s){return jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=?",Integer.class,s.no());}
    // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
    private String status(String message){return jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?",String.class,message);}
    // 核对快照，把接口表现与数据库或事件流中的实际事实相互验证。
    private void assertSnapshot(String message,int round,String id)throws Exception{
        // 查询聊天消息的实际数据，供接口结果或业务状态断言使用。
        var data=JSON.readTree(jdbc.queryForObject("SELECT metadata_json FROM ai_chat_message WHERE message_no=?",String.class,message));
        // 核对 JSON 中的导购轮次标识 / 导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(data.path("guideTurnId").asText()).isEqualTo(id);assertThat(data.path("guideRound").asInt()).isEqualTo(round);
        // 核对 JSON 中的导购Slots / scenario，确认实际业务数据符合本场景的期望值。
        assertThat(data.path("guideSlots").path("scenario").asText()).isEqualTo("commute");
    }
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    private static HttpServer model(){try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/chat/completions",exchange->{try(exchange){exchange.getRequestBody().readAllBytes();CALLS.incrementAndGet();
            // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
            if(MODE.get().equals("STALL")){entered.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
            // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
            byte[] data="data: {\"choices\":[{\"delta\":{\"content\":\"Synthetic guide answer\"}}]}\n\ndata: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            exchange.getResponseHeaders().set("Content-Type","text/event-stream");exchange.sendResponseHeaders(200,data.length);exchange.getResponseBody().write(data);}});
        // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
        server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    record Session(String no,String cookie,String token){}
}
