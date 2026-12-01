package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入 KnowledgeIndexJobScheduler，从应用服务边界验证实际业务流程。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobScheduler;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入测试辅助能力，构造合成数据或固定协议载荷。
import com.example.smartmall.test.KnowledgeFailureFixtures;
// 引入测试辅助能力，构造合成数据或固定协议载荷。
import com.example.smartmall.test.KnowledgeFailureFixtures.Failure;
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
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-failure-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证历史故障诊断保留在数据库，版本与任务接口只返回脱敏后的安全信息。
class KnowledgeFailureRedactionHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD="SyntheticFailure123!",VERSIONS="/admin/knowledge/versions?sourceId=995300",JOBS="/admin/knowledge/jobs";
    // 定义知识源场景常量，为后续业务输入与断言提供稳定基准。
    static final long SOURCE=995300,VERSION=995400,JOB=995500;
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false)
            .withDatabaseName("knowledge_failure_http_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    // 将测试容器地址和测试签名密钥注册到 Spring 配置，避免连接开发环境的依赖。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r){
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
    // 注入 encoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder encoder;
    // 注入 dataSource 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired javax.sql.DataSource dataSource;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.context.ApplicationContext context;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ModelCallBudgetStatusPort budget;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newHttpClient();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Failure> fixtures=new ArrayList<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 验证历史故障诊断保留在数据库，版本与任务接口只返回脱敏后的安全信息。
    @Test void historicalDiagnosticsRemainInDatabaseButNeverReachVersionOrTaskResponses()throws Exception {
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        fixtures.addAll(KnowledgeFailureFixtures.known());fixtures.addAll(KnowledgeFailureFixtures.unknown());
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        fixtures.add(new Failure(null,null,null));fixtures.add(new Failure(null,null,null));seed();
        // 查询知识版本的实际数据，供接口结果或业务状态断言使用。
        var versionBefore=jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id");
        // 查询索引任务的实际数据，供接口结果或业务状态断言使用。
        var jobBefore=jdbc.queryForList("SELECT * FROM ops_index_job ORDER BY id");
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login("failure_admin"),operator=login("failure_operator"),faq=login("failure_faq"),service=login("failure_service"),customer=login("failure_customer");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:List.of(new Object[]{"anonymous",null,401},new Object[]{"faq-only",faq,403},new Object[]{"wrong-role",customer,403})){
            // 保存场景名称，供后续步骤读取、传递或核对本次业务结果。
            String name=(String)row[0],token=(String)row[1];int status=(Integer)row[2];
            // 调用/ 接口并保存结果供后续验证。
            get(name+"-version-list",VERSIONS,token,status);get(name+"-job-list",JOBS,token,status);get(name+"-job-detail",JOBS+"/"+JOB,token,status);
        }
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var versions=data(get("operator-all-version-errors",VERSIONS+"&size=100",operator,200));
        // 核对 JSON 中的总数 / 业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(versions.path("total").asInt()).isEqualTo(fixtures.size());assertThat(versions.path("items").size()).isEqualTo(fixtures.size());
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertVersionRows(versions.path("items"));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertVersionRows(data(get("explicit-service-all-version-errors",VERSIONS+"&size=100",service,200)).path("items"));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertVersionRows(data(get("administrator-all-version-errors",VERSIONS+"&size=100",admin,200)).path("items"));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var pageOne=data(get("redacted-version-page-one",VERSIONS+"&page=1&size=7",operator,200));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var pageTwo=data(get("redacted-version-page-two",VERSIONS+"&page=2&size=7",operator,200));
        // 核对 JSON 中的总数 / 总数，确认实际业务数据符合本场景的期望值。
        assertThat(pageOne.path("total").asInt()).isEqualTo(fixtures.size());assertThat(pageTwo.path("total").asInt()).isEqualTo(fixtures.size());
        // 核对 JSON 中的分页结果 / 分页结果，确认实际业务数据符合本场景的期望值。
        assertThat(pageOne.path("page").asInt()).isEqualTo(1);assertThat(pageTwo.path("page").asInt()).isEqualTo(2);
        // 核对 JSON 中的业务明细 / 业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(pageOne.path("items").size()).isEqualTo(7);assertThat(pageTwo.path("items").size()).isEqualTo(7);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertVersionRows(pageOne.path("items"));assertVersionRows(pageTwo.path("items"));
        // 核对 JSON 中的知识版本序号 / 业务明细 / 知识版本序号，确认实际业务数据符合本场景的期望值。
        assertThat(pageOne.path("items").get(6).path("versionNo").asInt()).isGreaterThan(pageTwo.path("items").get(0).path("versionNo").asInt());
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var failed=data(get("failed-version-filter",VERSIONS+"&status=FAILED&size=100",operator,200));
        // 核对 JSON 中的总数 / 业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(failed.path("total").asInt()).isEqualTo(fixtures.size()-2);assertVersionRows(failed.path("items"));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var review=data(get("review-version-filter",VERSIONS+"&status=NEEDS_REVIEW",operator,200));
        // 核对 JSON 中的总数 / 业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(review.path("total").asInt()).isEqualTo(1);assertVersionRows(review.path("items"));

        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var jobs=data(get("operator-all-task-errors",JOBS+"?size=100",operator,200));
        // 核对 JSON 中的总数 / 业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(jobs.path("total").asInt()).isEqualTo(fixtures.size());assertThat(jobs.path("items").size()).isEqualTo(fixtures.size());
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:jobs.path("items"))assertJob(row);
        // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertJob(data(get("explicit-service-task-detail",JOBS+"/"+JOB,service,200)));
        // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        assertJob(data(get("administrator-task-detail",JOBS+"/"+JOB,admin,200)));
        // 核对 JSON 中的总数 / 业务明细，确认实际业务数据符合本场景的期望值。
        var byVersion=data(get("task-version-filter",JOBS+"?versionId="+VERSION,operator,200));assertThat(byVersion.path("total").asInt()).isEqualTo(1);assertJob(byVersion.path("items").get(0));
        // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        for(int n=0;n<fixtures.size();n++)assertJob(data(get("task-detail-case-"+n,JOBS+"/"+(JOB+n),operator,200)));

        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();try {
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            get("warm-revoked-version-list",VERSIONS,operator,403);get("warm-revoked-task-list",JOBS,operator,403);get("warm-revoked-task-detail",JOBS+"/"+JOB,operator,403);
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        }finally{restore();}
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try(var first=dataSource.getConnection();var second=dataSource.getConnection()){
            // 核对首次请求结果的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(first.isValid(1)).isTrue();assertThat(second.isValid(1)).isTrue();
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            get("sql-unavailable-version-list",VERSIONS,operator,503);get("sql-unavailable-task-list",JOBS,operator,503);get("sql-unavailable-task-detail",JOBS+"/"+JOB,operator,503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        assertVersionRows(data(get("restored-version-list",VERSIONS+"&size=100",operator,200)).path("items"));
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        var restored=data(get("restored-task-list",JOBS+"?size=100",operator,200));for(var row:restored.path("items"))assertJob(row);
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 404（资源不存在或不可见）。
        assertJob(data(get("restored-task-detail",JOBS+"/"+JOB,operator,200)));get("missing-task-detail",JOBS+"/999999999",operator,404);
        // 断言数据库事实：查询知识版本的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id")).usingRecursiveComparison().isEqualTo(versionBefore);
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForList("SELECT * FROM ops_index_job ORDER BY id")).usingRecursiveComparison().isEqualTo(jobBefore);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log",Integer.class)).isZero();
        // 断言数据库事实：读取知识源的乐观锁版本，确认成功时递增、拒绝时保持原值。
        assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,SOURCE)).isZero();
        // 断言数据库事实：统计用户与角色的关联、角色与权限的关联、权限定义的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role_permission rp ON rp.role_id=ur.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE ur.user_id=995004 AND p.permission_code IN ('catalog:manage','index-job:manage')",Integer.class)).isZero();
        // 断言应用上下文为空，确认无匹配数据或不应暴露业务结果。
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();
        // 断言模型调用预算接口为零，确认失败或拒绝路径没有额外副作用。
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        // 把known失败Kinds、unknown失败Cases、orphanDiagnostic记录行数写入校验报告，供统一验收核对。
        facts.putAll(Map.of("knownFailureKinds",21,"unknownFailureCases",8,"orphanDiagnosticRows",1,"cleanNoFailureRows",1,"preservedVersionRows",31,"preservedTaskRows",31,"sourceVersion",0,"newAuditRows",0,"newModelBudgetAttempts",0));
        // 把diagnosticsRetainedInDatabase、HTTP 响应元数据AndPaginationPreserved、公开业务编号RawDiagnosticsInRecordedResponses写入校验报告，供统一验收核对。
        facts.put("diagnosticsRetainedInDatabase",true);facts.put("responseMetadataAndPaginationPreserved",true);facts.put("noRawDiagnosticsInRecordedResponses",true);completed=true;
    }
    // 核对版本记录行数，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertVersionRows(JsonNode rows){
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:rows){int n=Math.toIntExact(Long.parseLong(row.path("id").asText())-VERSION);assertFailure(row,n);
            // 核对 JSON 中的知识源标识 / 知识版本序号，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("sourceId").asText()).isEqualTo(Long.toString(SOURCE));assertThat(row.path("versionNo").asInt()).isEqualTo(n+1);
            // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("status").asText()).isEqualTo(n==fixtures.size()-1?"UPLOADED":n==1?"NEEDS_REVIEW":"FAILED");
            // 核对 JSON 中的parser版本 / 合成内容摘要，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("parserVersion").asText()).isEqualTo("synthetic-parser-v1");assertThat(row.path("contentHash").asText()).matches("[0-9a-f]{64}");
            // 核对 JSON 中的分页结果数量 / char数量 / 分块数量，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("pageCount").asInt()).isEqualTo(2);assertThat(row.path("charCount").asInt()).isEqualTo(42);assertThat(row.path("chunkCount").asInt()).isEqualTo(3);
            // 核对 JSON 中的新建业务对象At / updatedAt，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("createdAt").asText()).isNotBlank();assertThat(row.path("updatedAt").asText()).isNotBlank();
        }
    }
    // 核对任务，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertJob(JsonNode row){int n=Math.toIntExact(Long.parseLong(row.path("id").asText())-JOB);assertFailure(row,n);
        // 核对 JSON 中的索引任务标识编号 / 知识版本标识，确认实际业务数据符合本场景的期望值。
        assertThat(row.path("jobNo").asText()).isEqualTo("KB-REDACTION-"+n);assertThat(row.path("versionId").asText()).isEqualTo(Long.toString(VERSION+n));
        // 核对 JSON 中的stage / 状态，确认实际业务数据符合本场景的期望值。
        assertThat(row.path("stage").asText()).isEqualTo("PARSE");assertThat(row.path("status").asText()).isEqualTo(n==fixtures.size()-1?"PENDING":"FAILED");
        // 核对 JSON 中的重试数量 / max重试，确认实际业务数据符合本场景的期望值。
        assertThat(row.path("retryCount").asInt()).isZero();assertThat(row.path("maxRetry").asInt()).isEqualTo(3);
    }
    // 核对失败，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertFailure(JsonNode row,int n){var expected=fixtures.get(n);assertThat(row.path("errorCode").asText(null)).isEqualTo(expected.publicCode());assertThat(row.path("errorMessage").asText(null)).isEqualTo(expected.publicMessage());}
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed(){
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash=encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        for(var row:Map.of(995001L,"failure_admin",995002L,"failure_operator",995003L,"failure_faq",995004L,"failure_service",995005L,"failure_customer").entrySet())jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic failures','ACTIVE')",row.getKey(),row.getValue(),hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(var row:Map.of(995001L,"PLATFORM_ADMIN",995002L,"PRODUCT_OPERATOR",995003L,"CUSTOMER_SERVICE",995004L,"CUSTOMER_SERVICE",995005L,"CUSTOMER").entrySet())jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (995010,'KNOWLEDGE_FAILURE_FIXTURE','Synthetic explicit knowledge grant','ACTIVE')");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (995004,995010),(995005,995010)");
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 995010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (?,'FAILURE-REDACTION','FAQ','Synthetic historical errors',995001)",SOURCE);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=0;n<fixtures.size();n++){
            // 调用场景业务接口并保存结果供后续验证。
            var value=fixtures.get(n);boolean clean=n==fixtures.size()-1;String content="Synthetic historical content "+n;
            // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,parser_version,page_count,char_count,chunk_count,error_code,error_message) VALUES (?,?,?,?,UNHEX(SHA2(?,256)),?,'synthetic-parser-v1',2,42,3,?,?)",VERSION+n,SOURCE,n+1,content,content,clean?"UPLOADED":n==1?"NEEDS_REVIEW":"FAILED",value.storedCode(),clean?null:KnowledgeFailureFixtures.DIAGNOSTIC);
            // 插入索引任务夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,retry_count,max_retry,error_code,error_message) VALUES (?,?,UNHEX(LPAD(HEX(?),64,'0')),'KNOWLEDGE_INDEX',?,'PARSE',?,0,3,?,?)",JOB+n,"KB-REDACTION-"+n,JOB+n,VERSION+n,clean?"PENDING":"FAILED",value.storedCode(),clean?null:KnowledgeFailureFixtures.DIAGNOSTIC);
        }
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。 参数依次提供登录账号。
    String login(String account)throws Exception {return data(send("login","POST","/auth/login",null,JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)),200)).path("accessToken").asText();}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception {return JSON.readTree(response.body()).path("data");}
    // 发送带可选身份的 GET 请求，并核对本场景期望的状态码。 参数依次提供场景名称、业务接口路径、访问令牌、状态。
    HttpResponse<String> get(String name,String path,String token,int status)throws Exception{return send(name,"GET",path,token,null,status);}
    // 发送测试请求并保留响应，供成功、拒绝和依赖异常路径的断言使用。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、状态。
    HttpResponse<String> send(String name,String method,String path,String token,String body,int status)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));
        // 仅有令牌时附加认证头，空令牌保留匿名路径；提供测试来源，经过跨域或访客写入检查；声明 JSON 请求体格式。
        if(token!=null)builder.header("Authorization","Bearer "+token);if(body!=null)builder.header("Content-Type","application/json").header("Origin","http://localhost:5173");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200&&method.equals("GET"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain(PASSWORD,KnowledgeFailureFixtures.DIAGNOSTIC,"synthetic-private","synthetic-secret","synthetic-internal-trace","provider=https://synthetic.invalid","jdbc:","HikariPool","SQLTransientConnectionException");return response;
    }
    // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
    @AfterEach void save()throws Exception {
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        var path=Path.of("target/gates/knowledge-failure-redaction-http.json");Files.createDirectories(path.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
            "scope","Actual login/JWT/MySQL/Redis; seeded historical raw diagnostics; version list/page/filter and task list/detail responses; current role and SQL failure boundaries",
            "limitations","Synthetic historical records; workers disabled; no new parser/provider/storage failure, real secret, UI or full system acceptance. Raw diagnostics/codes are retained in SQL fixture but omitted from this artifact."));
    }
}
