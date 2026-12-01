package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.application.*;
// 引入 AssistantRequestFingerprintService，从应用服务边界验证实际业务流程。
import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
// 引入共享模型和错误的领域或应用类型，供本集成场景使用。
import com.example.smartmall.shared.error.*;
// 引入 SseEmitter，为本场景提供所需的运行或测试能力。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
// 替换目标 Bean，隔离模型或不可控外部边界。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
        "smart-mall.model.daily-budget.chat-calls=2", "smart-mall.model.daily-budget.embedding-calls=3", "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证小时配额使用即时发布的配置，并约束两条可触发模型的 HTTP 路由。
class AssistantRequestRateSettingsFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticAssistantRateFence123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("assistant_request_rate_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    // 定义配置键场景常量，为后续业务输入与断言提供稳定基准。
    static final String KEY="assistant.hourly-request-limits";
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> internal=new ArrayList<>();

    // 注入 fingerprints 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AssistantRequestFingerprintService fingerprints;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @MockitoBean RagChatStreamService streams;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @MockitoBean GuideChatStreamService guides;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @MockitoBean GuideProposalService proposals;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @MockitoBean GuideProposalTransactionService confirmations;
    // 创建正常打开的响应，保存本步骤需要的状态或隔离测试对象。
    final java.util.concurrent.atomic.AtomicInteger normalOpened=new java.util.concurrent.atomic.AtomicInteger();
    // 创建导购Opened，保存本步骤需要的状态或隔离测试对象。
    final java.util.concurrent.atomic.AtomicInteger guideOpened=new java.util.concurrent.atomic.AtomicInteger();
    // 定义会话场景常量，为后续业务输入与断言提供稳定基准。
    static final String SESSION="01ARZ3NDEKTSV4RRFFQ69G5FAV";
    // 定义事件流场景常量，为后续业务输入与断言提供稳定基准。
    static final String STREAM="/api/v1/assistant/chat/stream";
    // 定义预览场景常量，为后续业务输入与断言提供稳定基准。
    static final String PREVIEW="/api/v1/assistant/sessions/"+SESSION+"/guide-proposals";
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证小时配额使用即时发布的配置，并约束两条可触发模型的 HTTP 路由。
    void hourlyQuotaUsesLivePublishedSettingsAndGatesBothModelCapableHttpRoutes()throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        when(streams.open(any(),any(),any())).thenAnswer(i->{normalOpened.incrementAndGet();if(i.<com.example.smartmall.rag.api.ChatStreamRequest>getArgument(0).message().equals("synthetic reject"))throw new ApiException(ErrorCode.STATE_CONFLICT,"Synthetic downstream rejection.");return emitter();});
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        when(guides.open(any(),any(),any())).thenAnswer(i->{guideOpened.incrementAndGet();return emitter();});
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        when(streams.replay(anyString(),any(),any())).thenAnswer(i->emitter());
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login(1),customer=login(2),operator=login(3),otherAdmin=login(4);
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        long remaining=3600-Instant.now().getEpochSecond()%3600;if(remaining<45)Thread.sleep((remaining+1)*1000);
        // 保存访客会话夹具键，供后续步骤读取、传递或核对本次业务结果。
        String guestKey=key(fingerprints.forGuestPeer("127.0.0.1")),userKey=key(fingerprints.forUser(949002)),otherKey=key(fingerprints.forUser(949003));
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous-read",null,"GET",path(),null,401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-read",customer,"GET",path(),null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("operator-publish",operator,"POST",path(),body(0,2,3),403);
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        var forged=issuer.issue(949002,"synthetic-hourly-forged",List.of("PLATFORM_ADMIN")).value();
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        request("signed-high-claim-denied",forged,"POST",path(),body(0,2,3),403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var initial=data(request("deployment-defaults",admin,"GET",path(),null,200));
        // 核对 JSON 中的effective / 知识源标识，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("source").asText()).isEqualTo("DEPLOYMENT_DEFAULT");
        // 核对 JSON 中的effective / limits / 访客会话夹具请求记录PerHour，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("limits").path("guestRequestsPerHour").asInt()).isEqualTo(20);
        // 核对 JSON 中的effective / limits / 用户身份请求记录PerHour，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("limits").path("userRequestsPerHour").asInt()).isEqualTo(100);
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("guest-default-first",null,STREAM,chat(),200,Map.of());assistant("guest-default-second",null,STREAM,chat(),200,Map.of());
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        assertCount(guestKey,2);var before=redis.opsForHash().entries(guestKey);Long ttl=redis.getExpire(guestKey);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var published=request("publish-lower-retains-used",admin,"POST",path(),body(0,2,3),200);assertAudit(1,published);
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.opsForHash().entries(guestKey)).isEqualTo(before);assertThat(redis.getExpire(guestKey)).isBetween(Math.max(0,ttl-5),ttl);
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("lowered-guest-cap-blocks-next-request",null,STREAM,chat(),429,Map.of());
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("new-guest-cookie-and-forwarded-header-cannot-bypass-peer",null,STREAM,chat(),429,Map.of("Cookie","rag_guest_key="+guestCookie((byte)1),"X-Forwarded-For","198.51.100.9","Forwarded","for=198.51.100.10"));
        // 核对正常打开的响应的数量、字段或状态约束，验证当前场景的业务结果。
        assertCount(guestKey,2);assertThat(normalOpened).hasValue(2);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("raise-guest-cap",admin,"POST",path(),body(1,3,4),200);
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("guest-preview-shares-stream-ledger",null,PREVIEW,"{\"message\":\"synthetic\"}",200,Map.of("Cookie","rag_guest_key="+guestCookie((byte)2)));
        // 核对导购Opened的数量、字段或状态约束，验证当前场景的业务结果。
        assertCount(guestKey,3);assistant("shared-cap-exhausted",null,STREAM,guide(),429,Map.of());assertThat(guideOpened).hasValue(0);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assistant("invalid-body-does-not-charge",null,STREAM,"{}",400,Map.of());assertCount(guestKey,3);
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("user-first-account-request",customer,STREAM,chat(),200,Map.of());assistant("user-second-account-request",customer,STREAM,chat(),200,Map.of("X-Forwarded-For","198.51.100.7"));
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("user-preview-shares-account-ledger",customer,PREVIEW,"{\"message\":\"synthetic\"}",200,Map.of());assistant("user-guide-stream-shares-account-ledger",customer,STREAM,guide(),200,Map.of());
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assistant("user-fifth-blocked",customer,STREAM,chat(),429,Map.of());assertCount(userKey,4);assertCount(guestKey,3);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assistant("other-user-on-same-peer-has-independent-quota",operator,STREAM,chat(),200,Map.of());assertCount(otherKey,1);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assistant("later-business-rejection-does-not-refund",operator,STREAM,chat().replace("synthetic message","synthetic reject"),409,Map.of());assertCount(otherKey,2);
        // 调用/api/v1/assistant/sessions 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("history-available-at-quota",customer,"GET","/api/v1/assistant/sessions",null,200);
        // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
        assistant("confirmation-not-charged",customer,PREVIEW+"/confirm","{\"proposalToken\":\"synthetic\",\"expectedRevision\":\"synthetic\",\"confirmed\":true}",200,Map.of());
        // 断言 HTTP 200，确认成功返回业务结果。
        var replay=http.send(build(customer,"GET",STREAM+"/synthetic/replay",null),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","replay-not-charged","status",replay.statusCode()));assertThat(replay.statusCode()).isEqualTo(200);assertCount(userKey,4);
        // 核对正常打开的响应的数量、字段或状态约束，验证当前场景的业务结果。
        verify(proposals,times(2)).preview(anyString(),any(),any(),anyString(),any());verify(confirmations).confirm(anyString(),any(),anyString(),anyString(),eq(true));assertThat(normalOpened).hasValue(6);assertThat(guideOpened).hasValue(1);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("unknown-query",admin,"GET",path()+"?userId=949001",null,400);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 400（请求校验失败）。
        request("publish-query-denied",admin,"POST",path()+"?configKey=other",body(2,3,4),400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        for(String invalid:List.of("{}","null",body(2,3,4)+" {}",body(2,3,4).replace("true","false"),body(2,3,4).replace("true","\"true\""),body(2,3,4).replace("\"guestRequestsPerHour\":3","\"guestRequestsPerHour\":3.0"),body(2,0,4),body(2,10001,10002),body(2,3,3),body(2,3,100001),body(2,3,4).replace("{","{\"confirmed\":true,"),body(2,3,4).replace("{","{\"configKey\":\"other\",")))request("strict-body-"+observations.size(),admin,"POST",path(),invalid,400);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        request("stale-version",admin,"POST",path(),body(1,3,4),409);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=1 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("audit-rejection-rolls-back-retirement-insert-and-audit",admin,"POST",path(),body(2,4,5),503);
        // 断言数据库事实：查询sys_config的实际数据，供接口结果或业务状态断言使用。
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT version_no FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(2);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=0 WHERE id=1");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var a=http.sendAsync(build(admin,"POST",path(),body(2,5,6)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build(otherAdmin,"POST",path(),body(2,7,8)),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var first=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var second=b.get(10,java.util.concurrent.TimeUnit.SECONDS);observations.add(Map.of("case","concurrent-publication-a","status",first.statusCode()));observations.add(Map.of("case","concurrent-publication-b","status",second.statusCode()));assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);assertCount(guestKey,3);assertCount(userKey,4);
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 949001)).isEqualTo(1);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        try {request("same-jwt-actor-role-revoked-read",admin,"GET",path(),null,403);request("same-jwt-actor-role-revoked-publish",admin,"POST",path(),body(3,4,5),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 949001);}
        // 查询sys_config的实际数据，供接口结果或业务状态断言使用。
        String valid=jdbc.queryForObject("SELECT value_json FROM sys_config WHERE config_key=? AND status='ACTIVE'",String.class,KEY);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('guestRequestsPerHour',0,'userRequestsPerHour',100) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("corrupt-active-document-withheld",admin,"GET",path(),null,503);assistant("corrupt-active-document-blocks-before-ledger",customer,STREAM,chat(),503,Map.of());assertCount(userKey,4);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=CAST(? AS JSON) WHERE config_key=? AND status='ACTIVE'",valid,KEY);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()){assistant("database-pool-outage-blocks-admission",customer,STREAM,chat(),503,Map.of());}assertCount(userKey,4);
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        try {assistant("redis-paused-fails-closed",customer,STREAM,chat(),503,Map.of());}finally{REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // The timed-out Lua command was already queued: unpause commits the attempt, without opening a stream.
        // 核对正常打开的响应的数量、字段或状态约束，验证当前场景的业务结果。
        assertCount(userKey,5);assertThat(normalOpened).hasValue(6);assertThat(guideOpened).hasValue(1);
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        internal.add(Map.of("case","redis-timeout-acknowledgement-uncertain","httpStatus",503,"usedBefore",4,"usedAfterRecovery",5,"businessServiceInvocationsAdded",0));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        for(int expected=3;expected<24;expected++)request("bounded-history-publication-"+(expected+1),admin,"POST",path(),body(expected,expected+10,expected+20),200);
        // 核对 JSON 中的版本号 / 历史 / 版本号，确认实际业务数据符合本场景的期望值。
        var finalRead=data(request("bounded-history-final",admin,"GET",path(),null,200));assertThat(finalRead.path("history").size()).isEqualTo(20);assertThat(finalRead.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(finalRead.path("history").get(19).path("version").asInt()).isEqualTo(5);assertThat(versions()).isEqualTo(24);assertThat(audits()).isEqualTo(24);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertCount(guestKey,3);assertCount(userKey,5);assertCount(otherKey,2);
        // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        internal.add(Map.of("case","http-admission-summary","guestUsed",3,"userUsed",5,"otherUserUsed",2,"normalServiceInvocationsIncludingOneDownstreamRejection",6,"guideServiceInvocations",1,"proposalServiceInvocations",2,"providerCalls",0));completed=true;
    }
    // 创建 SSE 发射器或响应载荷，供入口和限流测试模拟已接受事件流。
    SseEmitter emitter()throws java.io.IOException {var value=new SseEmitter(1000L);value.send(SseEmitter.event().name("end").data(Map.of("synthetic",true)));value.complete();return value;}
    // 构造幂等或缓存键，让本场景请求或 Redis 检查绑定到指定业务对象。
    String key(String fingerprint){return "smart-mall:assistant:hourly:v1:"+fingerprint;}
    // 生成固定格式的合成访客 Cookie，供匿名限流身份与会话归属验证。
    String guestCookie(byte value){byte[] bytes=new byte[32];Arrays.fill(bytes,value);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    // 调用或构造聊天路径，验证模型响应、预算或配置在真实调用中的行为。
    String chat(){return "{\"sessionId\":\""+SESSION+"\",\"message\":\"synthetic message\"}";}
    // 封装导购的业务调用与数据读取，供场景组合真实接口并检查响应。
    String guide()throws Exception {var value=(com.fasterxml.jackson.databind.node.ObjectNode)JSON.readTree(chat());value.putObject("guideTurn").put("requestId",UUID.randomUUID().toString()).put("expectedRevision",UUID.randomUUID().toString());return value.toString();}
    // 核对数量，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertCount(String key,int count){assertThat(redis.opsForHash().get(key,"c")).isEqualTo(Integer.toString(count));}
    // 调用可触发模型的助手接口，检查当前入口配置、小时配额和业务响应。
    HttpResponse<String> assistant(String name,String token,String path,String body,int status,Map<String,String> extra)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(15)).header("Content-Type","application/json").header("Origin","http://localhost:5173");if(token!=null)builder.header("Authorization","Bearer "+token);extra.forEach(builder::header);
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var response=http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==429){assertThat(Long.parseLong(response.headers().firstValue("Retry-After").orElseThrow())).isBetween(1L,3600L);assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-008");assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");}
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==503){assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");}
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("value_cipher","value_json","jdbc:","HikariPool","synthetic model settings audit rejection");return response;
    }
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    String path(){return "/api/v1/admin/platform/assistant-request-rate-settings";}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    String body(int expected,int chat,int embedding){return "{\"confirmed\":true,\"expectedVersion\":"+expected+",\"guestRequestsPerHour\":"+chat+",\"userRequestsPerHour\":"+embedding+"}";}
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures() {
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=4;n++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic model settings','ACTIVE')",949000+n,"model_settings_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",949000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));
        }
        // 插入sys_config夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_config(id,config_key,version_no,value_json,is_sensitive,status,effective_at,created_by) VALUES (949101,'synthetic.other',1,JSON_OBJECT('marker','never-return-this'),0,'ACTIVE',UTC_TIMESTAMP(3),949001)");
        // 建立测试故障控制表，通过开关控制后续 SQL 失败时机。
        jdbc.execute("CREATE TABLE synthetic_budget_fault (id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_budget_fault VALUES (1,0)");
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("""
                CREATE TRIGGER reject_synthetic_budget_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW
                BEGIN
                  IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='ASSISTANT_REQUEST_RATE_SETTINGS'
                    AND NEW.actor_user_id IN (949001,949004) AND (SELECT enabled FROM synthetic_budget_fault WHERE id=1)=1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic model settings audit rejection';
                  END IF;
                END
                """);
    }
    // 查询versions的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='SYS_CONFIG_UPDATE' AND target_type='ASSISTANT_REQUEST_RATE_SETTINGS'",Integer.class);}
    // 核对审计动作、角色及目标字段，确认业务成功后留下正确责任记录。
    void assertAudit(int version,HttpResponse<String> response) {
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code,a.result_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='ASSISTANT_REQUEST_RATE_SETTINGS' AND c.config_key=? AND c.version_no=?",KEY,version);
        // 核对数据库结果行与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(949001L);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("result_code","SUCCESS")
                .containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    @AfterEach void archive()throws Exception {
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path out=Path.of(System.getProperty("smartmall.gate.assistant-request-rate-settings-actor-final-authority-output","target/gates/assistant-request-rate-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"generatedAt",Instant.now().toString(),"requests",observations,"internalChecks",internal,
                "scope","Isolated MySQL/Redis, real HTTP login/current authority/settings/audit/Redis rate admission, mocked stream/proposal/confirmation application services; wire is synthetic, no provider traffic",
                "limitations","No real RAG/guide business persistence or provider calls in this scenario; downstream services mocked explicitly; settings snapshot and counter are not a distributed transaction; separate real journey regressions required"));
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","model_settings_"+n,"password",PASSWORD)))).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 按指定故障计划构造测试配置或依赖，使工作进程使用独立且可控的运行参数。
    HttpRequest build(String token,String method,String path,String body) {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径；声明 JSON 请求体格式。
        if(token!=null)builder.header("Authorization","Bearer "+token);if(body!=null)builder.header("Content-Type","application/json");
        // 返回HTTP 请求构造器HTTP 方法，供调用方继续业务验证。
        return builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build();
    }
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> request(String name,String token,String method,String path,String body,int status)throws Exception {
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(build(token,method,path,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("never-return-this","value_cipher","value_json","created_by","synthetic model settings audit rejection","SQLSTATE","jdbc:","password_hash");
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200 && path.startsWith("/api/v1/admin/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
        if(status==503)assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");return response;
    }
}

