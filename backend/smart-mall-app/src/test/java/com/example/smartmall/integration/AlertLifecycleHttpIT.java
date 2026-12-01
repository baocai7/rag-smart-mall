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
// 本集成测试验证告警确认与关闭原子落库并写入审计，同时反映在工作台统计中。
class AlertLifecycleHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("alert_lifecycle_it").withUsername("test").withPassword("synthetic-test");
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

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证告警确认与关闭原子落库并写入审计，同时反映在工作台统计中。
    void realActionsAreAtomicAuditedAndReflectedInDashboard() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login(1), customer=login(2), operator=login(3);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous-list",null,"GET",alerts(),401);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous-ack",null,"POST",action(948101,"acknowledgement"),401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-list",customer,"GET",alerts(),403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("customer-ack",customer,"POST",action(948101,"acknowledgement"),403);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("operator-close",operator,"POST",action(948101,"closure"),403);
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        String forged=issuer.issue(948002,"synthetic-alert-forged",List.of("PLATFORM_ADMIN")).value();
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        request("signed-role-cannot-expand-db-authority",forged,"POST",action(948101,"acknowledgement"),403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var initial=data(request("initial-list",admin,"GET",alerts(),200));
        // 核对初始业务快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(initial.size()).isEqualTo(3);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        request("invalid-filter",admin,"GET",alerts()+"?status=UNSUPPORTED",400);
        // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
        counts(admin,3,"initial-dashboard-count");
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        request("open-cannot-close",admin,"POST",action(948101,"closure"),409);
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        request("missing-alert",admin,"POST",action(948199,"acknowledgement"),404);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("zero-id",admin,"POST",action(0,"acknowledgement"),400);
        // 断言审计记录数量为零，确认失败或拒绝路径没有额外副作用。
        assertThat(auditCount(948101)).isZero();

        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var ack=request("acknowledge-open",admin,"POST",action(948101,"acknowledgement"),200);
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(data(ack).path("status").asText()).isEqualTo("ACKNOWLEDGED");
        // 核对 JSON 中的acknowledgedBy，确认实际业务数据符合本场景的期望值。
        assertThat(data(ack).path("acknowledgedBy").asText()).isEqualTo("948001");
        // 核对 JSON 中的acknowledgedAt，确认实际业务数据符合本场景的期望值。
        assertThat(data(ack).path("acknowledgedAt").asText()).isNotBlank();
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(948101,"ALERT_ACKNOWLEDGED","ACKNOWLEDGED",ack);
        // 查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        var acknowledgedAt=jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948101",java.time.LocalDateTime.class);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        request("repeat-ack-conflicts",admin,"POST",action(948101,"acknowledgement"),409);
        // 核对审计记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(auditCount(948101)).isEqualTo(1);
        // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
        counts(admin,3,"acknowledgement-still-counts-as-pending");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var close=request("close-acknowledged",admin,"POST",action(948101,"closure"),200);
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(data(close).path("status").asText()).isEqualTo("CLOSED");
        // 核对 JSON 中的closedAt，确认实际业务数据符合本场景的期望值。
        assertThat(data(close).path("closedAt").asText()).isNotBlank();
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948101",java.time.LocalDateTime.class)).isEqualTo(acknowledgedAt);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(948101,"ALERT_CLOSED","CLOSED",close);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        request("repeat-close-conflicts",admin,"POST",action(948101,"closure"),409);
        // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
        request("closed-cannot-ack",admin,"POST",action(948101,"acknowledgement"),409);
        // 核对审计记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(auditCount(948101)).isEqualTo(2);
        // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
        counts(admin,2,"closure-decreases-dashboard-count");
        // 核对工作台任务标识集合，确认只包含当前范围且尚需处理的业务对象。
        taskIds(admin,Set.of("948102","948103"),"closed-absent-from-dashboard-tasks");

        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var first=http.sendAsync(build(admin,"POST",action(948102,"acknowledgement")),HttpResponse.BodyHandlers.ofString());
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var second=http.sendAsync(build(admin,"POST",action(948102,"acknowledgement")),HttpResponse.BodyHandlers.ofString());
        // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
        var one=first.get(10,java.util.concurrent.TimeUnit.SECONDS);
        // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
        var two=second.get(10,java.util.concurrent.TimeUnit.SECONDS);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent-ack-one","status",one.statusCode()));
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent-ack-two","status",two.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);
        // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(status(948102)).isEqualTo("ACKNOWLEDGED");
        // 核对审计记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(auditCount(948102)).isEqualTo(1);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(948102,"ALERT_ACKNOWLEDGED","ACKNOWLEDGED",one.statusCode()==200?one:two);

        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_alert_fault SET phase=1 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证。
        var failedAck=request("audit-insert-rejected-after-state-update",admin,"POST",action(948103,"acknowledgement"),500);
        // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
        assertThat(JSON.readTree(failedAck.body()).path("code").asText()).isEqualTo("ERR-017");
        // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(status(948103)).isEqualTo("OPEN");
        // 断言审计记录数量为零，确认失败或拒绝路径没有额外副作用。
        assertThat(auditCount(948103)).isZero();
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT acknowledged_by FROM ops_alert_event WHERE id=948103",Long.class)).isNull();
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class)).isNull();
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_alert_fault SET phase=0 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var recoveredAck=request("ack-after-fault-recovery",admin,"POST",action(948103,"acknowledgement"),200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(948103,"ALERT_ACKNOWLEDGED","ACKNOWLEDGED",recoveredAck);
        // 查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        var beforeFailedClose=jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_alert_fault SET phase=2 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证。
        request("close-audit-failure-rolls-back",admin,"POST",action(948103,"closure"),500);
        // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(status(948103)).isEqualTo("ACKNOWLEDGED");
        // 核对审计记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(auditCount(948103)).isEqualTo(1);
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT closed_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class)).isNull();
        // 断言数据库事实：查询ops_alert_event的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class)).isEqualTo(beforeFailedClose);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_alert_fault SET phase=0 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var recoveredClose=request("close-after-fault-recovery",admin,"POST",action(948103,"closure"),200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(948103,"ALERT_CLOSED","CLOSED",recoveredClose);
        // 核对审计记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(auditCount(948103)).isEqualTo(2);
        // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
        counts(admin,1,"rollback-and-recovery-counts-agree");
        // 核对工作台任务标识集合，确认只包含当前范围且尚需处理的业务对象。
        taskIds(admin,Set.of("948102"),"only-concurrent-alert-remains");

        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var heldOne=pool.getConnection();var heldTwo=pool.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            request("warm-auth-business-db-unavailable",admin,"POST",action(948102,"closure"),503);
        }
        // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(status(948102)).isEqualTo("ACKNOWLEDGED");
        // 核对审计记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(auditCount(948102)).isEqualTo(1);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var recoveredDb=request("db-recovery-close",admin,"POST",action(948102,"closure"),200);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertAudit(948102,"ALERT_CLOSED","CLOSED",recoveredDb);
        // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
        counts(admin,0,"all-alerts-closed-count-zero");
        // 核对工作台任务标识集合，确认只包含当前范围且尚需处理的业务对象。
        taskIds(admin,Set.of(),"all-closed-no-tasks");
        // 核对业务数据节点与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(data(request("closed-filter",admin,"GET",alerts()+"?status=CLOSED&severity=CRITICAL&component=MYSQL&limit=3",200)).size()).isEqualTo(3);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT'",Integer.class)).isEqualTo(6);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))
            // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).as(table).isZero();
    }

    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures() {
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=3;n++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic alert lifecycle','ACTIVE')",948000+n,"alert_lifecycle_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",948000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR").get(n-1));
        }
        // 插入ops_alert_event夹具，建立本场景需要的关联关系和初始状态。
        for(int n=1;n<=3;n++) jdbc.update("INSERT INTO ops_alert_event(id,alert_code,severity,component,summary) VALUES (?,'SYNTHETIC_LIFECYCLE','CRITICAL','MYSQL','Synthetic operational alert')",948100+n);
        // 建立测试故障控制表，通过开关控制后续 SQL 失败时机。
        jdbc.execute("CREATE TABLE synthetic_alert_fault (id INT PRIMARY KEY,phase INT NOT NULL)");
        // 插入synthetic_alert_fault夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO synthetic_alert_fault(id,phase) VALUES (1,0)");
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("""
                CREATE TRIGGER reject_synthetic_alert_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW
                BEGIN
                  IF NEW.target_type='ALERT_EVENT' AND NEW.target_id='948103' AND
                     ((NEW.action_code='ALERT_ACKNOWLEDGED' AND (SELECT phase FROM synthetic_alert_fault WHERE id=1)=1)
                     OR (NEW.action_code='ALERT_CLOSED' AND (SELECT phase FROM synthetic_alert_fault WHERE id=1)=2)) THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic alert audit failure';
                  END IF;
                END
                """);
    }
    // 将本次测试的请求与业务事实归档到校验报告。
    @AfterEach void archiveRequests() throws Exception {
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path out=Path.of(System.getProperty("smartmall.gate.alert-lifecycle-output","target/gates/alert-lifecycle.json"));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(out.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "scope","Real local HTTP login/JWT/database roles, MySQL alert and audit transactions, Redis authorization cache, dashboard count/tasks projections",
                "limitations","Synthetic alert/control fixtures, no automatic alert detection, process death, DB disconnection, formal provider, frontend or full system acceptance"));
    }
    // 封装alerts的业务调用与数据读取，供场景组合真实接口并检查响应。
    String alerts(){return "/api/v1/admin/platform/alerts";}
    // 封装操作的业务调用与数据读取，供场景组合真实接口并检查响应。
    String action(long id,String action){return alerts()+"/"+id+"/"+action;}
    // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
    String status(long id){return jdbc.queryForObject("SELECT status FROM ops_alert_event WHERE id=?",String.class,id);}
    // 查询审计记录数量的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int auditCount(long id){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=?",Integer.class,Long.toString(id));}
    // 核对审计动作、角色及目标字段，确认业务成功后留下正确责任记录。
    void assertAudit(long id,String action,String expected,HttpResponse<String> response) {
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var rows=jdbc.queryForList("SELECT trace_id,actor_user_id,actor_role_code,result_code,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.status')) AS resulting_status FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=? AND action_code=?",Long.toString(id),action);
        // 核对数据库结果行的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rows).hasSize(1);
        // 核对本次业务结果与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(948001L);
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("result_code","SUCCESS").containsEntry("resulting_status",expected)
                .containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
    void counts(String token,long expected,String name)throws Exception {
        // 调用/api/v1/admin/dashboard 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var value=data(request(name,token,"GET","/api/v1/admin/dashboard",200));
        // 保存metrics，供后续步骤读取、传递或核对本次业务结果。
        var metrics=value.path("metrics");boolean found=false;
        // 核对 JSON 中的编码 / 记录数量，确认实际业务数据符合本场景的期望值。
        for(var metric:metrics)if(metric.path("code").asText().equals("PLATFORM_ALERTS")){assertThat(metric.path("count").asLong()).isEqualTo(expected);found=true;}
        // 核对查询到的业务记录的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(found).isTrue();
    }
    // 核对工作台任务标识集合，确认只包含当前范围且尚需处理的业务对象。
    void taskIds(String token,Set<String> expected,String name)throws Exception {
        // 调用/api/v1/admin/dashboard?view=tasks&metric=PLATFORM_ALERTS 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var value=data(request(name,token,"GET","/api/v1/admin/dashboard?view=tasks&metric=PLATFORM_ALERTS",200));
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(value.path("total").asLong()).isEqualTo(expected.size());
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        Set<String> actual=new HashSet<>();for(var item:value.path("items"))actual.add(item.path("id").asText());
        // 核对actual与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(actual).isEqualTo(expected);
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","alert_lifecycle_"+n,"password",PASSWORD)))).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 按指定故障计划构造测试配置或依赖，使工作进程使用独立且可控的运行参数。
    HttpRequest build(String token,String method,String path) {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)builder.header("Authorization","Bearer "+token);
        // 返回HTTP 请求构造器HTTP 方法，供调用方继续业务验证。
        return builder.method(method,HttpRequest.BodyPublishers.noBody()).build();
    }
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> request(String name,String token,String method,String path,int status)throws Exception {
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(build(token,method,path),HttpResponse.BodyHandlers.ofString());
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("synthetic alert audit failure","SQLSTATE","INSERT INTO","jdbc:","password_hash");
        // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
        if(status>=400)assertThat(JSON.readTree(response.body()).path("code").asText()).startsWith("ERR-");
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(path.startsWith("/api/v1/admin/dashboard")&&status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return response;
    }
}

