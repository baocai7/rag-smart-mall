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
// 本集成测试验证版本化模型预算发布即时影响调用准入，配置修改与审计保持原子性。
class ModelBudgetSettingsFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticModelBudgetFence123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("model_budget_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.bootstrap.model.RedisModelCallBudget budget;
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    // 定义配置键场景常量，为后续业务输入与断言提供稳定基准。
    static final String KEY="model.daily-call-budget";
    // 定义聊天场景常量，为后续业务输入与断言提供稳定基准。
    static final String CHAT="smart-mall:model:{daily-budget}:CHAT";
    // 定义向量生成场景常量，为后续业务输入与断言提供稳定基准。
    static final String EMBEDDING="smart-mall:model:{daily-budget}:EMBEDDING";
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> internal=new ArrayList<>();

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证版本化模型预算发布即时影响调用准入，配置修改与审计保持原子性。
    void publishesVersionedLimitsWithLiveAdmissionAndAtomicAudit()throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();String admin=login(1),customer=login(2),operator=login(3),otherAdmin=login(4);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous-read",null,"GET",path(),null,401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-read",customer,"GET",path(),null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("operator-publish",operator,"POST",path(),body(0,1,1),403);
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        var forged=issuer.issue(949002,"synthetic-budget-forged",List.of("PLATFORM_ADMIN")).value();
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        request("signed-high-claim-denied",forged,"POST",path(),body(0,1,1),403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var initial=data(request("initial-effective",admin,"GET",path(),null,200));
        // 核对 JSON 中的effective / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("version").asInt()).isZero();
        // 核对 JSON 中的effective / 知识源标识，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("source").asText()).isEqualTo("DEPLOYMENT_DEFAULT");
        // 核对 JSON 中的历史，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("history").size()).isZero();
        // 核对 JSON 中的effective / limits / 聊天客户端Calls，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("limits").path("chatCalls").asInt()).isEqualTo(2);
        // 核对初始业务快照的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(initial.toString()).doesNotContain("synthetic.other","never-return-this");
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        internal.add(Map.of("case","production-internal-budget-admissions","chat",1,"embedding",1));
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var before=data(request("used-before-publication",admin,"GET","/api/v1/admin/platform/model-budget",null,200));
        // 核对 JSON 中的聊天客户端上限，确认实际业务数据符合本场景的期望值。
        assertUsed(before,1,1);assertThat(before.path("chatLimit").asInt()).isEqualTo(2);
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        String day=Objects.toString(redis.opsForHash().get(CHAT,"day"));
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        Long ttl=redis.getExpire(CHAT);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var published=request("publish-zero-chat",admin,"POST",path(),body(0,0,2),200);
        // 核对 JSON 中的版本号，确认实际业务数据符合本场景的期望值。
        assertThat(data(published).path("version").asInt()).isEqualTo(1);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(1,published);
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(CHAT,"used")).isEqualTo("1");
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(CHAT,"day")).isEqualTo(day);
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.getExpire(CHAT)).isBetween(Math.max(0,ttl-10),ttl);
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var after=data(request("new-limits-old-used",admin,"GET","/api/v1/admin/platform/model-budget",null,200));
        // 核对 JSON 中的聊天客户端上限 / 向量生成上限，确认实际业务数据符合本场景的期望值。
        assertThat(after.path("chatLimit").asInt()).isZero();assertThat(after.path("embeddingLimit").asInt()).isEqualTo(2);
        // 核对 JSON 中的resetsAt / resetsAt，确认实际业务数据符合本场景的期望值。
        assertUsed(after,1,1);assertThat(after.path("resetsAt").asText()).isEqualTo(before.path("resetsAt").asText());
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        internal.add(Map.of("case","published-caps-gate-production-admission","chatBlocked",true,"embeddingSecondAllowedThirdBlocked",true));
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("unknown-query",admin,"GET",path()+"?userId=949001",null,400);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 400（请求校验失败）。
        request("publish-query-denied",admin,"POST",path()+"?configKey=other",body(1,1,1),400);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String invalid:List.of("{}","null",body(1,1,1)+" {}",body(1,1,1).replace("true","false"),
                // 构造场景请求数据，提供业务接口要求的字段与版本前提。
                body(1,1,1).replace("true","\"true\""),body(1,1,1).replace("\"chatCalls\":1","\"chatCalls\":1.0"),
                // 构造场景请求数据，提供业务接口要求的字段与版本前提。
                body(1,-1,1),body(1,1000001,1),body(1,1,1).replace("{","{\"creatorId\":949001,"),
                // 构造场景请求数据，提供业务接口要求的字段与版本前提。
                body(1,1,1).replace("{","{\"confirmed\":true,")))
            // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
            request("strict-body-"+observations.size(),admin,"POST",path(),invalid,400);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        request("stale-version",admin,"POST",path(),body(0,1,1),409);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(1);assertThat(audits()).isEqualTo(1);

        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var a=http.sendAsync(build(admin,"POST",path(),body(1,5,6)),HttpResponse.BodyHandlers.ofString());
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var b=http.sendAsync(build(otherAdmin,"POST",path(),body(1,7,8)),HttpResponse.BodyHandlers.ofString());
        // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
        var first=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var second=b.get(10,java.util.concurrent.TimeUnit.SECONDS);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent-publication-a","status",first.statusCode()));
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent-publication-b","status",second.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        // 断言数据库事实：统计sys_config的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(1);
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertUsed(data(request("concurrent-publish-preserves-used",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);

        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=1 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("audit-rejection-rolls-back-retirement-and-insert",admin,"POST",path(),body(2,3,0),503);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        // 断言数据库事实：查询sys_config的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT version_no FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(2);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=0 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var restored=request("publish-after-audit-recovery",admin,"POST",path(),body(2,3,0),200);assertAudit(3,restored);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertUsed(data(request("zero-embedding-keeps-used",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);

        // Warm cached method permission is insufficient: the service queries current database authority.
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 949001)).isEqualTo(1);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            request("same-jwt-actor-role-revoked-read",admin,"GET",path(),null,403);
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            request("same-jwt-actor-role-revoked-publish",admin,"POST",path(),body(3,3,4),403);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 949001);}
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        request("actor-role-restored",admin,"GET",path(),null,200);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('chatCalls',-1,'embeddingCalls',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("corrupt-active-settings-read",admin,"GET",path(),null,503);
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("corrupt-active-settings-budget",admin,"GET","/api/v1/admin/platform/model-budget",null,503);
        // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT))
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('chatCalls',3,'embeddingCalls',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("settings-repair",admin,"GET",path(),null,200);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            request("database-pool-unavailable",admin,"POST",path(),body(3,3,4),503);
        }
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("database-recovery",admin,"GET",path(),null,200);
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
            org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.snapshot()).isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
            // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 503（依赖不可用）。
            request("redis-outage-budget",admin,"GET","/api/v1/admin/platform/model-budget",null,503);
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        } finally {REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertUsed(data(request("redis-recovery",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        internal.add(Map.of("case","redis-pause-production-budget-fails-closed","recoveredChatUsed",1,"recoveredEmbeddingUsed",2));

        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int expected=3;expected<24;expected++) {
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            request("version-history-publication-"+(expected+1),admin,"POST",path(),body(expected,expected+10,expected+20),200);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var finalRead=data(request("bounded-history",admin,"GET",path(),null,200));
        // 核对 JSON 中的effective / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(finalRead.path("effective").path("version").asInt()).isEqualTo(24);
        // 核对 JSON 中的历史，确认实际业务数据符合本场景的期望值。
        assertThat(finalRead.path("history").size()).isEqualTo(20);
        // 核对 JSON 中的历史 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(finalRead.path("history").get(0).path("version").asInt()).isEqualTo(24);
        // 核对 JSON 中的历史 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(finalRead.path("history").get(19).path("version").asInt()).isEqualTo(5);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(24);assertThat(audits()).isEqualTo(24);
        // 断言数据库事实：统计sys_config的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='RETIRED'",Integer.class,KEY)).isEqualTo(23);
        // 调用/api/v1/admin/platform/model-budget 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertUsed(data(request("final-used-preserved",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);
        // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
    }
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    String path(){return "/api/v1/admin/platform/model-call-budget-settings";}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    String body(int expected,int chat,int embedding){return "{\"confirmed\":true,\"expectedVersion\":"+expected+",\"chatCalls\":"+chat+",\"embeddingCalls\":"+embedding+"}";}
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
                  IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='MODEL_CALL_BUDGET_SETTINGS'
                    AND NEW.actor_user_id IN (949001,949004) AND (SELECT enabled FROM synthetic_budget_fault WHERE id=1)=1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic model settings audit rejection';
                  END IF;
                END
                """);
    }
    // 查询versions的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='SYS_CONFIG_UPDATE' AND target_type='MODEL_CALL_BUDGET_SETTINGS'",Integer.class);}
    // 核对已用量，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertUsed(JsonNode n,int chat,int embedding){assertThat(n.path("chatUsed").asInt()).isEqualTo(chat);assertThat(n.path("embeddingUsed").asInt()).isEqualTo(embedding);}
    // 核对审计动作、角色及目标字段，确认业务成功后留下正确责任记录。
    void assertAudit(int version,HttpResponse<String> response) {
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code,a.result_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='MODEL_CALL_BUDGET_SETTINGS' AND c.config_key=? AND c.version_no=?",KEY,version);
        // 核对数据库结果行与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(949001L);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("result_code","SUCCESS")
                .containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    @AfterEach void archive()throws Exception {
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path out=Path.of(System.getProperty("smartmall.gate.model-budget-settings-actor-final-authority-output","target/gates/model-budget-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"internalChecks",internal,
                "scope","New isolated MySQL/Redis, real HTTP login and settings publication/current budget endpoint; internal production budget.consume/snapshot calls without provider traffic",
                "limitations","No fees, arbitrary configuration, real provider or current database writes; no frontend/full-system acceptance; counters and cap read are not a distributed transaction"));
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
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
        if(status==503)assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");return response;
    }
}

