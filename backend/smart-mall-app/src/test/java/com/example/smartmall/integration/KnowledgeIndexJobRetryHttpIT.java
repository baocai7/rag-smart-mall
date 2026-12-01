package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;
// 引入知识管理的领域或应用类型，供本集成场景使用。
import com.example.smartmall.knowledge.application.*;
// 引入 JdbcKnowledgeIndexJobRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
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
// 控制故障只触发一次，避免恢复路径继续被探针干扰。
import java.util.concurrent.atomic.AtomicBoolean;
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
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 保留真实 Bean 行为，并在目标方法边界加入可控探针。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-job-retry-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证知识索引重试受当前权限、任务生命周期及审计原子性约束。
class KnowledgeIndexJobRetryHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/knowledge/jobs";
    // 定义任务场景常量，为后续业务输入与断言提供稳定基准。
    static final long JOB=997300,SOURCE=997100,VERSION=997200;
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_job_retry_http_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    // 将测试容器地址和测试签名密钥注册到 Spring 配置，避免连接开发环境的依赖。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 encoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder encoder;
    // 注入 dataSource 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired javax.sql.DataSource dataSource;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.context.ApplicationContext context;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ModelCallBudgetStatusPort budget;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcKnowledgeIndexJobRepository repository;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newHttpClient();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 验证知识索引重试受当前权限、任务生命周期及审计原子性约束。
    @Test void currentAuthorityLifecycleAndAuditFenceTheKnowledgeRetry() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login("knowledge_retry_admin"),operator=login("knowledge_retry_operator"),
                // 通过真实登录取得顾客身份，后续持续复用该令牌检验授权变化。
                faq=login("knowledge_retry_faq"),service=login("knowledge_retry_service"),customer=login("knowledge_retry_customer");
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        call("anonymous-list","GET",BASE,null,401);
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        call("faq-only-cannot-manage-knowledge-jobs","GET",BASE,faq,403);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("wrong-role-with-knowledge-grant","GET",BASE,customer,403);
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(data(call("operator-list","GET",BASE,operator,200)).path("total").asInt()).isEqualTo(9);
        // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var detail=data(call("fixed-error-summary","GET",BASE+"/"+JOB,operator,200));
        // 核对 JSON 中的错误消息，确认实际业务数据符合本场景的期望值。
        assertThat(detail.path("errorMessage").asText()).isEqualTo("Knowledge document could not be parsed.");
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        var initial=state(0);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-jwt-list-revoked","GET",BASE,operator,403);
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-jwt-detail-revoked","GET",BASE+"/"+JOB,operator,403);
            // 调用索引任务重试接口，提交当前任务版本并核对期望状态。
            retry("warm-jwt-retry-revoked",0,operator,403);
            // 断言业务状态快照为零，确认失败或拒绝路径没有额外副作用。
            assertThat(state(0)).isEqualTo(initial);assertThat(audits(0)).isZero();
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        } finally {restore();}
        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=997002");
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {call("warm-jwt-disabled-user","GET",BASE,operator,403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=997002");}
        // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {call("warm-jwt-disabled-role","GET",BASE,operator,403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");}
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()) {
            // 核对首个并发结果的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(a.isValid(1)).isTrue();assertThat(b.isValid(1)).isTrue();
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("authorization-database-unavailable","GET",BASE,operator,503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("database-restored-list","GET",BASE,operator,200);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String id:List.of("0","-1","9223372036854775808","18446744073709551615")) {
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-version-id-"+id,"GET",BASE+"?versionId="+id,operator,400);
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-job-id-"+id,"GET",BASE+"/"+id,operator,400);
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-retry-id-"+id,"POST",BASE+"/"+id+"/retry",operator,400);
        }
        // 调用/ 接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("non-knowledge-hidden","GET",BASE+"/"+(JOB+10),operator,404);
        // 调用索引任务重试接口，提交当前任务版本并核对期望状态。
        retry("non-knowledge-retry-notfound",10,operator,404);
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        call("missing-detail","GET",BASE+"/9999999",operator,404);
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        call("missing-retry","POST",BASE+"/9999999/retry",operator,404);
        // 调用/ 接口并保存结果供后续验证，预期 404（资源不存在或不可见）。
        call("deleted-source-hidden","GET",BASE+"/"+(JOB+7),operator,404);
        // 调用索引任务重试接口，提交当前任务版本并核对期望状态。
        retry("deleted-source-retry-notfound",7,operator,404);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n:List.of(4,5,6,8)) {
            // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
            var before=state(n);retry("lifecycle-or-budget-denied-"+n,n,operator,409);
            // 断言业务状态快照为零，确认失败或拒绝路径没有额外副作用。
            assertThat(state(n)).isEqualTo(before);assertThat(audits(n)).isZero();
        }
        // 保存审计记录Initial，供后续步骤读取、传递或核对本次业务结果。
        var auditInitial=state(1);
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("CREATE TRIGGER reject_knowledge_retry_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED' AND NEW.target_id='997301' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic retry audit rejection'; END IF; END");
        // 断言业务状态快照为零，确认失败或拒绝路径没有额外副作用。
        try {retry("audit-failure-rolls-back-queue",1,operator,503);assertThat(state(1)).isEqualTo(auditInitial);assertThat(audits(1)).isZero();}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.execute("DROP TRIGGER reject_knowledge_retry_audit");}
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(1,retry("retry-after-audit-restored",1,operator,202),"PRODUCT_OPERATOR");
        // 核对审计数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        retry("accepted-retry-repeat-conflicts",1,operator,409);assertThat(audits(1)).isEqualTo(1);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var pool=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 保存首个并发结果，供后续步骤读取、传递或核对本次业务结果。
            var a=pool.submit(()->retry("concurrent-a",0,operator,202,409));
            // 保存请求构造器，供后续步骤读取、传递或核对本次业务结果。
            var b=pool.submit(()->retry("concurrent-b",0,operator,202,409));
            // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(202,409);
            // 验证已接受动作返回的业务字段及落库结果。
            accepted(0,first.statusCode()==202?first:second,"PRODUCT_OPERATOR");
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var revokedInitial=state(2);var once=new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{Object result=inv.callRealMethod();long id=inv.getArgument(0);
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if(id==JOB+2&&Boolean.TRUE.equals(result)&&once.compareAndSet(true,false))
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;}).when(repository).scheduleRetry(anyLong(),anyInt(),any());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用索引任务重试接口，提交当前任务版本并核对期望状态。
            retry("grant-revoked-after-queue-update",2,operator,403);
            // 断言业务状态快照为零，确认失败或拒绝路径没有额外副作用。
            assertThat(state(2)).isEqualTo(revokedInitial);assertThat(audits(2)).isZero();
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        } finally {restore();doCallRealMethod().when(repository).scheduleRetry(anyLong(),anyInt(),any());}
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(2,retry("grant-restored-retry",2,operator,202),"PRODUCT_OPERATOR");
        // 断言数据库事实：统计用户与角色的关联、角色与权限的关联、权限定义的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role_permission rp ON rp.role_id=ur.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE ur.user_id=997004 AND p.permission_code IN ('catalog:manage','index-job:manage')",Integer.class)).isZero();
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(3,retry("explicit-knowledge-grant-customer-service-retry",3,service,202),"CUSTOMER_SERVICE");
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(9,retry("administrator-retry",9,admin,202),"PLATFORM_ADMIN");
        // 保存审计记录路径，供后续步骤读取、传递或核对本次业务结果。
        String auditPath="/admin/platform/audit-logs?actionCode=KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED&targetType=KNOWLEDGE_INDEX_JOB&limit=20";
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var visibleAudits=data(call("administrator-audit-query","GET",auditPath,admin,200));
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(visibleAudits.path("items").size()).isEqualTo(5);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:visibleAudits.path("items")){
            // 核对 JSON 中的操作编码，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("actionCode").asText()).isEqualTo("KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED");
            // 核对 JSON 中的探针目标Type，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("targetType").asText()).isEqualTo("KNOWLEDGE_INDEX_JOB");
        }
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        call("service-audit-query-denied","GET",auditPath,service,403);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(5);
        // 断言数据库事实：统计索引任务的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='RETRY_WAIT'",Integer.class)).isEqualTo(5);
        // 断言数据库事实：统计知识版本的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE status='FAILED'",Integer.class)).isEqualTo(9);
        // 断言数据库事实：读取知识版本的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,VERSION+5)).isEqualTo("ACTIVE");
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB+4)).isEqualTo(3);
        // 断言应用上下文为空，确认无匹配数据或不应暴露业务结果。
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();
        // 断言目标依赖从未被调用，验证拒绝路径在不允许的外部或仓储操作之前终止。
        verify(repository,never()).claimBatch(anyString(),anyInt(),any(),any());
        // 断言模型调用预算接口为零，确认失败或拒绝路径没有额外副作用。
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String table:List.of("ai_knowledge_chunk","ops_outbox_event","ops_product_index_rebuild","ops_product_index_cleanup"))
            // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).as(table).isZero();
        // 把重试审计记录行数、queued知识任务、concurrentAccepted写入校验报告，供统一验收核对。
        facts.putAll(Map.of("retryAuditRows",5,"queuedKnowledgeJobs",5,"concurrentAccepted",1,"concurrentConflicts",1,
                "postUpdateRevocationRolledBack",true,"sourceVersionLifecyclePreserved",true,"exhaustedRetryCount",3,
                "embeddingBudgetAttempts",0,"chatBudgetAttempts",0,"knowledgeChunkRows",0));
        // 把authorization写入校验报告，供统一验收核对。
        facts.put("authorization","ACTIVE user plus ACTIVE CUSTOMER_SERVICE/PRODUCT_OPERATOR/PLATFORM_ADMIN role and current knowledge:manage; FAQ-only and wrong role denied; explicit CS grant needs no product permissions");
        // 把fixtures写入校验报告，供统一验收核对。
        facts.put("fixtures",List.of("synthetic inline knowledge versions and failed jobs","real JWT warmed before role/grant revocation",
                "separate-thread committed grant revoke after queue update","audit rejection trigger creation/removal",
                "local two-connection Hikari pool exhausted then restored","all workers disabled and model endpoints blank"));
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed=true;
    }

    // 验证已接受动作返回的业务字段及落库结果。
    void accepted(int n,HttpResponse<String> response,String role)throws Exception {
        // 解析 JSON 并保存响应根节点，供后续读取业务字段或构造断言。
        var root=JSON.readTree(response.body());var value=root.path("data");long id=JOB+n;
        // 核对 JSON 中的状态 / 索引任务标识，确认实际业务数据符合本场景的期望值。
        assertThat(value.path("status").asText()).isEqualTo("RETRY_WAIT");assertThat(value.path("jobId").asText()).isEqualTo(Long.toString(id));
        // 保存下一轮提交结果，供后续步骤读取、传递或核对本次业务结果。
        var next=LocalDateTime.parse(value.path("nextRetryAt").asText());
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,id)).isEqualTo(next);
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,id)).isEqualTo(2);
        // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
        var cleared=jdbc.queryForMap("SELECT error_code,error_message,finished_at,lease_owner,lease_until,heartbeat_at FROM ops_index_job WHERE id=?",id);
        // 核对cleared的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(cleared.values()).containsOnlyNulls();
        // 断言数据库事实：读取知识版本的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,VERSION+n)).isEqualTo("FAILED");
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var audit=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.nextRetryAt')) AS next_at,JSON_EXTRACT(after_json,'$.retryCount') AS retry_count FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Long.toString(id));
        // 核对 JSON 中的链路标识，确认实际业务数据符合本场景的期望值。
        assertThat(audit.get("actor_role_code")).isEqualTo(role);assertThat(audit.get("trace_id")).isEqualTo(root.path("traceId").asText());
        // 核对审计记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(audit.get("next_at")).isEqualTo(next.toString());assertThat(audit.get("retry_count").toString()).isEqualTo("2");
        // 核对审计数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(audits(n)).isEqualTo(1);
    }
    // 封装业务状态快照的业务调用与数据读取，供场景组合真实接口并检查响应。
    List<Map<String,Object>> state(int n) {
        // 查询知识源、知识版本、索引任务的实际数据，供接口结果或业务状态断言使用。
        return jdbc.queryForList("SELECT j.status,j.retry_count,j.next_retry_at,j.error_code,j.error_message,j.finished_at,j.lease_owner,j.lease_until,j.heartbeat_at,v.status AS version_status,v.error_code AS version_error,s.status AS source_status,s.deleted_at FROM ops_index_job j JOIN ai_knowledge_version v ON v.id=j.knowledge_version_id JOIN ai_knowledge_source s ON s.id=v.source_id WHERE j.id=?",JOB+n);
    }
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(int n){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Integer.class,Long.toString(JOB+n));}
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash=encoder.encode(PASSWORD);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:Map.of(997001L,"knowledge_retry_admin",997002L,"knowledge_retry_operator",997003L,"knowledge_retry_faq",997004L,"knowledge_retry_service",997005L,"knowledge_retry_customer").entrySet())
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic knowledge retry','ACTIVE')",row.getKey(),row.getValue(),hash);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:Map.of(997001L,"PLATFORM_ADMIN",997002L,"PRODUCT_OPERATOR",997003L,"CUSTOMER_SERVICE",997004L,"CUSTOMER_SERVICE",997005L,"CUSTOMER").entrySet())
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (997010,'KNOWLEDGE_RETRY_FIXTURE','Synthetic extra grant','ACTIVE')");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (997004,997010),(997005,997010)");
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 997010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=0;n<10;n++) {
            // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by,deleted_at) VALUES (?,?,'FAQ','Synthetic knowledge retry',?,997001,?)",SOURCE+n,"KNOWLEDGE-RETRY-"+n,n==6?"DISABLED":"ENABLED",n==7?LocalDateTime.of(2026,10,28,0,0):null);
            // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,error_code,error_message) VALUES (?,?,1,'Synthetic reviewed content',UNHEX(SHA2(?,256)),?,'DOCUMENT_PARSE_FAILED','synthetic version failure')",VERSION+n,SOURCE+n,"knowledge-retry-"+n,n==5?"ACTIVE":"FAILED");
            // 插入索引任务夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,progress_percent,retry_count,max_retry,error_code,error_message,finished_at,lease_owner,lease_until,heartbeat_at) VALUES (?,?,UNHEX(LPAD(HEX(?),64,'0')),'KNOWLEDGE_INDEX',?,?,'FAILED',20,?,3,'DOCUMENT_PARSE_FAILED','private upstream storage detail',UTC_TIMESTAMP(3),'stale-worker',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))",JOB+n,"KB-RETRY-"+n,JOB+n,VERSION+n,n==8?"DONE":"PARSE",n==4?3:1);
        }
        // 插入索引任务夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,stage,status,retry_count,max_retry) VALUES (?,'KB-RETRY-FULL',UNHEX(LPAD(HEX(?),64,'0')),'FULL_REBUILD','DONE','FAILED',1,3)",JOB+10,JOB+10);
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。 参数依次提供登录账号。
    String login(String account)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(uri("/auth/login")).header("Origin","http://localhost:5173").header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","login","status",result.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(result.statusCode()).isEqualTo(200);return data(result).path("accessToken").asText();
    }
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 调用索引任务重试接口，提交当前任务版本并核对期望状态。
    HttpResponse<String> retry(String name,int n,String token,int... expected)throws Exception{return call(name,"POST",BASE+"/"+(JOB+n)+"/retry",token,expected);}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,int... expected)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        // 提供测试来源，经过跨域或访客写入检查。
        if(method.equals("POST"))request.header("Origin","http://localhost:5173");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result=http.send(request.method(method,HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",result.statusCode()));assertThat(result.statusCode()).as(name+" "+result.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(result.statusCode()<300&&path.startsWith(BASE))assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(result.body()).doesNotContain(PASSWORD,"password_hash","jdbc:","SIGNAL SQLSTATE","synthetic retry audit rejection","leaseToken","private upstream storage detail");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
    @AfterEach void save()throws Exception {
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        var p=Path.of("target/gates/knowledge-index-job-retry-http.json");Files.createDirectories(p.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual JWT current-role/grant checks, knowledge retry lifecycle and audit atomicity, concurrent CAS and post-update grant revocation",
                "limitations","Synthetic failed inline versions, lifecycle/grant/audit-trigger faults and local pool exhaustion; workers disabled so accepted means queued, not indexing, publication or model calls."));
    }
}
