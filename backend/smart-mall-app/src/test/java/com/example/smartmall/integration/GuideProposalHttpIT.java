package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入当前业务模块的领域或应用类型，供本集成场景使用。
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
// 引入 GuideStateService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideStateService;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 引入速率上限异常，供本集成场景调用或断言。
import com.example.smartmall.shared.error.RateLimitException;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 引入 InetSocketAddress，为本场景提供所需的运行或测试能力。
import java.net.InetSocketAddress;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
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
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real business HTTP preview and explicit confirmation with isolated synthetic dependencies. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","spring.datasource.hikari.maximum-pool-size=2","spring.datasource.hikari.connection-timeout=500","spring.data.redis.timeout=500ms","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.model-name=synthetic-chat",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.base-url=http://127.0.0.1:9/v1",
        "smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=2s",
        "smart-mall.model.daily-budget.chat-calls=100","management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false"})
// 本集成测试通过真实 HTTP 验证导购提案预览、确认、所有权、修订冲突、过期和依赖故障。
class GuideProposalHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义提示词场景常量，为后续业务输入与断言提供稳定基准。
    static final String PROMPT="Extract only explicit quoted shopping slots using the fixed application schema.";
    // 定义OUTPUT场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> OUTPUT=new AtomicReference<>(VALID);
    // 定义INPUT场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> INPUT=new AtomicReference<>(MESSAGE);
    // 建立同步信号，控制并发请求在目标业务边界进入和释放。
    static volatile CountDownLatch ENTERED=new CountDownLatch(0),RELEASE=new CountDownLatch(0);
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicBoolean BLOCK=new AtomicBoolean();
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicInteger CALLS=new AtomicInteger();static final AtomicBoolean REQUESTS_VALID=new AtomicBoolean(true);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_confirmation_it").withUsername("test").withPassword("synthetic-test");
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
    // 注入 passwords 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder passwords;
    // 注入 pool 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired HikariDataSource pool;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD="SyntheticConfirm123!",ORIGIN="http://localhost:5173";
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired StringRedisTemplate redis;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ModelCallBudgetStatusPort budget;
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    @AfterAll static void close(){MODEL.stop(0);THREADS.shutdownNow();}

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(150)
    // 通过真实 HTTP 验证导购提案预览、确认、所有权、修订冲突、过期和依赖故障。
    void previewConfirmationOwnersRevisionsExpiryAndFaultsUseRealHttp() throws Exception {
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=3;n++){
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic confirmation','ACTIVE')",930000+n,"guide_confirm_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",930000+n,n==3?"PLATFORM_ADMIN":"CUSTOMER");
        }
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (928003,'GUIDE_SLOT_EXTRACTION','Synthetic confirmation','Synthetic confirmation validation',930001)");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by,approved_by,activated_at) VALUES (928004,928003,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',930001,930002,UTC_TIMESTAMP(3))",PROMPT,PROMPT);
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929100,NULL,'confirm_root','合成电子',1),(929101,929100,'confirm_headphones','耳机',2)");
        // 插入属性定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929110,'color','颜色','OPTION',JSON_ARRAY('黑色'))");
        // 插入分类属性关联夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929110,1)");
        // 插入品牌夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929120,'confirm_brand','品牌A')");
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String a=login(1),b=login(2),admin=login(3);var guest=guest("primary-guest");var other=guest("other-guest");String id=guest.get(0),cookie=guest.get(1);
        // 调用场景业务接口并保存结果供后续验证。
        int before=CALLS.get();
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 401（未认证）。
        call("missing-owner","POST",path(id),null,null,preview(null),ORIGIN,401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        call("guest-origin-required","POST",path(id),null,cookie,preview(null),null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        call("untrusted-origin","POST",path(id),null,cookie,preview(null),"https://untrusted.invalid",403);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("other-guest-denied","POST",path(id),null,other.get(1),preview(null),ORIGIN,404);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        call("admin-nonowner-denied","POST",path(id),admin,null,preview(null),null,404);assertThat(CALLS.get()).isEqualTo(before);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var first=data(call("preview-with-empty-revision-fence","POST",path(id),null,cookie,preview(null),ORIGIN,200));
        // 核对 JSON 中的outcome / requiresConfirmation，确认实际业务数据符合本场景的期望值。
        assertThat(first.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(first.path("requiresConfirmation").asBoolean()).isTrue();
        // 核对 JSON 中的expiresInMillis，确认实际业务数据符合本场景的期望值。
        assertThat(first.path("expiresInMillis").asLong()).isBetween(1L,180000L);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var state=data(call("preview-does-not-apply-slots","GET",state(id),null,cookie,null,null,200));
        // 核对 JSON 中的夹具初始化标志 / 导购Slots，确认实际业务数据符合本场景的期望值。
        assertThat(state.path("initialized").asBoolean()).isTrue();assertThat(state.path("guideSlots").has("categoryId")).isFalse();
        // 核对 JSON 中的导购修订号，确认实际业务数据符合本场景的期望值。
        assertThat(state.path("revision").asText()).isEqualTo(base(first));
        // 调用/confirm 接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("not-confirmed","POST",path(id)+"/confirm",null,cookie,confirm(first,false),ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证。
        var stringTrue=confirm(first,true);stringTrue.put("confirmed","true");
        // 调用/confirm 接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("string-true-is-not-explicit-boolean","POST",path(id)+"/confirm",null,cookie,stringTrue,ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证。
        var forged=confirm(first,true);forged.put("guideSlots",Map.of("categoryId","1"));
        // 调用/confirm 接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("client-slots-not-accepted","POST",path(id)+"/confirm",null,cookie,forged,ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证。
        forged=confirm(first,true);forged.put("guideRound",5);
        // 调用/confirm 接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("client-round-not-accepted","POST",path(id)+"/confirm",null,cookie,forged,ORIGIN,400);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var wrong=confirm(first,true);wrong.put("expectedRevision",UUID.randomUUID().toString());
        // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("revision-binding","POST",path(id)+"/confirm",null,cookie,wrong,ORIGIN,409);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        wrong=confirm(first,true);wrong.put("proposalToken",UUID.randomUUID().toString());
        // 调用/confirm 接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("opaque-token-binding","POST",path(id)+"/confirm",null,cookie,wrong,ORIGIN,404);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("other-session-token-denied","POST",path(other.get(0))+"/confirm",null,other.get(1),confirm(first,true),ORIGIN,404);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("other-owner-confirm-denied","POST",path(id)+"/confirm",b,null,confirm(first,true),null,404);
        // 保存已应用的状态，供后续步骤读取、传递或核对本次业务结果。
        JsonNode applied;
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var executor=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用/confirm 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var one=executor.submit(()->call("concurrent-pending-confirm-one","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,200));
            // 调用/confirm 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var two=executor.submit(()->call("concurrent-pending-confirm-two","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,200));
            // 核对 JSON 中的导购修订号 / 导购修订号，确认实际业务数据符合本场景的期望值。
            applied=data(one.get());assertThat(applied.path("revision").asText()).isEqualTo(data(two.get()).path("revision").asText());
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally { executor.shutdownNow(); }
        // 核对 JSON 中的导购轮次 / 导购Slots / 分类标识，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideRound").asInt()).isZero();assertThat(applied.path("guideSlots").path("categoryId").asText()).isEqualTo("929101");
        // 核对 JSON 中的导购Slots / specs / color，确认实际业务数据符合本场景的期望值。
        assertThat(applied.path("guideSlots").path("specs").path("color").asText()).isEqualTo("黑色");
        // 提取当前状态的修订号，后续请求必须携带它才能通过乐观并发检查。
        String revision=applied.path("revision").asText();String proposalKey=proposalKey(id);
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        long priorTtl=redis.getExpire(proposalKey,TimeUnit.MILLISECONDS);
        // 调用/confirm 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var repeated=data(call("lost-response-idempotent-retry","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,200));
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(repeated.path("revision").asText()).isEqualTo(revision);assertThat(redis.getExpire(proposalKey,TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(priorTtl);
        // 调用/reset 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var reset=data(call("reset-after-confirm","POST",state(id)+"/reset",null,cookie,Map.of("expectedRevision",revision),ORIGIN,200));revision=reset.path("revision").asText();
        // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("applied-token-cannot-resurrect-after-reset","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,409);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var pending=data(call("preview-before-directory-change","POST",path(id),null,cookie,preview(revision),ORIGIN,200));
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
        // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("confirm-revalidates-current-directory","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='ENABLED',option_json=JSON_ARRAY('黑色','白色') WHERE id=929110");
        // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("changed-definition-fingerprint","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET option_json=JSON_ARRAY('黑色') WHERE id=929110");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var newer=data(call("new-preview-replaces-previous","POST",path(id),null,cookie,preview(revision),ORIGIN,200));
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("superseded-token-denied","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,404);
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        redis.expire(proposalKey(id),Duration.ofMillis(150));Thread.sleep(300);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("expired-proposal-denied","POST",path(id)+"/confirm",null,cookie,confirm(newer,true),ORIGIN,404);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        pending=data(call("preview-before-state-expiry","POST",path(id),null,cookie,preview(revision),ORIGIN,200));
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        redis.expire(stateKey(id),Duration.ofMillis(150));Thread.sleep(300);
        // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("expired-base-state-not-recreated","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        // 调用场景业务接口并保存结果供后续验证。
        var ttlGuest=guest("ttl-guest");String tid=ttlGuest.get(0),tc=ttlGuest.get(1);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var ttlPreview=data(call("ttl-initial-fence","POST",path(tid),null,tc,preview(null),ORIGIN,200));
        // 设置测试 Redis 键的 TTL，构造正常窗口或不合法过期范围。
        redis.expire(stateKey(tid),Duration.ofMillis(2500));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var capped=data(call("preview-capped-by-base-state-expiry","POST",path(tid),null,tc,preview(base(ttlPreview)),ORIGIN,200));
        // 核对 JSON 中的expiresInMillis，确认实际业务数据符合本场景的期望值。
        assertThat(capped.path("expiresInMillis").asLong()).isBetween(1L,2500L);
        // 调用场景业务接口并保存结果供后续验证。
        var fault=guest("fault-guest");String fid=fault.get(0),fc=fault.get(1);
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        var fp=data(call("fault-preview","POST",path(fid),null,fc,preview(null),ORIGIN,200));String fk=proposalKey(fid),raw=redis.opsForValue().get(fk);
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForValue().set(fk,"{corrupt",Duration.ofMinutes(1));
        // 调用/confirm 接口并保存结果供后续验证，预期 503（依赖不可用）。
        call("bad-proposal-cache-is-503","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,503);
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForValue().set(fk,raw,Duration.ofMinutes(1));
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        // 调用/confirm 接口并保存结果供后续验证，预期 503（依赖不可用）。
        try { call("redis-outage-no-success","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,503); }
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally { docker.unpauseContainerCmd(REDIS.getContainerId()).exec(); }
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("owner-db-unavailable","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,503);
        }
        // 调用/confirm 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("dependencies-recovered-confirm","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,200);
        // 调用场景业务接口并保存结果供后续验证。
        var claim=guest("claim-pending-guest");String cid=claim.get(0),cc=claim.get(1);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var cp=data(call("claim-pending-preview","POST",path(cid),null,cc,preview(null),ORIGIN,200));
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("claim-before-confirm","POST","/assistant/sessions/"+cid+"/claim",a,cc,Map.of(),null,200);
        // 调用/confirm 接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("old-owner-after-claim","POST",path(cid)+"/confirm",null,cc,confirm(cp,true),ORIGIN,404);
        // 调用/confirm 接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("new-owner-does-not-import-preview","POST",path(cid)+"/confirm",a,null,confirm(cp,true),null,404);
        // 核对 JSON 中的夹具初始化标志，确认实际业务数据符合本场景的期望值。
        var own=data(call("claimed-owner-empty-state","GET",state(cid),a,null,null,null,200));assertThat(own.path("initialized").asBoolean()).isFalse();
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        var race=guest("model-race-guest");String rid=race.get(0),rc=race.get(1);ENTERED=new CountDownLatch(1);RELEASE=new CountDownLatch(1);BLOCK.set(true);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var task=Executors.newSingleThreadExecutor();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
            var delayed=task.submit(()->call("owner-changed-during-model","POST",path(rid),null,rc,preview(null),ORIGIN,404));
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            assertThat(ENTERED.await(3,TimeUnit.SECONDS)).isTrue();
            // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            call("claim-not-blocked-by-model-transaction","POST","/assistant/sessions/"+rid+"/claim",a,rc,Map.of(),null,200);
            // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
            RELEASE.countDown();delayed.get();
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally { RELEASE.countDown();BLOCK.set(false);task.shutdownNow(); }
        // 调用场景业务接口并保存结果供后续验证。
        var resetRace=guest("reset-race-guest");String rr=resetRace.get(0),rrc=resetRace.get(1);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var rp=data(call("reset-race-initial-preview","POST",path(rr),null,rrc,preview(null),ORIGIN,200));
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        ENTERED=new CountDownLatch(1);RELEASE=new CountDownLatch(1);BLOCK.set(true);var resetExecutor=Executors.newSingleThreadExecutor();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            var delayed=resetExecutor.submit(()->call("revision-changed-during-model","POST",path(rr),null,rrc,preview(base(rp)),ORIGIN,409));
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            assertThat(ENTERED.await(3,TimeUnit.SECONDS)).isTrue();
            // 调用/reset 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            call("reset-not-blocked-by-model-transaction","POST",state(rr)+"/reset",null,rrc,Map.of("expectedRevision",base(rp)),ORIGIN,200);
            // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
            RELEASE.countDown();delayed.get();
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally { RELEASE.countDown();BLOCK.set(false);resetExecutor.shutdownNow(); }
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE session_no=?",rr);
        // 调用/confirm 接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("expired-owner-session","POST",path(rr)+"/confirm",null,rrc,confirm(rp,true),ORIGIN,404);
        incrementalJourney(b,admin);
        // 保存explicitEdits，供后续步骤读取、传递或核对本次业务结果。
        var explicitEdits=explicitEditingJourney(b,admin);
        // 直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        var empty=guest("disabled-prompt-guest");before=CALLS.get();jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var fallback=data(call("fallback-without-token","POST",path(empty.get(0)),null,empty.get(1),preview(null),ORIGIN,200));
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(fallback.path("outcome").asText()).isEqualTo("SEARCH_FALLBACK");assertThat(fallback.has("proposalToken")).isFalse();assertThat(CALLS.get()).isEqualTo(before);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(REQUESTS_VALID.get()).isTrue();assertThat(budget.snapshot().chatUsed()).isEqualTo(CALLS.get());
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 断言数据库事实：统计AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.guide-confirmation-output","target/gates/guide-explicit-edits-http.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,
                "facts",Map.of("localSyntheticChatHttpCalls",CALLS.get(),"chatBudgetUsed",budget.snapshot().chatUsed(),"messageRows",0,"traceRows",0,"guideRoundAfterConfirmation",0,"serverOwnedSlotsOnly",true,"responseLossRetrySameRevision",true,"modelCallHoldsNoOwnerLock",true,"incrementalMergeVerified",true,"explicitEdits",explicitEdits),
                "scope","Real HTTP/login/JWT/guest Origin/MySQL ownership and current catalog/Redis two-key Lua confirmation with local synthetic Chat",
                "limitations","Confirmation changes explicit short-term slots only; no chat turn advancement, message metadata, candidate chat, generated questions, formal provider or UI acceptance; no distributed MySQL/Redis transaction"));
    }
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    void incrementalJourney(String otherUser,String admin)throws Exception{
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET option_json=JSON_ARRAY('黑色','蓝色') WHERE id=929110");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929102,929100,'increment_tablet','平板',2)");
        // 插入品牌夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929121,'increment_brand_b','品牌B')");
        // 保存fresh，供后续步骤读取、传递或核对本次业务结果。
        var fresh=guest("first-merge-guest");INPUT.set(MESSAGE);OUTPUT.set(VALID);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var firstMerge=data(call("first-merge-empty-state","POST",path(fresh.get(0)),null,fresh.get(1),Map.of("message",MESSAGE,"updateMode","MERGE"),ORIGIN,200));
        // 核对 JSON 中的outcome / 更新Mode，确认实际业务数据符合本场景的期望值。
        assertThat(firstMerge.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(firstMerge.path("updateMode").asText()).isEqualTo("MERGE");
        // 核对 JSON 中的导购Slots，确认实际业务数据符合本场景的期望值。
        assertThat(data(call("first-merge-preview-empty-slots","GET",state(fresh.get(0)),null,fresh.get(1),null,null,200)).path("guideSlots").hasNonNull("categoryId")).isFalse();
        // 核对 JSON 中的导购Slots / 分类标识，确认实际业务数据符合本场景的期望值。
        assertThat(confirmedMerge(fresh.get(0),fresh.get(1),firstMerge).path("guideSlots").path("categoryId").asText()).isEqualTo("929101");
        // 调用场景业务接口并保存结果供后续验证。
        var user=guest("incremental-guest");String id=user.get(0),cookie=user.get(1);
        // 保存seed，供后续步骤读取、传递或核对本次业务结果。
        var seed=Map.of("categoryId","929101","budgetMin",80,"budgetMax",120,"scenario","通勤","specs",Map.of("color","黑色"),"excludeBrands",List.of("品牌A"),"onlyInStock",true);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var current=data(call("incremental-seed","PUT",state(id),null,cookie,Map.of("guideSlots",seed),ORIGIN,200));
        // 调用场景业务接口并保存结果供后续验证。
        String initialRevision=current.path("revision").asText();int before=CALLS.get();
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        for(Object mode:List.of(true,1,List.of("MERGE"),"merge"))call("invalid-update-mode","POST",path(id),null,cookie,Map.of("message","场景通勤","expectedRevision",initialRevision,"updateMode",mode),ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("client-merge-slots-rejected","POST",path(id),null,cookie,Map.of("expectedRevision",initialRevision,"message","场景通勤","updateMode","MERGE","proposedSlots",Map.of("onlyInStock",false)),ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("merge-other-user","POST",path(id),otherUser,null,Map.of("message","场景通勤","expectedRevision",initialRevision,"updateMode","MERGE"),null,404);
        // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("merge-admin-nonowner","POST",path(id),admin,null,Map.of("message","场景通勤","expectedRevision",initialRevision,"updateMode","MERGE"),null,404);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(before);

        // 调用场景业务接口并保存结果供后续验证。
        var scenario=emptyOutput();scenario.put("scenario",Map.of("value","运动","quote","场景改为运动"));
        // 保存预览，供后续步骤读取、传递或核对本次业务结果。
        var preview=merge(id,cookie,current,"场景改为运动",scenario);
        // 核对 JSON 中的更新Mode / requiresConfirmation，确认实际业务数据符合本场景的期望值。
        assertThat(preview.path("updateMode").asText()).isEqualTo("MERGE");assertThat(preview.path("requiresConfirmation").asBoolean()).isTrue();
        // 核对 JSON 中的proposedSlots / 分类标识，确认实际业务数据符合本场景的期望值。
        var proposed=preview.path("proposedSlots");assertThat(proposed.path("categoryId").asText()).isEqualTo("929101");
        // 核对 JSON 中的模型调用预算接口Min / 模型调用预算接口Max，确认实际业务数据符合本场景的期望值。
        assertThat(proposed.path("budgetMin").decimalValue()).isEqualByComparingTo("80");assertThat(proposed.path("budgetMax").decimalValue()).isEqualByComparingTo("120");
        // 核对 JSON 中的color / excludeBrands / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(proposed.path("specs").path("color").asText()).isEqualTo("黑色");assertThat(proposed.path("excludeBrands").get(0).asText()).isEqualTo("品牌A");assertThat(proposed.path("onlyInStock").asBoolean()).isTrue();
        // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(data(call("preview-does-not-apply-merge","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
        // 调用/confirm 接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("merge-explicit-false","POST",path(id)+"/confirm",null,cookie,confirm(preview,false),ORIGIN,400);
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        current=confirmedMerge(id,cookie,preview);
        // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(data(call("merge-confirm-retry","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,200))).isEqualTo(current);

        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        preview=merge(id,cookie,current,"预算上限改为200元",budgetOutput(null,200,"预算上限改为200元"));current=confirmedMerge(id,cookie,preview);
        // 核对 JSON 中的导购Slots / 模型调用预算接口Min，确认实际业务数据符合本场景的期望值。
        assertThat(current.path("guideSlots").path("budgetMin").decimalValue()).isEqualByComparingTo("80");
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        preview=merge(id,cookie,current,"预算下限改为50元",budgetOutput(50,null,"预算下限改为50元"));current=confirmedMerge(id,cookie,preview);
        // 核对 JSON 中的导购Slots / 模型调用预算接口Max，确认实际业务数据符合本场景的期望值。
        assertThat(current.path("guideSlots").path("budgetMax").decimalValue()).isEqualByComparingTo("200");
        // 调用场景业务接口并保存结果供后续验证。
        var spec=emptyOutput();spec.put("specs",List.of(Map.of("name","颜色","value","蓝色","quote","颜色改为蓝色")));
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        preview=merge(id,cookie,current,"颜色改为蓝色",spec);current=confirmedMerge(id,cookie,preview);
        // 核对 JSON 中的导购Slots / specs / color，确认实际业务数据符合本场景的期望值。
        assertThat(current.path("guideSlots").path("specs").path("color").asText()).isEqualTo("蓝色");
        // 调用场景业务接口并保存结果供后续验证。
        var brand=emptyOutput();brand.put("excludeBrands",List.of(Map.of("value","品牌B","quote","排除品牌B")));
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        preview=merge(id,cookie,current,"排除品牌B",brand);current=confirmedMerge(id,cookie,preview);
        // 核对 JSON 中的导购Slots / excludeBrands，确认实际业务数据符合本场景的期望值。
        assertThat(current.path("guideSlots").path("excludeBrands")).isEqualTo(JSON.valueToTree(List.of("品牌A","品牌B")));
        // 核对 JSON 中的scenario / 导购Slots / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(current.path("guideSlots").path("scenario").asText()).isEqualTo("运动");assertThat(current.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();

        // 保存conflict，供后续步骤读取、传递或核对本次业务结果。
        var conflict=merge(id,cookie,current,"预算上限改为40元",budgetOutput(null,40,"预算上限改为40元"));
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        assertThat(conflict.path("reason").asText()).isEqualTo("MERGED_SLOTS_INVALID");assertThat(conflict.hasNonNull("proposalToken")).isFalse();
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        long ttl=redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS);
        // 创建identical，保存本步骤需要的状态或隔离测试对象。
        var identical=merge(id,cookie,current,"预算上限200.00元",budgetOutput(null,new java.math.BigDecimal("200.00"),"预算上限200.00元"));
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(identical.path("reason").asText()).isEqualTo("NO_SLOT_CHANGES");assertThat(identical.hasNonNull("proposalToken")).isFalse();assertThat(redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
        // 调用场景业务接口并保存结果供后续验证。
        var changedCategory=emptyOutput();changedCategory.put("category",Map.of("value","平板","quote","分类改为平板"));
        // 保存blocked，供后续步骤读取、传递或核对本次业务结果。
        var blocked=merge(id,cookie,current,"分类改为平板",changedCategory);
        // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
        assertThat(blocked.path("reason").asText()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");assertThat(blocked.hasNonNull("proposalToken")).isFalse();
        // 核对 JSON 中的outcome / proposedSlots，确认实际业务数据符合本场景的期望值。
        var removal=merge(id,cookie,current,"取消预算上限",emptyOutput());assertThat(removal.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(removal.path("proposedSlots").hasNonNull("budgetMax")).isFalse();
        // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(data(call("blocked-merges-preserve-state","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        before=CALLS.get();call("stale-merge-before-model","POST",path(id),null,cookie,Map.of("expectedRevision",initialRevision,"message","场景通勤","updateMode","MERGE"),ORIGIN,409);assertThat(CALLS.get()).isEqualTo(before);

        // 保存待投影的提交，供后续步骤读取、传递或核对本次业务结果。
        var pending=merge(id,cookie,current,"预算上限改为220元",budgetOutput(null,220,"预算上限改为220元"));
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
        // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("merged-catalog-changed-before-confirm","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(data(call("catalog-rejection-preserves-merge-base","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='ENABLED' WHERE id=929110");

        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set("预算上限改为250元");OUTPUT.set(JSON.writeValueAsString(budgetOutput(null,250,"预算上限改为250元")));
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        ENTERED=new CountDownLatch(1);RELEASE=new CountDownLatch(1);BLOCK.set(true);var executor=Executors.newSingleThreadExecutor();final var captured=current;
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            var delayed=executor.submit(()->call("concurrent-merge-cannot-overwrite","POST",path(id),null,cookie,Map.of("expectedRevision",captured.path("revision").asText(),"message",INPUT.get(),"updateMode","MERGE"),ORIGIN,409));
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            assertThat(ENTERED.await(3,TimeUnit.SECONDS)).isTrue();
            // 调用场景业务接口并保存结果供后续验证。
            var direct=JSON.convertValue(current.path("guideSlots"),new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){});direct.put("budgetMax",210);
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            current=data(call("direct-edit-not-held-by-merge-model","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",direct),ORIGIN,200));
            // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
            RELEASE.countDown();delayed.get();
        // 无论场景是否成功都关闭执行器，释放测试线程。
        }finally{RELEASE.countDown();BLOCK.set(false);executor.shutdownNow();}
        // 核对 JSON 中的导购Slots / 模型调用预算接口Max，确认实际业务数据符合本场景的期望值。
        assertThat(data(call("concurrent-edit-survives","GET",state(id),null,cookie,null,null,200)).path("guideSlots").path("budgetMax").decimalValue()).isEqualByComparingTo("210");

        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set("预算上限230元");OUTPUT.set(JSON.writeValueAsString(budgetOutput(null,230,"预算上限230元")));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var legacy=data(call("default-replace-is-compatible","POST",path(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"message",INPUT.get()),ORIGIN,200));
        // 核对 JSON 中的specs / proposedSlots / onlyInStock，确认实际业务数据符合本场景的期望值。
        assertThat(legacy.path("updateMode").asText()).isEqualTo("REPLACE");assertThat(legacy.path("proposedSlots").hasNonNull("categoryId")).isFalse();assertThat(legacy.path("proposedSlots").path("specs").size()).isZero();assertThat(legacy.path("proposedSlots").path("onlyInStock").asBoolean()).isFalse();
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        var replaced=data(call("legacy-replace-confirmed","POST",path(id)+"/confirm",null,cookie,confirm(legacy,true),ORIGIN,200));assertThat(replaced.path("guideRound").asInt()).isZero();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set(MESSAGE);OUTPUT.set(VALID);
    }
    // 逐步编辑已确认偏好，验证删除、保留及修订冲突不会被增量提案覆盖。
    Map<String,Object> explicitEditingJourney(String other,String admin)throws Exception{
        // 调用场景业务接口并保存结果供后续验证。
        int before=CALLS.get();var user=guest("explicit-edits-guest");String id=user.get(0),cookie=user.get(1);
        // 保存seed，供后续步骤读取、传递或核对本次业务结果。
        var seed=Map.of("categoryId","929101","budgetMin",80,"budgetMax",120,"scenario","通勤","specs",Map.of("color","黑色"),"excludeBrands",List.of("品牌A","品牌B"),"onlyInStock",true);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var current=data(call("explicit-edit-seed","PUT",state(id),null,cookie,Map.of("guideSlots",seed),ORIGIN,200));
        // 直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 提取当前状态的修订号，后续请求必须携带它才能通过乐观并发检查。
            var input=Map.of("message","清空预算","expectedRevision",current.path("revision").asText(),"updateMode","MERGE");
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            call("explicit-edit-origin-required","POST",path(id),null,cookie,input,null,403);
            // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
            call("explicit-edit-other-user","POST",path(id),other,null,input,null,404);call("explicit-edit-admin-not-owner","POST",path(id),admin,null,input,null,404);
            // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
            var forged=new LinkedHashMap<String,Object>(input);forged.put("proposalSource","EXPLICIT_SLOT_EDIT");call("client-cannot-select-provenance","POST",path(id),null,cookie,forged,ORIGIN,400);
            // 保存预览，供后续步骤读取、传递或核对本次业务结果。
            var preview=edit(id,cookie,current,"取消预算上限，清空场景，不限库存");
            // 核对 JSON 中的proposedSlots / 模型调用预算接口Min / proposedSlots，确认实际业务数据符合本场景的期望值。
            assertThat(preview.path("proposedSlots").path("budgetMin").decimalValue()).isEqualByComparingTo("80");assertThat(preview.path("proposedSlots").hasNonNull("budgetMax")).isFalse();
            // 核对 JSON 中的proposedSlots / proposedSlots / onlyInStock，确认实际业务数据符合本场景的期望值。
            assertThat(preview.path("proposedSlots").hasNonNull("scenario")).isFalse();assertThat(preview.path("proposedSlots").path("onlyInStock").asBoolean()).isFalse();
            // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(data(call("explicit-preview-not-applied","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
            // 核对 JSON 中的偏好提案知识源，确认实际业务数据符合本场景的期望值。
            var cached=JSON.readTree(redis.opsForValue().get(proposalKey(id)));assertThat(cached.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(cached.hasNonNull("promptVersionId")).isFalse();
            // 调用/confirm 接口并保存结果供后续验证，预期 400（请求校验失败）。
            call("explicit-false-confirmation","POST",path(id)+"/confirm",null,cookie,confirm(preview,false),ORIGIN,400);
            // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
            current=confirmedMerge(id,cookie,preview);assertThat(data(call("explicit-idempotent-confirm","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,200))).isEqualTo(current);
            // 核对 JSON 中的偏好提案知识源 / 已应用的状态状态，确认实际业务数据符合本场景的期望值。
            cached=JSON.readTree(redis.opsForValue().get(proposalKey(id)));assertThat(cached.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(cached.path("appliedState").isObject()).isTrue();
            // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
            long ttl=redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS);
            // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
            for(String message:List.of("清空场景","不要清空预算","清空预算，场景改为运动","仅看有货，不限库存")){
                // 核对调用结果的数量、字段或状态约束，验证当前场景的业务结果。
                var result=edit(id,cookie,current,message);assertThat(result.hasNonNull("proposalToken")).isFalse();
            }
            // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
            assertThat(redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
            // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(data(call("invalid-edits-preserve-state","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
            // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
            preview=edit(id,cookie,current,"删除规格「颜色」，取消排除品牌「品牌A」");current=confirmedMerge(id,cookie,preview);
            // 核对 JSON 中的specs / 导购Slots / excludeBrands，确认实际业务数据符合本场景的期望值。
            assertThat(current.path("guideSlots").path("specs").size()).isZero();assertThat(current.path("guideSlots").path("excludeBrands")).isEqualTo(JSON.valueToTree(List.of("品牌B")));
            // 核对 JSON 中的导购Slots / onlyInStock，确认实际业务数据符合本场景的期望值。
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"仅看有货"));assertThat(current.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();
            // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
            current=data(call("restore-spec-before-ambiguity","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",seed),ORIGIN,200));
            // 插入属性定义夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929111,'shade','color','OPTION',JSON_ARRAY('黑色'))");
            // 插入分类属性关联夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929111,1)");
            // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
            assertThat(edit(id,cookie,current,"删除规格「color」").path("reason").asText()).isEqualTo("AMBIGUOUS_SPEC");
            // 核对 JSON 中的导购Slots / specs，确认实际业务数据符合本场景的期望值。
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"删除规格代码「color」"));assertThat(current.path("guideSlots").path("specs").size()).isZero();
            // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929111");
            // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
            current=data(call("restore-spec-before-disable","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",seed),ORIGIN,200));
            // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
            // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
            assertThat(edit(id,cookie,current,"删除规格「颜色」").path("reason").asText()).isEqualTo("UNKNOWN_SPEC");
            // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"删除规格代码「color」"));
            // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE mall_attribute SET status='ENABLED' WHERE id=929110");
            // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
            current=data(call("restore-spec-before-clear-category","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",seed),ORIGIN,200));
            // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
            assertThat(edit(id,cookie,current,"清空分类").path("reason").asText()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");
            // 核对 JSON 中的导购Slots，确认实际业务数据符合本场景的期望值。
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"清空分类，清空规格"));assertThat(current.path("guideSlots").hasNonNull("categoryId")).isFalse();
            // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"清空全部偏好"));
            // 核对 JSON 中的excludeBrands / 导购Slots / onlyInStock，确认实际业务数据符合本场景的期望值。
            assertThat(current.path("guideSlots").path("specs").size()).isZero();assertThat(current.path("guideSlots").path("excludeBrands").size()).isZero();assertThat(current.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();
            // 核对 JSON 中的reason，确认实际业务数据符合本场景的期望值。
            assertThat(edit(id,cookie,current,"清空全部偏好").path("reason").asText()).isEqualTo("NO_SLOT_CHANGES");
            // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
            preview=edit(id,cookie,current,"仅看有货");
            // 提交不合法输入，验证请求或业务校验，预期 200（成功返回业务结果）。
            call("reset-invalidates-explicit-proposal","POST",state(id)+"/reset",null,cookie,Map.of("expectedRevision",current.path("revision").asText()),ORIGIN,200);
            // 调用/confirm 接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            call("explicit-confirm-after-reset","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,409);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(CALLS.get()).isEqualTo(before);
            // 返回Mapof，供调用方继续业务验证。
            return Map.of("additionalChatCalls",0,"worksWithPromptDisabled",true,"previewDoesNotApply",true,"explicitCodeRepairsDisabledAxis",true,"ambiguousNameRejected",true,"roundPreserved",true,"clearAllConfirmed",true,"resetInvalidatesToken",true);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        }finally{jdbc.update("UPDATE ai_prompt_template SET status='ENABLED' WHERE id=928003");jdbc.update("UPDATE mall_attribute SET status='ENABLED' WHERE id=929110");}
    }
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    JsonNode edit(String id,String cookie,JsonNode current,String message)throws Exception{
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var result=data(call("explicit-edit-preview","POST",path(id),null,cookie,Map.of("message",message,"expectedRevision",current.path("revision").asText(),"updateMode","MERGE"),ORIGIN,200));
        // 核对 JSON 中的偏好提案知识源，确认实际业务数据符合本场景的期望值。
        assertThat(result.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(result.hasNonNull("promptVersionId")).isFalse();assertThat(result.hasNonNull("promptVersion")).isFalse();return result;
    }
    // 构造没有可应用槽位的模型提取结果，验证安全降级和空提案处理。
    LinkedHashMap<String,Object> emptyOutput(){var m=new LinkedHashMap<String,Object>();m.put("category",null);m.put("budget",null);m.put("scenario",null);m.put("specs",List.of());m.put("excludeBrands",List.of());return m;}
    // 构造只包含价格上下界的合成提取结果，验证预算合并与冲突提示。
    Map<String,Object> budgetOutput(Object min,Object max,String quote){var m=emptyOutput();var b=new LinkedHashMap<String,Object>();b.put("min",min);b.put("max",max);b.put("quote",quote);m.put("budget",b);return m;}
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    JsonNode merge(String id,String cookie,JsonNode current,String message,Map<String,Object> output)throws Exception{
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set(message);OUTPUT.set(JSON.writeValueAsString(output));
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return data(call("merge-preview","POST",path(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"message",message,"updateMode","MERGE"),ORIGIN,200));
    }
    // 通过偏好编辑、提案或确认路径更新导购槽位，验证修订号与用户确认约束。
    JsonNode confirmedMerge(String id,String cookie,JsonNode preview)throws Exception{
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        var result=data(call("explicit-merge-confirm","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,200));assertThat(result.path("guideRound").asInt()).isZero();return result;
    }
    // 请求偏好提案预览，验证来源、修订与用户确认前不修改正式状态。
    Map<String,Object> preview(String revision){var body=new LinkedHashMap<String,Object>();body.put("message",MESSAGE);body.put("expectedRevision",revision);return body;}
    // 确认偏好提案，验证一次性消费、会话所有权与期望修订号。
    Map<String,Object> confirm(JsonNode preview,boolean yes){var body=new LinkedHashMap<String,Object>();body.put("proposalToken",preview.path("proposalToken").asText());body.put("expectedRevision",base(preview));body.put("confirmed",yes);return body;}
    // 构造初始修订或接口前缀，让本场景请求或 Redis 检查绑定到指定业务对象。
    String base(JsonNode preview){return preview.path("expectedRevision").asText();}
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    String path(String id){return "/assistant/sessions/"+id+"/guide-proposals";}
    // 封装业务状态快照的业务调用与数据读取，供场景组合真实接口并检查响应。
    String state(String id){return "/assistant/sessions/"+id+"/guide-state";}
    // 构造业务状态快照键，让本场景请求或 Redis 检查绑定到指定业务对象。
    String stateKey(String no){long id=jdbc.queryForObject("SELECT id FROM ai_chat_session WHERE session_no=?",Long.class,no);var keys=redis.keys("smart-mall:rag:guide:v1:"+id+":*");assertThat(keys).hasSize(1);return keys.iterator().next();}
    // 构造偏好提案键，让本场景请求或 Redis 检查绑定到指定业务对象。
    String proposalKey(String no){return stateKey(no).replace(":guide:v1:",":guide-proposal:v1:");}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,null,Map.of("account","guide_confirm_"+n,"password",PASSWORD),null,200)).path("accessToken").asText();}
    // 创建访客身份与会话夹具，保存 Cookie 供归属验证。
    List<String> guest(String name)throws Exception{var r=call(name,"POST","/assistant/sessions",null,null,Map.of(),null,201);return List.of(data(r).path("sessionId").asText(),r.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、访客会话 Cookie、请求或响应体、状态。
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,String origin,int status)throws Exception{
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径；附加访客会话 Cookie，维持匿名会话归属；提供测试来源，经过跨域或访客写入检查。
        if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(origin!=null)request.header("Origin",origin);
        // 声明 JSON 请求体格式。
        if(body!=null)request.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200 && (path.contains("guide-proposals") || path.contains("guide-state")))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","Hikari");return response;
    }
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/chat/completions",exchange->{
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            CALLS.incrementAndGet();
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try(exchange){
                // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
                var request=JSON.readTree(exchange.getRequestBody().readAllBytes());var messages=request.path("messages");
                // 调用场景业务接口并保存结果供后续验证。
                var userContent=JSON.readTree(messages.get(1).path("content").asText());
                // 调用场景业务接口并保存结果供后续验证。
                boolean valid=messages.size()==2 && messages.get(0).path("role").asText().equals("system")
                        // 调用场景业务接口并保存结果供后续验证。
                        && messages.get(1).path("role").asText().equals("user")
                        // 调用场景业务接口并保存结果供后续验证。
                        && userContent.size()==1 && userContent.path("message").asText().equals(INPUT.get());
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(!valid)REQUESTS_VALID.set(false);
                // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                if(BLOCK.get()){ENTERED.countDown();if(!RELEASE.await(1500,TimeUnit.MILLISECONDS))throw new IllegalStateException("Synthetic model race was not released.");}
                // 保存状态，供后续步骤读取、传递或核对本次业务结果。
                int status=200;
                // 调用场景业务接口并保存结果供后续验证。
                Object response=Map.of("choices",List.of(Map.of("index",0,"message",Map.of("role","assistant","content",OUTPUT.get()),"finish_reason","stop")));
                // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                byte[] bytes=JSON.writeValueAsBytes(response);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
        // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
        });server.setExecutor(THREADS);server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
