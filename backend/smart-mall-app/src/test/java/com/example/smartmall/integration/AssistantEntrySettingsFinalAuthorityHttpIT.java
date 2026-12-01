package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AccessTokenIssuer 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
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
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "smart-mall.model.daily-budget.chat-calls=100", "smart-mall.model.daily-budget.embedding-calls=1000", "smart-mall.chat.request-timeout=6s", "smart-mall.chat.max-retries=0", "smart-mall.rag.stream.timeout=20s", "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证助手入口关闭阻止新请求，同时已接受事件流和归属内读取仍可正常完成。
class AssistantEntrySettingsFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticAssistantEntryFence123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("assistant_entry_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.chat.base-url",AssistantEntrySettingsFinalAuthorityHttpIT::providerUrl);
        // 注册 smart-mall.chat.api-key 的测试值；注册 synthetic-entry-placeholder 的测试值。
        r.add("smart-mall.chat.api-key",()->"synthetic-entry-placeholder");
        // 注册 smart-mall.chat.model-name 的测试值；注册 synthetic-entry-model 的测试值。
        r.add("smart-mall.chat.model-name",()->"synthetic-entry-model");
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
    // 注入 pool 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired HikariDataSource pool;
    // 注入 issuer 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AccessTokenIssuer issuer;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.bootstrap.model.RedisModelCallBudget budget;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    // 保存检索，供后续步骤读取、传递或核对本次业务结果。
    com.example.smartmall.rag.application.RagKnowledgeRetrievalPort retrieval;
    // 定义配置键场景常量，为后续业务输入与断言提供稳定基准。
    static final String KEY="assistant.entry-flags";
    // 定义内容场景常量，为后续业务输入与断言提供稳定基准。
    static final String CONTENT="Synthetic entry gate warranty evidence.";
    // 定义ORIGIN场景常量，为后续业务输入与断言提供稳定基准。
    static final String ORIGIN="http://localhost:5173";
    // 保存服务商，供后续步骤读取、传递或核对本次业务结果。
    static com.sun.net.httpserver.HttpServer provider;
    // 保存测试执行器，供后续步骤读取、传递或核对本次业务结果。
    static java.util.concurrent.ExecutorService threads;
    // 定义服务商调用计数场景常量，为后续业务输入与断言提供稳定基准。
    static final java.util.concurrent.atomic.AtomicInteger CALLS=new java.util.concurrent.atomic.AtomicInteger();
    // 定义HOLD场景常量，为后续业务输入与断言提供稳定基准。
    static final java.util.concurrent.atomic.AtomicBoolean HOLD=new java.util.concurrent.atomic.AtomicBoolean(false);
    // 定义ENTERED场景常量，为后续业务输入与断言提供稳定基准。
    static final java.util.concurrent.CountDownLatch ENTERED=new java.util.concurrent.CountDownLatch(1), RELEASE=new java.util.concurrent.CountDownLatch(1);
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> facts=new ArrayList<>();
    // 返回本地模拟服务商地址，使应用的真实 HTTP 客户端访问可控端点。
    static synchronized String providerUrl(){if(provider==null)try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        provider=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        // 为模拟 HTTP 服务指定执行线程池，以支持并发与阻塞故障场景。
        threads=java.util.concurrent.Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"synthetic-entry-provider");t.setDaemon(true);return t;});provider.setExecutor(threads);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        provider.createContext("/v1/chat/completions",exchange->{CALLS.incrementAndGet();try{
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            exchange.getRequestBody().readAllBytes();exchange.getResponseHeaders().set("Content-Type","text/event-stream");exchange.sendResponseHeaders(200,0);
            // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
            var out=exchange.getResponseBody();out.write(": ready\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            if(HOLD.get()){ENTERED.countDown();if(!RELEASE.await(12,java.util.concurrent.TimeUnit.SECONDS))throw new java.io.IOException("Synthetic release timeout");}
            // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
            out.write("data: {\"choices\":[{\"delta\":{\"content\":\"Synthetic entry answer\"}}]}\n\ndata: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        }catch(InterruptedException e){Thread.currentThread().interrupt();}catch(java.io.IOException e){/* Cancellation closes only this synthetic exchange. */}finally{exchange.close();}});
        // 启动本地合成服务商，让生产 HTTP 客户端访问可控响应。
        provider.start();
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(java.io.IOException e){throw new IllegalStateException("Synthetic provider failed",e);}return "http://127.0.0.1:"+provider.getAddress().getPort()+"/v1";}
    // 关闭模拟服务商及线程资源，使测试上下文可以正常结束。
    @AfterAll static void closeProvider(){RELEASE.countDown();if(provider!=null)provider.stop(0);if(threads!=null)threads.shutdownNow();}
    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证助手入口关闭阻止新请求，同时已接受事件流和归属内读取仍可正常完成。
    void entrySwitchesGateNewPostsWhileAcceptedStreamsAndOwnedReadsSurvive()throws Exception{
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();String admin=login(1),user=login(2),operator=login(3),otherAdmin=login(4),otherUser=login(5);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertCapabilities(null,null,true,true,true,"public-compatible-default");
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous-management",null,null,"GET",settings(),null,401);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        request("operator-management-denied",operator,null,"POST",settings(),body(0,false,false,false),403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        String forged=issuer.issue(951003,"synthetic-entry-forged",List.of("PLATFORM_ADMIN")).value();request("high-claim-denied",forged,null,"GET",settings(),null,403);
        // 调用/api/v1/assistant/sessions 接口并保存结果供后续验证，预期 201（成功创建记录）。
        var userSession=data(request("create-user-session",user,null,"POST","/api/v1/assistant/sessions","{}",201)).path("sessionId").asText();
        // 调用/api/v1/assistant/sessions 接口并保存结果供后续验证，预期 201（成功创建记录）。
        var guestResponse=request("create-guest-session",null,null,"POST","/api/v1/assistant/sessions","{}",201);
        // 调用场景业务接口并保存结果供后续验证。
        String guestSession=data(guestResponse).path("sessionId").asText(), cookie=guestResponse.headers().allValues("Set-Cookie").stream().filter(s->s.startsWith("rag_guest_key=")).findFirst().orElseThrow().split(";",2)[0];
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var guestCompleted=request("default-guest-chat",null,cookie,"POST",stream(),chat(guestSession),200);assertCompleted(guestCompleted);
        // 保存访客会话夹具链路，供后续步骤读取、传递或核对本次业务结果。
        String guestTrace=traceOf(guestCompleted);
        // 调用场景业务接口并保存结果供后续验证。
        var put=JSON.createObjectNode();put.putNull("expectedRevision");put.putObject("guideSlots").put("budgetMax",100);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var seededState=data(request("explicit-initial-guide-preference",user,null,"PUT",state(userSession),put.toString(),200));String revision=seededState.path("revision").asText();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        HOLD.set(true);var running=http.sendAsync(build(user,null,"POST",stream(),chat(userSession)),HttpResponse.BodyHandlers.ofString());
        // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
        assertThat(ENTERED.await(5,java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var v1=request("disable-only-chat-while-stream-held",admin,null,"POST",settings(),body(0,false,true,true),200);assertAudit(1,v1);
        // 断言 HTTP 200，确认成功返回业务结果。
        HOLD.set(false);RELEASE.countDown();var completed=running.get(12,java.util.concurrent.TimeUnit.SECONDS);observations.add(Map.of("case","accepted-stream-finishes-after-switch","status",completed.statusCode()));assertThat(completed.statusCode()).isEqualTo(200);assertCompleted(completed);String userTrace=traceOf(completed);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(2);
        // 保存稳定状态快照，供后续步骤读取、传递或核对本次业务结果。
        var stable=generationFacts();
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("new-user-chat-disabled",user,null,"POST",stream(),chat(userSession),503);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        var guestBlocked=request("new-guest-chat-disabled",null,cookie,"POST",stream(),chat(guestSession),503);assertThat(guestBlocked.headers().allValues("Set-Cookie")).isEmpty();
        // 核对生成事实记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(generationFacts()).isEqualTo(stable);facts.add(Map.of("case","disabled-chat-no-generation-side-effects","snapshot",stable));
        // 调用场景业务接口并保存结果供后续验证。
        var previewBody=JSON.createObjectNode().put("expectedRevision",revision).put("message","清空预算").put("updateMode","MERGE");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var preview=data(request("guide-independent-of-chat-toggle",user,null,"POST",proposals(userSession),previewBody.toString(),200));
        // 核对 JSON 中的outcome / 偏好提案知识源，确认实际业务数据符合本场景的期望值。
        assertThat(preview.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(preview.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");
        // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
        String confirm=JSON.writeValueAsString(Map.of("proposalToken",preview.path("proposalToken").asText(),"expectedRevision",preview.path("expectedRevision").asText(),"confirmed",true));
        // 调用/confirm 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var confirmed=data(request("guide-confirmation-while-chat-disabled",user,null,"POST",proposals(userSession)+"/confirm",confirm,200));String confirmedRevision=confirmed.path("revision").asText();
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(confirmed.path("guideRound").asInt()).isZero();assertThat(CALLS.get()).isEqualTo(2);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var v2=request("chat-on-guide-and-guest-off",admin,null,"POST",settings(),body(1,true,false,false),200);assertAudit(2,v2);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertCapabilities(null,null,true,false,false,"public-independent-switches");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        var second=request("authenticated-chat-remains-enabled",user,null,"POST",stream(),chat(userSession),200);assertCompleted(second);assertThat(CALLS.get()).isEqualTo(3);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        stable=generationFacts();var currentState=data(request("read-state-before-blocked-guide",user,null,"GET",state(userSession),null,200));
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("guest-flag-blocks-standard-chat",null,cookie,"POST",stream(),chat(guestSession),503);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var guide=JSON.readTree(chat(userSession));((com.fasterxml.jackson.databind.node.ObjectNode)guide).putObject("guideTurn").put("requestId",UUID.randomUUID().toString()).put("expectedRevision",confirmedRevision);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("guide-chat-blocked-before-admission",user,null,"POST",stream(),guide.toString(),503);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("guide-preview-blocked",user,null,"POST",proposals(userSession),previewBody.toString(),503);
        // 调用/confirm 接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("confirmation-post-retry-also-blocked",user,null,"POST",proposals(userSession)+"/confirm",confirm,503);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("guest-guide-preview-blocked",null,cookie,"POST",proposals(guestSession),JSON.createObjectNode().put("message","清空预算").put("updateMode","MERGE").putNull("expectedRevision").toString(),503);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-cannot-publish-switches",user,null,"POST",settings(),body(2,false,false,false),403);
        // 核对生成事实记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(generationFacts()).isEqualTo(stable);assertThat(data(request("blocked-guide-state-unchanged",user,null,"GET",state(userSession),null,200))).isEqualTo(currentState);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var v3=request("disable-all-new-entries",admin,null,"POST",settings(),body(2,false,false,false),200);assertAudit(3,v3);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertCapabilities(null,null,false,false,false,"public-all-disabled");
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("all-disabled-user-chat",user,null,"POST",stream(),chat(userSession),503);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("all-disabled-guide-post",user,null,"POST",stream(),guide.toString(),503);
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        var userHistory=data(request("owned-history-survives",user,null,"GET","/api/v1/assistant/sessions/"+userSession+"/messages",null,200));assertThat(userHistory.path("items").size()).isEqualTo(4);
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        var guestHistory=data(request("owned-guest-history-survives",null,cookie,"GET","/api/v1/assistant/sessions/"+guestSession+"/messages",null,200));assertThat(guestHistory.path("items").size()).isEqualTo(2);
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 200（成功返回业务结果）。
        assertCompleted(request("owned-user-replay-survives",user,null,"GET",replay(userTrace),null,200));
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 200（成功返回业务结果）。
        assertCompleted(request("owned-guest-replay-survives",null,cookie,"GET",replay(guestTrace),null,200));
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 404（资源不存在或不可见）。
        request("replay-still-rejects-other-user",otherUser,null,"GET",replay(userTrace),null,404);
        // 创建其他访客 Cookie，保存本步骤需要的状态或隔离测试对象。
        String foreignCookie="rag_guest_key="+Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 404（资源不存在或不可见）。
        request("replay-still-rejects-other-guest",null,foreignCookie,"GET",replay(guestTrace),null,404);
        // 核对 JSON 中的导购修订号 / 导购轮次，确认实际业务数据符合本场景的期望值。
        var reset=data(request("state-reset-allowed-while-disabled",user,null,"POST",state(userSession)+"/reset",JSON.writeValueAsString(Map.of("expectedRevision",confirmedRevision)),200));assertThat(reset.path("revision").asText()).isNotEqualTo(confirmedRevision);assertThat(reset.path("guideRound").asInt()).isZero();
        // 核对生成事实记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(generationFacts()).isEqualTo(stable);facts.add(Map.of("case","old-streams-history-replay-survive-entry-disable","snapshot",stable));
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("public-query-rejected",null,null,"GET",caps()+"?configKey=other",null,400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("admin-query-rejected",admin,null,"GET",settings()+"?role=PLATFORM_ADMIN",null,400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        for(String invalid:List.of("{}","null",body(3,true,true,true)+" {}",body(3,true,true,true).replace("\"confirmed\":true","\"confirmed\":false"),body(3,true,true,true).replace("\"aiChat\":true","\"aiChat\":\"true\""),body(3,true,true,true).replace("{","{\"confirmed\":true,"),body(3,true,true,true).replace("{","{\"key\":\"other\",")))request("strict-body-"+observations.size(),admin,null,"POST",settings(),invalid,400);
        // 断言数据库事实：切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_entry_fault SET enabled=1 WHERE id=1");request("audit-failure-rolls-back-version",admin,null,"POST",settings(),body(3,true,true,true),503);assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);jdbc.update("UPDATE synthetic_entry_fault SET enabled=0 WHERE id=1");
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 951001)).isEqualTo(1);
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try{request("same-jwt-actor-role-revoked-read",admin,null,"GET",settings(),null,403);request("same-jwt-actor-role-revoked-publish",admin,null,"POST",settings(),body(3,true,true,true),403);assertCapabilities(null,null,false,false,false,"public-projection-does-not-need-config-permission");}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 951001);}
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('aiChat','false','aiGuide',false,'guestAiChat',false) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 核对生成事实记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        request("corrupt-public-settings-fail-closed",null,null,"GET",caps(),null,503);request("corrupt-entry-fails-before-generation",user,null,"POST",stream(),chat(userSession),503);assertThat(generationFacts()).isEqualTo(stable);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=CAST(? AS JSON) WHERE config_key=? AND status='ACTIVE'",flags(false,false,false),KEY);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()){request("database-unavailable-is-not-default-on",admin,null,"GET",settings(),null,503);}
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("database-recovery",admin,null,"GET",settings(),null,200);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var a=http.sendAsync(build(admin,null,"POST",settings(),body(3,true,false,false)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build(otherAdmin,null,"POST",settings(),body(3,false,true,false)),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var one=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var two=b.get(10,java.util.concurrent.TimeUnit.SECONDS);observations.add(Map.of("case","concurrent-publication-a","status",one.statusCode()));observations.add(Map.of("case","concurrent-publication-b","status",two.statusCode()));assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(versions()).isEqualTo(4);assertThat(audits()).isEqualTo(4);var winner=data(one.statusCode()==200?one:two).path("flags");assertThat(data(request("public-flags-match-published-winner",null,null,"GET",caps(),null,200))).isEqualTo(winner);
        // 断言数据库事实：统计sys_config的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(1);
        // 断言生成事实记录为零，确认失败或拒绝路径没有额外副作用。
        assertThat(generationFacts()).isEqualTo(stable);assertThat(budget.snapshot().chatUsed()).isEqualTo(3);assertThat(budget.snapshot().embeddingUsed()).isZero();
    }
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures(){
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(int n=1;n<=5;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic entry settings','ACTIVE')",951000+n,"assistant_entry_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",951000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN","CUSTOMER").get(n-1));}
        // 插入私有文件元数据夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type) VALUES (95200002,'synthetic-entry','entry.txt','entry.txt','text/plain',100,UNHEX(SHA2('entry-fixture',256)),'KNOWLEDGE')");
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (95200003,'synthetic-entry','MANUAL','Synthetic gate evidence',951001)");
        // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status) VALUES (95200004,95200003,1,95200002,UNHEX(SHA2('entry-fixture',256)),'ACTIVE')");
        // 插入知识分块夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,content_hash,status) VALUES (95200005,95200003,95200004,1,'95200004:1',UNHEX(SHA2(?,256)),'INDEXED')",CONTENT);
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) SELECT 95200006,'SHOPPING_RAG','Synthetic entry prompt','Entry test',951001 WHERE NOT EXISTS (SELECT 1 FROM ai_prompt_template WHERE template_code='SHOPPING_RAG')");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) SELECT 95200007,t.id,999,'Answer from {{context}}.',UNHEX(SHA2('Answer from {{context}}.',256)),JSON_OBJECT(),'ACTIVE',951001 FROM ai_prompt_template t WHERE t.template_code='SHOPPING_RAG' AND NOT EXISTS (SELECT 1 FROM ai_prompt_version v WHERE v.template_id=t.id AND v.status='ACTIVE')");
        // 查询知识分块的实际数据，供接口结果或业务状态断言使用。
        String hash=jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=95200005",String.class);
        // 创建检索候选证据，保存本步骤需要的状态或隔离测试对象。
        var candidate=new com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.Candidate("95200003","95200004","95200005",1,1,hash,CONTENT,0.9,true,null,CONTENT,"Synthetic gate evidence",1);
        // 配置本场景需要控制的身份或检索结果，使其余应用组件仍按真实路径执行。
        org.mockito.Mockito.when(retrieval.retrieve(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any())).thenReturn(new com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.RetrievalResult(1,2,new com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.Decision(com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.DecisionType.ALLOW,List.of(candidate),"synthetic")));
        // 建立测试故障控制表，通过开关控制后续 SQL 失败时机。
        jdbc.execute("CREATE TABLE synthetic_entry_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_entry_fault VALUES(1,0)");
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("CREATE TRIGGER reject_synthetic_entry_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='ASSISTANT_ENTRY_FLAGS' AND NEW.actor_user_id IN (951001,951004) AND (SELECT enabled FROM synthetic_entry_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic entry audit refusal'; END IF; END");
    }
    // 封装平台设置的业务调用与数据读取，供场景组合真实接口并检查响应。
    String settings(){return "/api/v1/admin/platform/assistant-entry-settings";}String caps(){return "/api/v1/assistant/capabilities";}String stream(){return "/api/v1/assistant/chat/stream";}String state(String s){return "/api/v1/assistant/sessions/"+s+"/guide-state";}String proposals(String s){return "/api/v1/assistant/sessions/"+s+"/guide-proposals";}String replay(String trace){return stream()+"/"+trace+"/replay";}
    // 封装flags的业务调用与数据读取，供场景组合真实接口并检查响应。
    String flags(boolean a,boolean b,boolean c){return "{\"aiChat\":"+a+",\"aiGuide\":"+b+",\"guestAiChat\":"+c+"}";}String body(int v,boolean a,boolean b,boolean c){return "{\"confirmed\":true,\"expectedVersion\":"+v+",\"aiChat\":"+a+",\"aiGuide\":"+b+",\"guestAiChat\":"+c+"}";}
    // 调用或构造聊天路径，验证模型响应、预算或配置在真实调用中的行为。
    String chat(String s)throws Exception{return JSON.writeValueAsString(Map.of("sessionId",s,"message","保修政策是什么"));}
    // 查询versions的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ASSISTANT_ENTRY_FLAGS'",Integer.class);}
    // 读取生成链路的持久化事实，验证入口关闭或拒绝请求没有创建额外消息与调用。
    Map<String,Integer> generationFacts(){Map<String,Integer> m=new LinkedHashMap<>();for(String table:List.of("ai_chat_message","ai_trace","ai_message_citation","ai_guide_turn_commit"))m.put(table,jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));m.put("providerHttp",CALLS.get());m.put("chatUsed",budget.snapshot().chatUsed());return Map.copyOf(m);}
    // 核对Capabilities，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertCapabilities(String token,String cookie,boolean a,boolean b,boolean c,String name)throws Exception{var n=data(request(name,token,cookie,"GET",caps(),null,200));Set<String> fields=new HashSet<>();n.fieldNames().forEachRemaining(fields::add);assertThat(fields).containsExactlyInAnyOrder("aiChat","aiGuide","guestAiChat");assertThat(n.path("aiChat").isBoolean()).isTrue();assertThat(n.path("aiChat").booleanValue()).isEqualTo(a);assertThat(n.path("aiGuide").booleanValue()).isEqualTo(b);assertThat(n.path("guestAiChat").booleanValue()).isEqualTo(c);}
    // 解析指定 SSE 事件的数据载荷，用于核对完整回答与配置快照。
    List<JsonNode> eventData(String raw,String kind)throws Exception{List<JsonNode> result=new ArrayList<>();String current="";for(String line:raw.split("\\R")){if(line.startsWith("event:"))current=line.substring(6).trim();else if(line.startsWith("data:")&&current.equals(kind))result.add(JSON.readTree(line.substring(5).trim()));}return result;}
    // 核对完成，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertCompleted(HttpResponse<String> r)throws Exception{assertThat(eventData(r.body(),"token")).isNotEmpty();assertThat(eventData(r.body(),"citation")).hasSize(1);assertThat(eventData(r.body(),"done")).hasSize(1);assertThat(eventData(r.body(),"error")).isEmpty();}
    // 提取或构造链路Of，供后续业务断言准确定位当前场景数据。
    String traceOf(HttpResponse<String> r)throws Exception{String message=eventData(r.body(),"accepted").getFirst().path("messageId").asText();return jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?",String.class,message);}
    // 核对审计动作、角色及目标字段，确认业务成功后留下正确责任记录。
    void assertAudit(int v,HttpResponse<String> r){var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='ASSISTANT_ENTRY_FLAGS' AND c.config_key=? AND c.version_no=?",KEY,v);assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(951001);assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("trace_id",r.headers().firstValue("X-Trace-Id").orElseThrow());}
    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    @AfterEach void archive()throws Exception{RELEASE.countDown();Path out=Path.of(System.getProperty("smartmall.gate.assistant-entry-settings-actor-final-authority-output","target/gates/assistant-entry-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"facts",facts,"syntheticChatHttp",CALLS.get(),"scope","Actual app HTTP/settings/SSE/admission/history/SQL/Redis; synthetic retrieval fixture and loopback Chat provider; no ES recall/quality or formal provider acceptance"));}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception{var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","assistant_entry_"+n,"password",PASSWORD)))).build();var r=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",r.statusCode()));assertThat(r.statusCode()).isEqualTo(200);return data(r).path("accessToken").asText();}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    // 按指定故障计划构造测试配置或依赖，使工作进程使用独立且可控的运行参数。
    HttpRequest build(String token,String cookie,String method,String path,String body){var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(15));if(token!=null)b.header("Authorization","Bearer "+token);if(cookie!=null)b.header("Cookie",cookie);if(!method.equals("GET"))b.header("Origin",ORIGIN);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build();}
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> request(String name,String token,String cookie,String method,String path,String body,int status)throws Exception{var r=http.send(build(token,cookie,method,path,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name+" "+r.body()).isEqualTo(status);assertThat(r.body()).doesNotContain("value_cipher","value_json","created_by","synthetic entry audit refusal","SQLSTATE","jdbc:","apiKey","baseUrl");if(status==503)assertThat(JSON.readTree(r.body()).path("code").asText()).isEqualTo("ERR-009");return r;}
}
