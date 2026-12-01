package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;
// 引入知识管理的领域或应用类型，供本集成场景使用。
import com.example.smartmall.knowledge.application.*;
// 引入 JdbcKnowledgeIndexJobRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
// 引入 JdbcKnowledgeSourceRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeSourceRepository;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 引入 MinioClient，为本场景提供所需的运行或测试能力。
import io.minio.MinioClient;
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

// 声明需要执行的业务验证场景。
@org.springframework.context.annotation.Import(KnowledgeUploadRegistrationHttpIT.TestClocks.class)
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "springdoc.api-docs.enabled=true",
 "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-upload-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证上传、审计、提交确认丢失及撤权等结果均不会误删已经成功登记的知识对象。
class KnowledgeUploadRegistrationHttpIT implements KnowledgeUploadRegistrationHost {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/knowledge/sources";
    // 定义访问场景常量，为后续业务输入与断言提供稳定基准。
    static final String ACCESS="synthetic-upload-registration",SECRET="synthetic-upload-registration-secret",BUCKET="synthetic-upload-registration";
    // 启动隔离的对象存储容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(n->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET)
            .withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_upload_http_it").withUsername("test").withPassword("synthetic-test")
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
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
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
    @MockitoSpyBean JdbcKnowledgeIndexJobRepository jobs;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean KnowledgeUploadRegistrationService registration;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobWriteRepository indexWrites;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionWriteRepository versionWrites;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean org.springframework.transaction.PlatformTransactionManager transactions;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.file.infrastructure.storage.MinioObjectStorage objects;
    // 注入 minio 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired io.minio.MinioClient minio;
    // 注入 cleanupClock 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired KnowledgeUploadTestClock cleanupClock;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.file.infrastructure.storage.MinioPrivateObjectPresence presence;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean com.example.smartmall.file.infrastructure.JdbcKnowledgeUploadCleanupRepository cleanups;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newHttpClient();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 保存本场景参与者或关联标识，供后续跨步骤调用复用。
    volatile long source,changedSource;
    // 创建故障模式，保存本步骤需要的状态或隔离测试对象。
    final java.util.concurrent.atomic.AtomicReference<String> mode=new java.util.concurrent.atomic.AtomicReference<>("NORMAL");
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    final AtomicBoolean loseCommit=new AtomicBoolean(),failObservation=new AtomicBoolean();
    // 创建提交确认丢失次数，保存本步骤需要的状态或隔离测试对象。
    final java.util.concurrent.atomic.AtomicInteger lostCommits=new java.util.concurrent.atomic.AtomicInteger(),puts=new java.util.concurrent.atomic.AtomicInteger(),deleteAttempts=new java.util.concurrent.atomic.AtomicInteger(),deletes=new java.util.concurrent.atomic.AtomicInteger();
    // 建立同步信号，控制并发请求在目标业务边界进入和释放。
    volatile CountDownLatch concurrentPuts=new CountDownLatch(0);
    // 保存本场景参与者或关联标识，供后续跨步骤调用复用。
    String operator,service,admin;

    // 验证上传、审计、提交确认丢失及撤权等结果均不会误删已经成功登记的知识对象。
    @Test void storageAndCommitOutcomesCannotDeleteRegisteredKnowledge()throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());configureFaults();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        admin=login("upload_admin");operator=login("upload_operator");service=login("upload_service");String faq=login("upload_faq"),customer=login("upload_customer");
        // 调用场景业务接口并保存结果供后续验证，预期 201（成功创建记录）。
        source=Long.parseLong(data(call("create-upload-source","POST",BASE,service,Map.of("sourceCode","UPLOAD-MAIN","sourceType","MANUAL","title","Synthetic upload source"),201)).path("id").asText());
        // 调用场景业务接口并保存结果供后续验证，预期 201（成功创建记录）。
        changedSource=Long.parseLong(data(call("create-change-source","POST",BASE,admin,Map.of("sourceCode","UPLOAD-CHANGE","sourceType","MANUAL","title","Synthetic change source"),201)).path("id").asText());
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("anonymous-upload",source,null,"anonymous",401);upload("faq-only-upload",source,faq,"faq",403);upload("wrong-role-upload",source,customer,"customer",403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("warm-operator-authority","GET",BASE,operator,null,200);
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        revoke();try {upload("warm-revoked-upload",source,operator,"revoked-before-read",403);}finally{restore();}
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String id:List.of("0","-1","9223372036854775808","18446744073709551615"))uploadPath("invalid-source-"+id,id,operator,"invalid","guide.txt","text/plain",400);
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("missing-source",999999999,operator,"missing",404);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        uploadPath("unsupported-file",Long.toString(source),operator,"unsupported","guide.exe","application/octet-stream",422);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        uploadPath("invalid-signature",Long.toString(source),operator,"not a PDF","guide.pdf","application/pdf",422);
        // 保存首次上传内容，供后续步骤读取、传递或核对本次业务结果。
        String firstText="Private synthetic knowledge upload for verified preview.";
        // 保存首次请求结果，供后续步骤读取、传递或核对本次业务结果。
        var first=upload("service-upload",source,service,firstText,202);accepted(first,firstText,"CUSTOMER_SERVICE",1);
        // 保存首次登记版本，供后续步骤读取、传递或核对本次业务结果。
        long firstVersion=Long.parseLong(data(first).path("versionId").asText());
        // 调用/admin/knowledge/versions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var preview=data(call("actual-private-file-preview","GET","/admin/knowledge/versions/"+firstVersion+"/chunks/preview",service,null,200));
        // 核对 JSON 中的业务明细 / 合成内容，确认实际业务数据符合本场景的期望值。
        assertThat(preview.path("items").get(0).path("content").asText()).contains(firstText);
        // 核对puts与预期一致，检查业务状态或持久化结果是否按约定变化。
        upload("duplicate-content-before-storage",source,operator,firstText,409);assertThat(puts.get()).isEqualTo(1);

        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("CREATE TRIGGER reject_knowledge_upload_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='KNOWLEDGE_VERSION_RECEIVED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic upload audit rejection'; END IF; END");
        // 核对registrations与预期一致，检查业务状态或持久化结果是否按约定变化。
        try {upload("audit-failure-rolls-back-all-registration",source,operator,"audit-rejected-content",503);assertThat(registrations()).isEqualTo(1);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.execute("DROP TRIGGER reject_knowledge_upload_audit");}
        // 临时切换故障注入模式并执行业务动作，结束后恢复正常模式。
        inMode("PUT_LOSS",()->upload("put-applied-acknowledgement-lost",source,operator,"put-ack-loss-content",503));
        // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
        inMode("REVOKE",()->upload("permission-revoked-after-put",source,operator,"post-put-revoke-content",403));restore();
        // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
        inMode("POST_WRITE_REVOKE",()->upload("permission-revoked-after-file-version-job-write",source,operator,"post-register-write-revoke-content",403));restore();
        // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
        inMode("POST_AUDIT_REVOKE",()->upload("permission-revoked-after-receipt-audit",source,operator,"post-register-audit-revoke-content",403));restore();
        // 核对registrations与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(registrations()).isEqualTo(1);assertThat(receiptAudits()).isEqualTo(1);
        // 临时切换故障注入模式并执行业务动作，结束后恢复正常模式。
        inMode("SOURCE_DISABLE",()->upload("source-disabled-after-put",source,operator,"post-put-disable-content",409));
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("disabled-source-preflight",source,operator,"disabled-preflight",409);
        // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("reenable-source","PATCH",BASE+"/"+source+"/status",service,Map.of("status","ENABLED","version",1),200);
        // 临时切换故障注入模式并执行业务动作，结束后恢复正常模式。
        inMode("SOURCE_CHANGE",()->upload("source-metadata-changed-after-put",changedSource,operator,"changed-source-content",409));

        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        concurrentPuts=new CountDownLatch(2);mode.set("CONCURRENT");var pool=Executors.newFixedThreadPool(2);
        // 保存并发重复上传的合成内容，供后续步骤读取、传递或核对本次业务结果。
        String concurrentText="Concurrent identical synthetic knowledge bytes.";
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 保存首个并发结果，供后续步骤读取、传递或核对本次业务结果。
            var a=pool.submit(()->upload("concurrent-upload-a",source,operator,concurrentText,202,409));
            // 保存请求构造器，供后续步骤读取、传递或核对本次业务结果。
            var b=pool.submit(()->upload("concurrent-upload-b",source,operator,concurrentText,202,409));
            // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
            var firstResponse=a.get(25,TimeUnit.SECONDS);var secondResponse=b.get(25,TimeUnit.SECONDS);
            // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
            assertThat(List.of(firstResponse.statusCode(),secondResponse.statusCode())).containsExactlyInAnyOrder(202,409);
            // 验证已接受动作返回的业务字段及落库结果。
            accepted(firstResponse.statusCode()==202?firstResponse:secondResponse,concurrentText,"PRODUCT_OPERATOR",2);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally {mode.set("NORMAL");pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        loseCommit.set(true);
        // 保存故障恢复后的结果，供后续步骤读取、传递或核对本次业务结果。
        var recovered=upload("actual-commit-acknowledgement-lost-recovered",source,operator,"committed-receipt-content",202);
        // 核对提交确认丢失次数与预期一致，检查业务状态或持久化结果是否按约定变化。
        accepted(recovered,"committed-receipt-content","PRODUCT_OPERATOR",3);assertThat(lostCommits.get()).isEqualTo(1);
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        loseCommit.set(true);failObservation.set(true);
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        try {upload("committed-but-observation-unavailable",source,operator,"unobservable-committed-content",503);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {failObservation.set(false);}
        // 核对提交确认丢失次数与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(lostCommits.get()).isEqualTo(2);assertThat(registrations()).isEqualTo(4);
        // 查询知识版本的实际数据，供接口结果或业务状态断言使用。
        long observed=jdbc.queryForObject("SELECT id FROM ai_knowledge_version WHERE source_id=? AND content_hash=UNHEX(SHA2(?,256))",Long.class,source,"unobservable-committed-content");
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertRegisteredObject(observed,"unobservable-committed-content");
        // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
        upload("retry-unknown-commit-deduplicates",source,operator,"unobservable-committed-content",409);
        // 临时切换故障注入模式并执行业务动作，结束后恢复正常模式。
        inMode("DELETE_FAILURE",()->upload("unregistered-object-cleanup-fails-retained",source,operator,"retained-failed-object-content",503));
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertRegisteredObject(firstVersion,firstText);
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE biz_type='KNOWLEDGE'",Integer.class)).isEqualTo(13);
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE biz_type='KNOWLEDGE' AND status='ACTIVE'",Integer.class)).isEqualTo(4);
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE biz_type='KNOWLEDGE' AND status='FAILED'",Integer.class)).isEqualTo(9);
        // 断言数据库事实：查询知识版本的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForList("SELECT version_no FROM ai_knowledge_version WHERE source_id=? ORDER BY version_no",Integer.class,source)).containsExactly(1,2,3,4);
        // 断言数据库事实：统计索引任务的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE job_type='KNOWLEDGE_INDEX'",Integer.class)).isEqualTo(4);
        // 核对回执Audits与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(receiptAudits()).isEqualTo(4);assertThat(objectCount()).isEqualTo(5);
        // 核对puts与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(puts.get()).isEqualTo(13);assertThat(deleteAttempts.get()).isEqualTo(9);assertThat(deletes.get()).isEqualTo(8);
        // 查询私有文件元数据的实际数据，供接口结果或业务状态断言使用。
        var failed=jdbc.queryForMap("SELECT f.object_key FROM sys_file_object f WHERE f.status='FAILED' AND f.sha256=UNHEX(SHA2(?,256))","retained-failed-object-content");
        // 核对测试对象存储客户端的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(minio.statObject(io.minio.StatObjectArgs.builder().bucket(BUCKET).object(failed.get("object_key").toString()).build()).size()).isGreaterThan(0);
        // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
        String path="/admin/platform/audit-logs?actionCode=KNOWLEDGE_VERSION_RECEIVED&targetType=AI_KNOWLEDGE_VERSION&limit=20";
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        var auditRows=data(call("administrator-receipt-audit-query","GET",path,admin,null,200));assertThat(auditRows.path("items").size()).isEqualTo(4);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        for(var row:auditRows.path("items"))assertThat(row.path("after").asText()).doesNotContain("objectKey",BUCKET,"originalName","Private synthetic");
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        call("service-audit-query-denied","GET",path,service,null,403);
        // 断言应用上下文为空，确认无匹配数据或不应暴露业务结果。
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();verify(jobs,never()).claimBatch(anyString(),anyInt(),any(),any());
        // 断言模型调用预算接口为零，确认失败或拒绝路径没有额外副作用。
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        // 断言数据库事实：统计知识分块的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk",Integer.class)).isZero();
        // 把registeredVersions、registered任务、回执审计记录行数写入校验报告，供统一验收核对。
        facts.putAll(Map.of("registeredVersions",4,"registeredJobs",4,"receiptAuditRows",4,"activeFiles",4,"failedFiles",9,
                "physicalObjects",5,"retainedFailedObjects",1,"storagePuts",13,"deletionAttempts",9,"completedDeletions",8));
        // 把post登记写入RevocationRolledBack写入校验报告，供统一验收核对。
        facts.put("postRegistrationWriteRevocationRolledBack",true);
        // 把post登记审计RevocationRolledBack写入校验报告，供统一验收核对。
        facts.put("postRegistrationAuditRevocationRolledBack",true);
        // 把lost提交Acknowledgements变更后Actual提交、confirmed提交Recovered202、unobservable提交Returned503ButPreserved写入校验报告，供统一验收核对。
        facts.put("lostCommitAcknowledgementsAfterActualCommit",2);facts.put("confirmedCommitRecovered202",1);facts.put("unobservableCommitReturned503ButPreserved",1);
        // 把concurrentAccepted、concurrentConflicts、模型预算尝试次数写入校验报告，供统一验收核对。
        facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);facts.put("modelBudgetAttempts",0);facts.put("persistedChunks",0);
        // 把fixtures写入校验报告，供统一验收核对。
        facts.put("fixtures",List.of("realJWT/MySQL/MinIO;explicitlygrantedCS upload,FAQ-only/wrongrole/currentrevocationdenied",
                "allstorageput/get/delete delegates assert no actualSQLtransaction",
                "transactionmanagercommit delegate finishes actual new registrationcommit before synthetic acknowledgementfailure",
                "matching receipt resolves202; unavailable receipt observation leaves ACTIVEfile/version/job/audit/object intact",
                "source status/metadata changes useactualHTTPwhileputdelegatereturns,not SQL businessfieldrewrite",
                "unregistereddeletefailure preserves FAILEDmetadata andoneobject for later authorizedrecovery;not an automaticcleanupsuccessclaim"));
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed=true;
        // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
        new OwnedKnowledgeUploadCleanupHttpScenario(this,faq,customer).run();
    }
    // 在上传、登记、审计和事务提交边界安装故障探针，验证不确定结果下的对象保留策略。
    void configureFaults(){
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            String action=mode.get();puts.incrementAndGet();
            // 在限定时间内等待目标同步信号，确保并发故障注入已到达约定边界。
            if(action.equals("CONCURRENT")){concurrentPuts.countDown();assertThat(concurrentPuts.await(10,TimeUnit.SECONDS)).isTrue();}
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();
            // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
            switch(action){
                // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                case "PUT_LOSS","DELETE_FAILURE" -> throw new IllegalStateException("synthetic applied put acknowledgement lost");
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                case "REVOKE" -> CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
                // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
                case "SOURCE_DISABLE" -> call("disable-source-during-storage","PATCH",BASE+"/"+source+"/status",service,Map.of("status","DISABLED","version",0),200);
                // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
                case "SOURCE_CHANGE" -> {var body=new LinkedHashMap<String,Object>();body.put("sourceType","MANUAL");body.put("title","Changed during upload");body.put("description",null);body.put("version",0);call("change-source-during-storage","PATCH",BASE+"/"+changedSource,operator,body,200);}
                // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
                default -> {}
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 调用场景业务接口并保存结果供后续验证。
        }).when(objects).put(anyString(),anyString(),any(),anyString());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            String key=inv.getArgument(1);deleteAttempts.incrementAndGet();
            // 断言数据库事实：读取私有文件元数据的实际状态，核对生命周期转换和失败回滚。
            assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE bucket=? AND object_key=?",String.class,BUCKET,key)).isEqualTo("FAILED");
            // 断言数据库事实：统计私有文件元数据、知识版本的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version v JOIN sys_file_object f ON f.id=v.file_id WHERE f.bucket=? AND f.object_key=?",Integer.class,BUCKET,key)).isZero();
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            if(mode.get().equals("DELETE_FAILURE"))throw new IllegalStateException("synthetic cleanup unavailable");
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();deletes.incrementAndGet();return result;
        // 调用场景业务接口并保存结果供后续验证。
        }).when(objects).delete(anyString(),anyString());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return inv.callRealMethod();}).when(objects).get(anyString(),anyString());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();
            // 调用场景业务接口并保存结果供后续验证。
            if(mode.get().equals("POST_WRITE_REVOKE")) {
                // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
                assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                // 保存索引任务标识，供后续步骤读取、传递或核对本次业务结果。
                long jobId=inv.getArgument(0);
                // 断言数据库事实：查询私有文件元数据、知识版本、索引任务的实际数据，供接口结果或业务状态断言使用。
                assertThat(jdbc.queryForObject("SELECT f.status FROM ops_index_job j JOIN ai_knowledge_version v ON v.id=j.knowledge_version_id JOIN sys_file_object f ON f.id=v.file_id WHERE j.id=?",String.class,jobId)).isEqualTo("ACTIVE");
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(indexWrites).insert(anyLong(),anyString(),any(),anyLong(),anyLong());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
            if(!mode.get().equals("POST_AUDIT_REVOKE")){inv.callRealMethod();return null;}
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            // 保存审计数量，供后续步骤读取、传递或核对本次业务结果。
            int audits=receiptAudits();
            // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
            inv.callRealMethod();
            // 核对回执Audits与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(receiptAudits()).isEqualTo(audits+1);
            // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
            CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            // 结束无返回值探针，不额外提供业务结果。
            return null;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(versionWrites).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 保存状态，供后续步骤读取、传递或核对本次业务结果。
            org.springframework.transaction.TransactionStatus status=inv.getArgument(0);
            // 保存场景名称，供后续步骤读取、传递或核对本次业务结果。
            String name=org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionName();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            boolean lose=status.isNewTransaction()&&name!=null&&name.endsWith("KnowledgeUploadRegistrationService.register")&&loseCommit.compareAndSet(true,false);
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            if(lose){assertThat(status.isCompleted()).isTrue();lostCommits.incrementAndGet();throw new org.springframework.transaction.TransactionSystemException("synthetic commit acknowledgement lost");}
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(transactions).commit(any(org.springframework.transaction.TransactionStatus.class));
        // 保存登记服务探针目标，供后续步骤读取、传递或核对本次业务结果。
        KnowledgeUploadRegistrationService registrationTarget=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(registration);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {if(failObservation.get())throw new org.springframework.dao.DataAccessResourceFailureException("synthetic receipt unavailable");return inv.callRealMethod();}).when(registrationTarget).committed(any());
    }
    // 验证已接受动作返回的业务字段及落库结果。
    void accepted(HttpResponse<String> response,String content,String role,int version)throws Exception {
        // 解析 JSON 并保存响应根节点，供后续读取业务字段或构造断言。
        var root=JSON.readTree(response.body());var value=root.path("data");long id=Long.parseLong(value.path("versionId").asText());
        // 核对 JSON 中的状态 / 知识版本序号，确认实际业务数据符合本场景的期望值。
        assertThat(value.path("status").asText()).isEqualTo("PENDING");assertThat(value.path("versionNo").asInt()).isEqualTo(version);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertRegisteredObject(id,content);
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var row=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.fileId')) AS file_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.jobId')) AS job_id FROM sys_audit_log WHERE action_code='KNOWLEDGE_VERSION_RECEIVED' AND target_id=?",Long.toString(id));
        // 核对 JSON 中的链路标识，确认实际业务数据符合本场景的期望值。
        assertThat(row.get("actor_role_code")).isEqualTo(role);assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());
        // 核对 JSON 中的文件标识 / 索引任务标识，确认实际业务数据符合本场景的期望值。
        assertThat(row.get("file_id")).isEqualTo(value.path("fileId").asText());assertThat(row.get("job_id")).isEqualTo(value.path("jobId").asText());
    }
    // 从数据库找到已登记的文件对象并读取实际字节，确认内容完整且未被清理。
    void assertRegisteredObject(long version,String content)throws Exception {
        // 查询私有文件元数据、知识版本的实际数据，供接口结果或业务状态断言使用。
        var file=jdbc.queryForMap("SELECT f.status,f.object_key FROM sys_file_object f JOIN ai_knowledge_version v ON v.file_id=f.id WHERE v.id=?",version);
        // 核对文件元数据与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(file.get("status")).isEqualTo("ACTIVE");
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var stream=minio.getObject(io.minio.GetObjectArgs.builder().bucket(BUCKET).object(file.get("object_key").toString()).build())){assertThat(stream.readAllBytes()).isEqualTo(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    }
    // 统计测试存储桶中的对象，核对已登记对象保留和孤儿清理结果。
    public int objectCount()throws Exception {int n=0;for(var value:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){value.get();n++;}return n;}
    // 统计知识版本登记记录，核对对象上传后的数据库提交结果。
    public int registrations(){return jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version",Integer.class);}
    // 统计知识版本接收审计，验证文件登记和审计提交的一致性。
    public int receiptAudits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_VERSION_RECEIVED'",Integer.class);}
    // 临时切换故障注入模式并执行业务动作，结束后恢复正常模式。
    void inMode(String action,ThrowingAction work)throws Exception {mode.set(action);try{work.run();}finally{mode.set("NORMAL");}}
    // 声明测试辅助契约，复用宿主的依赖、参与者身份与数据库观测能力。
    interface ThrowingAction{void run()throws Exception;}

    // 提供宿主测试的 JSON 编解码器，供共享场景复用。
    public ObjectMapper mapper(){return JSON;}
    // 提供本场景的合成存储桶名称，供对象读写和计数。
    public String bucket(){return BUCKET;}
    // 提供测试对象存储的占位访问标识。
    public String access(){return ACCESS;}
    // 提供测试对象存储的占位密钥。
    public String secret(){return SECRET;}
    // 提供合成测试账号的固定密码。
    public String password(){return PASSWORD;}
    // 提供登记边界的故障注入标识。
    public String registrationGate(){return "target/gates/knowledge-upload-registration-http.json";}
    // 提供清理边界的故障注入标识。
    public String cleanupGate(){return "target/gates/knowledge-upload-cleanup-http.json";}
    // 提供宿主的数据库访问器，供共享场景核对数据库事实。
    public JdbcTemplate jdbc(){return jdbc;}
    // 提供宿主的 HTTP 客户端，供共享场景发送真实接口请求。
    public HttpClient http(){return http;}
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    public URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 提供连接测试 MinIO 的客户端，供对象存在性和内容检查。
    public MinioClient minio(){return minio;}
    // 提供模型预算状态端口，供场景验证本链路未消耗模型预算。
    public ModelCallBudgetStatusPort budget(){return budget;}
    // 提供可推进的测试时钟，无需实际等待即可验证清理期限。
    public KnowledgeUploadTestClock cleanupClock(){return cleanupClock;}
    // 提供知识上传清理仓储，供共享场景验证清理状态。
    public com.example.smartmall.file.infrastructure.JdbcKnowledgeUploadCleanupRepository cleanups(){return cleanups;}
    // 提供私有对象存储适配器，供上传与读取测试使用。
    public com.example.smartmall.file.infrastructure.storage.MinioObjectStorage objects(){return objects;}
    // 提供私有对象存在性检查能力，供不确定上传结果对账。
    public com.example.smartmall.file.infrastructure.storage.MinioPrivateObjectPresence presence(){return presence;}
    // 提供宿主事务管理器，供共享场景控制真实提交与回滚。
    public org.springframework.transaction.PlatformTransactionManager transactions(){return transactions;}
    // 提供运营用户的测试身份，供知识管理请求使用。
    public String operator(){return operator;}
    // 提供管理员测试身份，供管理端请求使用。
    public String admin(){return admin;}
    // 提供客服测试身份，供授权差异检查使用。
    public String service(){return service;}
    // 返回当前场景的知识源标识，将上传版本绑定到同一知识源。
    public long source(){return source;}
    // 提供运营用户数据库主键，供权限撤销和审计断言使用。
    public long operatorUserId(){return 993002L;}
    // 提供宿主应用的随机 HTTP 端口。
    public int port(){return port;}
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    public void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    public void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed(){
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash=encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        for(var row:Map.of(993001L,"upload_admin",993002L,"upload_operator",993003L,"upload_faq",993004L,"upload_service",993005L,"upload_customer").entrySet())jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic upload','ACTIVE')",row.getKey(),row.getValue(),hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(var row:Map.of(993001L,"PLATFORM_ADMIN",993002L,"PRODUCT_OPERATOR",993003L,"CUSTOMER_SERVICE",993004L,"CUSTOMER_SERVICE",993005L,"CUSTOMER").entrySet())jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (993010,'KNOWLEDGE_UPLOAD_FIXTURE','Synthetic grant','ACTIVE')");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (993004,993010),(993005,993010)");
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 993010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。 参数依次提供登录账号。
    String login(String account)throws Exception{return data(call("login","POST","/auth/login",null,Map.of("account",account,"password",PASSWORD),200)).path("accessToken").asText();}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
    HttpResponse<String> upload(String name,long id,String token,String content,int... expected)throws Exception{return uploadPath(name,Long.toString(id),token,content,"guide.txt","text/plain",expected);}
    // 构造上传路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    HttpResponse<String> uploadPath(String name,String id,String token,String content,String filename,String type,int... expected)throws Exception {
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        String boundary="SyntheticUpload"+UUID.randomUUID().toString().replace("-","");
        // 保存请求或响应体，供后续步骤读取、传递或核对本次业务结果。
        String body="--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+type+"\r\n\r\n"+content+"\r\n--"+boundary+"--\r\n";
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(uri(BASE+"/"+id+"/versions")).timeout(Duration.ofSeconds(25)).header("Origin","http://localhost:5173").header("Content-Type","multipart/form-data; boundary="+boundary);
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)request.header("Authorization","Bearer "+token);
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return record(name,http.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString()),expected);
    }
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        // 提供测试来源，经过跨域或访客写入检查；声明 JSON 请求体格式。
        if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        // 复用统一请求入口返回本次业务结果，使身份、请求体和预期状态保持一致。
        return record(name,http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString()),expected);
    }
    // 将请求或工作进程观测值追加到报告，供最终校验追溯。
    HttpResponse<String> record(String name,HttpResponse<String> response,int... expected){
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(response.statusCode()<300&&!name.equals("login")&&!name.contains("audit-query"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain(PASSWORD,ACCESS,SECRET,BUCKET,"objectKey","jdbc:","SIGNAL SQLSTATE","synthetic commit acknowledgement","synthetic upload audit rejection");return response;
    }
    // 声明需要执行的业务验证场景。
    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods=false)
    // 本集成测试验证上传、审计、提交确认丢失及撤权等结果均不会误删已经成功登记的知识对象。
    static class TestClocks {
        // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
        @org.springframework.context.annotation.Bean @org.springframework.context.annotation.Primary
        // 为测试上下文提供可推进时钟，精确控制知识上传清理到期条件。
        KnowledgeUploadTestClock uploadCleanupTestClock(){return new KnowledgeUploadTestClock();}
    }
    // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
    @AfterEach void save()throws Exception {
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        var path=Path.of(registrationGate());Files.createDirectories(path.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual multipart JWT/MySQL/MinIO upload, atomic file/version/job/audit, commit acknowledgement loss after actual SQL commit and no SQL transaction over storage",
                "limitations","Synthetic TXT/privatebucket and fault delegates; workersoff,registration only; one failed cleanup object retained at this phase boundary; subsequent explicit recovery is recorded separately; no OS/network late-request or multi-instance/quality/UI acceptance."));
    }
}
