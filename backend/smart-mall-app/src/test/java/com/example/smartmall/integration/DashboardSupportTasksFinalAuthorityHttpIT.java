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
        "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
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
// 本集成测试验证客服工作区仅展示可见的活跃用户和访客元数据，不暴露私有会话内容。
class DashboardSupportTasksFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboardSupportFence123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_support_tasks_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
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
    // 注入 transactions 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    // 注入 rbac 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证客服工作区仅展示可见的活跃用户和访客元数据，不暴露私有会话内容。
    void supportWorkAreaShowsActiveUserAndGuestMetadataWithoutPrivateContent() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();List<String> tokens=new ArrayList<>();for(int n=1;n<=7;n++)tokens.add(login(n));String cs=tokens.getFirst();
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("anonymous-denied",null,"metric=SUPPORT_ACTIVE",401);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        for(int n=1;n<=4;n++)tasks("other-work-role-denied-"+n,tokens.get(n),"metric=SUPPORT_ACTIVE",403);
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        String forged=issuer.issue(938005,"synthetic-support-forged",List.of("PLATFORM_ADMIN","CUSTOMER_SERVICE")).value();
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("signed-high-role-claim-denied",forged,"metric=SUPPORT_ACTIVE",403);
        // 保存首次请求结果，供后续步骤读取、传递或核对本次业务结果。
        var first=data(tasks("support-page-one",cs,"metric=SUPPORT_ACTIVE&size=2",200));
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(first.path("total").asLong()).isEqualTo(3);assertThat(ids(first)).containsExactly("938103","938102");
        // 调用场景业务接口并保存结果供后续验证。
        var item=first.path("items").get(0);Set<String> fields=new HashSet<>();item.fieldNames().forEachRemaining(fields::add);
        // 核对字段的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(fields).containsExactlyInAnyOrder("id","resourceId","taskType","status","updatedAt","route");
        // 核对 JSON 中的resource标识 / route，确认实际业务数据符合本场景的期望值。
        assertThat(item.path("resourceId").asText()).isEqualTo("938103");assertThat(item.path("route").asText()).isEqualTo("/cs/inbox");
        // 核对 JSON 中的taskType，确认实际业务数据符合本场景的期望值。
        assertThat(item.path("taskType").asText()).isEqualTo("SUPPORT_CONVERSATION");
        // 核对 JSON 中的updatedAt，确认实际业务数据符合本场景的期望值。
        assertThat(item.path("updatedAt").asText()).startsWith("2026-10-24T00:00:00.123");
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        var second=data(tasks("support-page-two-other-user",cs,"metric=SUPPORT_ACTIVE&page=2&size=2",200));assertThat(ids(second)).containsExactly("938101");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var beyond=data(tasks("support-beyond-last-page",cs,"metric=SUPPORT_ACTIVE&page=3&size=2",200));assertThat(beyond.path("total").asLong()).isEqualTo(3);assertThat(ids(beyond)).isEmpty();
        // 核对记录数量View的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(countView(cs)).containsEntry("SUPPORT_ACTIVE",3L);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        tasks("explicit-admin-customer-service-work-roles",tokens.get(5),"metric=SUPPORT_ACTIVE",200);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("support-cannot-read-platform-work-area",cs,"metric=PLATFORM_ALERTS",403);
        // 逐个准备参与者或角色关联，覆盖不同授权范围。
        for(String invalid:List.of("metric=SUPPORT_ACTIVE&page=0","metric=SUPPORT_ACTIVE&page=201","metric=SUPPORT_ACTIVE&size=51","metric=SUPPORT_ACTIVE&page=01","metric=SUPPORT_ACTIVE&status=CLOSED","metric=SUPPORT_ACTIVE&warehouseId=1","metric=SUPPORT_ACTIVE&userId=938005","metric=SUPPORT_ACTIVE&ownerId=938005","metric=SUPPORT_ACTIVE&guestKey=synthetic","metric=SUPPORT_ACTIVE&intent=ORDER","metric=SUPPORT_ACTIVE&metric=CATALOG_REVIEW","metric=SUPPORT_ACTIVE&view=tasks"))tasks("strict-query-"+observations.size(),cs,invalid,400);
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var max=data(tasks("maximum-bounded-page",cs,"metric=SUPPORT_ACTIVE&page=200&size=50",200));assertThat(max.path("total").asLong()).isEqualTo(3);assertThat(ids(max)).isEmpty();
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        String limited=tokens.get(6);tasks("read-permission-present",limited,"metric=SUPPORT_ACTIVE",200);
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 938007)).isEqualTo(1);rbac.invalidate(938007);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        try {tasks("same-jwt-actor-role-revoked",limited,"metric=SUPPORT_ACTIVE",403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'", 938007);rbac.invalidate(938007);}
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("same-jwt-actor-role-restored",limited,"metric=SUPPORT_ACTIVE",200);
        // Actual JDBC results with an injected SQL wait between count and page prove fixed expiry time.
        // 插入聊天会话夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_chat_session(id,session_no,user_id,title,status,expires_at,last_message_at) VALUES (938109,?,938005,'synthetic-private-boundary','ACTIVE',DATE_ADD(UTC_TIMESTAMP(3),INTERVAL 1 SECOND),'2026-10-24 00:00:00.123')",no(938109));
        // 创建延迟响应开关，保存本步骤需要的状态或隔离测试对象。
        JdbcTemplate delayed=new JdbcTemplate(pool) {
            // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
            @Override public <T> T queryForObject(String sql,Class<T> type,Object... args) {
                // 保存调用结果，供后续步骤读取、传递或核对本次业务结果。
                T result=super.queryForObject(sql,type,args);
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(sql.startsWith("SELECT COUNT(*) FROM ai_chat_session"))super.queryForObject("SELECT SLEEP(2)",Integer.class);
                // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
                return result;
            }
        };
        // 创建tx，保存本步骤需要的状态或隔离测试对象。
        var tx=new org.springframework.transaction.support.TransactionTemplate(transactions);tx.setReadOnly(true);tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        // 创建快照，保存本步骤需要的状态或隔离测试对象。
        var snapshot=tx.execute(status->new com.example.smartmall.admin.infrastructure.JdbcDashboardTaskRepository(delayed).findPage(new com.example.smartmall.admin.domain.DashboardTaskQuery(com.example.smartmall.admin.domain.DashboardMetric.SUPPORT_ACTIVE,1,50)));
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot).isNotNull();assertThat(snapshot.total()).isEqualTo(4);assertThat(snapshot.items()).hasSize(4);assertThat(snapshot.items()).extracting(com.example.smartmall.admin.domain.DashboardTaskRepository.Row::id).contains("938109");
        // 断言数据库事实：查询聊天会话的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT expires_at<=UTC_TIMESTAMP(3) FROM ai_chat_session WHERE id=938109",Boolean.class)).isTrue();
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var afterExpiry=data(tasks("new-request-excludes-expired-boundary",cs,"metric=SUPPORT_ACTIVE",200));assertThat(afterExpiry.path("total").asLong()).isEqualTo(3);assertThat(ids(afterExpiry)).doesNotContain("938109");
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET status='CLOSED' WHERE id=938103");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var after=data(tasks("closed-guest-fixture-disappears",cs,"metric=SUPPORT_ACTIVE",200));assertThat(after.path("total").asLong()).isEqualTo(2);assertThat(ids(after)).containsExactly("938102","938101");
        // 核对记录数量View的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(countView(cs)).containsEntry("SUPPORT_ACTIVE",2L);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("warm-authorization-query-db-failure",cs,"metric=SUPPORT_ACTIVE",503);}
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("query-db-recovery",cs,"metric=SUPPORT_ACTIVE",200);
        // 保存未预热身份，供后续步骤读取、传递或核对本次业务结果。
        String cold=issuer.issue(938008,"synthetic-support-cold",List.of("PLATFORM_ADMIN")).value();
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("cold-authorization-db-failure",cold,"metric=SUPPORT_ACTIVE",503);}
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("cold-authorization-db-recovery",cold,"metric=SUPPORT_ACTIVE",200);
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isEqualTo(1);
        // 断言数据库事实：统计cs_ticket的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cs_ticket",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-support-tasks-actor-final-authority-output","target/gates/dashboard-support-tasks-actor-final-authority.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("initialActiveSessions",3,"twoUserOwnersAndGuest",true,"privateFieldsNotSelected",true,"stableTieBreak",true,"countListPredicateAgreement",true,"sameJwtExplicitCacheInvalidation",true,"dbFailureStatus",503,"chatMessageRowsUnchanged",1,"ticketRows",0,"expiryBoundary",Map.of("scope","Direct repository with real JDBC and REPEATABLE_READ; injected SELECT SLEEP(2) after count, not an HTTP sample","snapshotCountAndRows",4,"nextHttpTotal",3)),
                "scope","Real local HTTP/login/JWT/RBAC with isolated MySQL/Redis; production metadata query and explicit synthetic permission/status fixtures",
                "limitations","Preserved passing dependency baseline; expiry delay is direct repository verification; no current root compile, raw conversation access, ticket takeover, UI or system acceptance"));
    }
    // 提取本场景生成的业务编号，供后续接口路径或归属查询使用。
    String no(long id){return "00000000000000000000"+id;}
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures() {
        // 保存测试参与者角色集合，供后续步骤读取、传递或核对本次业务结果。
        String[] roles={"CUSTOMER_SERVICE","PRODUCT_OPERATOR","PLATFORM_ADMIN","FULFILLMENT_OPERATOR","CUSTOMER","CUSTOMER_SERVICE","CUSTOMER_SERVICE","CUSTOMER_SERVICE","CUSTOMER"};
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=9;n++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic support','ACTIVE')",938000+n,"dashboard_support_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",938000+n,roles[n-1]);
        }
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 938006,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 插入聊天会话夹具，建立本场景需要的关联关系和初始状态。
        for(int n=1;n<=7;n++)jdbc.update("INSERT INTO ai_chat_session(id,session_no,user_id,title,status,last_message_at) VALUES (?,?,?,'synthetic-private-title-13800138000',?,'2026-10-24 00:00:00.123')",938100+n,no(938100+n),n==2?938009L:938005L,n==4?"CLOSED":n==5?"DELETED":"ACTIVE");
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET user_id=NULL,guest_key_hash=UNHEX(SHA2('synthetic-private-guest',256)),expires_at=DATE_ADD(UTC_TIMESTAMP(3),INTERVAL 1 HOUR),ai_paused=1 WHERE id=938103");
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET deleted_at=UTC_TIMESTAMP(3) WHERE id=938106");
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET expires_at=DATE_SUB(UTC_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=938107");
        // 插入聊天消息夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_chat_message(id,message_no,session_id,sequence_no,sender_type,content,content_hash) VALUES (938201,?,938101,1,'USER','synthetic-private-content',UNHEX(SHA2('synthetic-private-content',256)))",no(938201));
    }
    // 选择工作台计数视图，验证不同角色和查询参数的返回契约。
    Map<String,Long> countView(String token)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard")).header("Authorization","Bearer "+token).GET().build();
        // 断言 HTTP 200，确认成功返回业务结果。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","count-and-list-predicates-agree","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        // 调用场景业务接口并保存结果供后续验证。
        Map<String,Long> result=new HashMap<>();for(var item:data(response).path("metrics"))result.put(item.path("code").asText(),item.path("count").asLong());return result;
    }
    // 从分页结果中提取业务标识，核对范围过滤是否完整且无越权记录。
    List<String> ids(JsonNode data){List<String> result=new ArrayList<>();for(var item:data.path("items"))result.add(item.path("id").asText());return result;}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_support_"+n,"password",PASSWORD)))).build();
        // 断言 HTTP 200，确认成功返回业务结果。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 封装任务的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> tasks(String name,String token,String query,int status)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=tasks"+(query.isEmpty()?"":"&"+query))).timeout(Duration.ofSeconds(10));if(token!=null)request.header("Authorization","Bearer "+token);
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("synthetic-private","credential=","error_message","job_no","created_by","source_code","title","summary","acknowledgedBy","userId","guest_key_hash","content","13800138000","jdbc:");return response;
    }
}
