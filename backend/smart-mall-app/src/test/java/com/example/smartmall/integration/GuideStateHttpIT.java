package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入 GuideStateService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideStateService;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.domain.*;
// 引入共享模型和错误的领域或应用类型，供本集成场景使用。
import com.example.smartmall.shared.error.*;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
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
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false","smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证导购状态只属于当前会话所有者，重置阻断旧工作且 Redis 丢失后不会用历史复活状态。
class GuideStateHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD="SyntheticGuide123!",ORIGIN="http://localhost:5173";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_state_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired StringRedisTemplate redis;
    // 注入 passwords 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder passwords;
    // 注入 service 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideStateService service;
    // 注入 pool 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired HikariDataSource pool;
    // 注入 jwtDecoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=Collections.synchronizedList(new ArrayList<>());

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证导购状态只属于当前会话所有者，重置阻断旧工作且 Redis 丢失后不会用历史复活状态。
    void ownerScopedHttpStateResetsFenceOldWorkAndRedisLossNeverRestoresHistory()throws Exception{
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=3;n++){
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic guide','ACTIVE')",927000+n,"guide_state_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",927000+n,n==3?"PLATFORM_ADMIN":"CUSTOMER");
        }
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String a=login(1),b=login(2),admin=login(3);
        // 调用场景业务接口并保存结果供后续验证。
        var guest=guest("guest-one");var other=guest("guest-two");String id=guest.get(0),cookie=guest.get(1);
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 401（未认证）。
        call("missing-owner","GET",path(id),null,null,null,null,401);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        empty(call("guest-initial","GET",path(id),null,cookie,null,null,200));
        // 调用场景业务接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("guest-horizontal-denial","GET",path(id),null,other.get(1),null,null,404);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        call("guest-origin-required","PUT",path(id),null,cookie,replace(null),null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        call("guest-untrusted-origin","PUT",path(id),null,cookie,replace(null),"https://untrusted.invalid",403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var initial=call("guest-explicit-slots","PUT",path(id),null,cookie,replace(null),ORIGIN,200);String first=rev(initial);
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(data(initial).path("guideRound").asInt()).isZero();
        // 调用场景业务接口并保存结果供后续验证。
        var forged=new LinkedHashMap<String,Object>(replace(first));forged.put("guideRound",999);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("client-cannot-set-round","PUT",path(id),null,cookie,forged,ORIGIN,400);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var unchangedRound=call("round-unchanged-after-forgery","GET",path(id),null,cookie,null,null,200);String current=rev(unchangedRound);
        // 核对当前业务状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(current).isEqualTo(first);
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(data(unchangedRound).path("guideRound").asInt()).isZero();
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("schema-budget-rejected","PUT",path(id),null,cookie,Map.of("expectedRevision",current,"guideSlots",Map.of("budgetMin",100,"budgetMax",10)),ORIGIN,400);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var executor=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try{
            // 调用场景业务接口并保存结果供后续验证。
            var one=executor.submit(()->call("concurrent-one","PUT",path(id),null,cookie,replace(current),ORIGIN,-1));
            // 调用场景业务接口并保存结果供后续验证。
            var two=executor.submit(()->call("concurrent-two","PUT",path(id),null,cookie,replace(current),ORIGIN,-1));
            // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
            assertThat(List.of(one.get().statusCode(),two.get().statusCode())).containsExactlyInAnyOrder(200,409);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        }finally{executor.shutdownNow();}
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var after=call("current-after-concurrent","GET",path(id),null,cookie,null,null,200);String beforeReset=rev(after);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        call("stale-reset-rejected","POST",path(id)+"/reset",null,cookie,Map.of("expectedRevision",current),ORIGIN,409);
        // 调用/reset 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var reset=call("reset-empty-fence","POST",path(id)+"/reset",null,cookie,Map.of("expectedRevision",beforeReset),ORIGIN,200);
        // 核对rev的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rev(reset)).isNotEqualTo(beforeReset);emptySlots(reset);
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("old-revision-cannot-resurrect-after-reset","PUT",path(id),null,cookie,replace(beforeReset),ORIGIN,409);
        // 保存own，供后续步骤读取、传递或核对本次业务结果。
        String own=create("user-session-a",a),second=create("user-session-b",a);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("other-user-denied","GET",path(own),b,null,null,null,404);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        call("admin-not-session-owner","GET",path(own),admin,null,null,null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var userState=call("user-slots","PUT",path(own),a,null,replace(null),null,200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        empty(call("same-user-other-session-isolated","GET",path(second),a,null,null,null,200));
        // 定义本场景会话所有者，以用户 ID 或访客身份约束会话读写。
        String revision=rev(userState);var owner=new ConversationOwner(927001L,null);String atLimit;
        // 切换当前线程为测试用户身份，确保内部应用调用使用当前权限与会话所有权。
        asUser(a);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 逐轮提交导购请求，验证轮次递增、快照稳定及上限约束。
            for(int round=1;round<=5;round++){
                // 创建下一轮提交结果，保存本步骤需要的状态或隔离测试对象。
                var next=service.advance(own,owner,revision,new GuideSlots("7",null,null,"commute",Map.of(),List.of(),false));
                // 核对下一轮提交结果与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(next.guideRound()).isEqualTo(round);revision=next.revision();
            }
            // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
            atLimit=revision;
            // 断言该操作被拒绝或失败，验证异常路径不会按成功处理。
            assertThatThrownBy(()->service.advance(own,owner,atLimit,GuideSlots.empty())).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 清除当前线程认证信息，防止此用户身份泄漏到后续测试步骤。
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var held=call("slot-edit-cannot-reset-round-limit","PUT",path(own),a,null,replace(atLimit),null,200);
        // 核对 JSON 中的导购轮次，确认实际业务数据符合本场景的期望值。
        assertThat(data(held).path("guideRound").asInt()).isEqualTo(5);
        // 调用/reset 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var userReset=call("user-reset-round-zero","POST",path(own)+"/reset",a,null,Map.of("expectedRevision",rev(held)),null,200);emptySlots(userReset);
        // 保存old，供后续步骤读取、传递或核对本次业务结果。
        String old=rev(userReset),key=key(own);
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.getExpire(key,TimeUnit.MILLISECONDS)).isBetween(1L,1800000L);
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        redis.expire(key,Duration.ofMillis(150));Thread.sleep(300);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        empty(call("expired-short-state-no-history-fallback","GET",path(own),a,null,null,null,200));
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        call("old-revision-after-expiry-rejected","PUT",path(own),a,null,replace(old),null,409);
        // 核对rev的数量、字段或状态约束，验证当前场景的业务结果。
        var fresh=call("fresh-after-expiry","PUT",path(own),a,null,replace(null),null,200);assertThat(rev(fresh)).isNotEqualTo(old);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var beforeClaim=call("nonempty-guest-slots-before-claim","PUT",path(id),null,cookie,replace(rev(reset)),ORIGIN,200);
        // 核对 JSON 中的导购Slots / 分类标识，确认实际业务数据符合本场景的期望值。
        assertThat(data(beforeClaim).path("guideSlots").path("categoryId").asText()).isEqualTo("7");
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("claim-guest-to-user","POST","/assistant/sessions/"+id+"/claim",a,cookie,Map.of(),null,200);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("old-guest-owner-denied-after-claim","GET",path(id),null,cookie,null,null,404);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        empty(call("new-owner-no-implicit-guest-preferences","GET",path(id),a,null,null,null,200));
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE session_no=?",second);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("expired-session-denied","GET",path(second),a,null,null,null,404);
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET expires_at=NULL,deleted_at=UTC_TIMESTAMP(3) WHERE session_no=?",second);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("deleted-session-denied","GET",path(second),a,null,null,null,404);
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET status='CLOSED' WHERE session_no=?",other.get(0));
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 404（资源不存在或不可见）。
        call("closed-session-denied","GET",path(other.get(0)),null,other.get(1),null,null,404);
        // 调用场景业务接口并保存结果供后续验证。
        var fault=guest("fault-guest");String fid=fault.get(0),fcookie=fault.get(1);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("fault-state-seeded","PUT",path(fid),null,fcookie,replace(null),ORIGIN,200);
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        String fkey=key(fid),raw=redis.opsForValue().get(fkey);
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForValue().set(fkey,"{corrupt",Duration.ofMinutes(1));
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        call("corrupt-cache-not-empty-success","GET",path(fid),null,fcookie,null,null,503);
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForValue().set(fkey,raw,Duration.ofMinutes(30));
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        try{call("redis-outage-not-empty-success","GET",path(fid),null,fcookie,null,null,503);}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("redis-recovered","GET",path(fid),null,fcookie,null,null,200);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()){
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("ownership-database-unavailable","GET",path(fid),null,fcookie,null,null,503);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("ownership-database-recovered","GET",path(fid),null,fcookie,null,null,200);
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.guide-state-output","target/gates/guide-state-http.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Real HTTP/login/JWT/guest cookies/MySQL ownership locks/Redis Lua CAS and TTL; synthetic isolated fixtures",
                "requests",observations,"facts",Map.of("serverRoundLimit",5,"concurrentSuccess",1,"concurrentConflict",1,"messageRows",0,"resetFencesOldWork",true,"claimDoesNotImportGuestState",true),
                "limitations","Explicit state endpoints only; server advance tested as application calls. No extraction, generated questions, candidate/RAG chat integration, metadata snapshots, provider or UI acceptance"));
    }
    // 替换导购状态并校验修订号，供偏好初始化及冲突场景使用。
    Map<String,Object> replace(String revision){var body=new LinkedHashMap<String,Object>();body.put("expectedRevision",revision);body.put("guideSlots",Map.of("categoryId","7","budgetMin",80,"budgetMax",120,"scenario","commute","specs",Map.of("color","black"),"excludeBrands",List.of("Excluded"),"onlyInStock",true));return body;}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,null,Map.of("account","guide_state_"+n,"password",PASSWORD),null,200)).path("accessToken").asText();}
    // 创建访客身份与会话夹具，保存 Cookie 供归属验证。
    List<String> guest(String name)throws Exception{var r=call(name,"POST","/assistant/sessions",null,null,Map.of(),null,201);return List.of(data(r).path("sessionId").asText(),r.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    // 封装创建的业务调用与数据读取，供场景组合真实接口并检查响应。
    String create(String name,String token)throws Exception{return data(call(name,"POST","/assistant/sessions",token,null,Map.of(),null,201)).path("sessionId").asText();}
    // 将测试 JWT 设置为当前线程的认证身份，使内部服务使用当前参与者。
    void asUser(String token){
        // 解码真实登录得到的 JWT，复用其中的用户标识而不伪造业务所有权。
        var jwt=jwtDecoder.decode(token);
        // 取得当前线程安全上下文，供内部服务调用使用测试用户身份。
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt, java.util.List.of()));
    }
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    String path(String id){return "/assistant/sessions/"+id+"/guide-state";}
    // 构造幂等或缓存键，让本场景请求或 Redis 检查绑定到指定业务对象。
    String key(String no){long id=jdbc.queryForObject("SELECT id FROM ai_chat_session WHERE session_no=?",Long.class,no);var keys=redis.keys("smart-mall:rag:guide:v1:"+id+":*");assertThat(keys).hasSize(1);return keys.iterator().next();}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    // 提取或构造rev，供后续业务断言准确定位当前场景数据。
    String rev(HttpResponse<String> r)throws Exception{return data(r).path("revision").asText();}
    // 提取或构造empty，供后续业务断言准确定位当前场景数据。
    void empty(HttpResponse<String> r)throws Exception{assertThat(data(r).path("initialized").asBoolean()).isFalse();assertThat(data(r).has("revision")).isFalse();emptySlots(r);}
    // 提取或构造emptySlots，供后续业务断言准确定位当前场景数据。
    void emptySlots(HttpResponse<String> r)throws Exception{var d=data(r);assertThat(d.path("guideRound").asInt()).isZero();assertThat(d.path("guideSlots").path("specs").size()).isZero();assertThat(d.path("guideSlots").has("categoryId")).isFalse();}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、访客会话 Cookie、请求或响应体、状态。
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,String origin,int status)throws Exception{
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径；附加访客会话 Cookie，维持匿名会话归属；提供测试来源，经过跨域或访客写入检查。
        if(token!=null)req.header("Authorization","Bearer "+token);if(cookie!=null)req.header("Cookie",cookie);if(origin!=null)req.header("Origin",origin);
        // 声明 JSON 请求体格式。
        if(body!=null)req.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var r=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case",name,"status",r.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        if(status>=0)assertThat(r.statusCode()).as(name).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(r.statusCode()==200 && path.contains("guide-state"))assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(r.body()).doesNotContain("jdbc:","synthetic-test","rag_guest_key","Hikari");return r;
    }
}
