package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AuditExportWorkerService，从应用服务边界验证实际业务流程。
import com.example.smartmall.admin.application.AuditExportWorkerService;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入测试辅助能力，构造合成数据或固定协议载荷。
import com.example.smartmall.test.TestAccessTokens;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 引入 *，为本场景提供所需的运行或测试能力。
import io.minio.*;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 指定异步等待和缓存过期时间的单位。
import java.util.concurrent.TimeUnit;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 ApplicationContext，为本场景提供所需的运行或测试能力。
import org.springframework.context.ApplicationContext;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 等待容器提供可用接口后再启动测试。
import org.testcontainers.containers.wait.strategy.Wait;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real application HTTP, RBAC, MySQL, Redis and MinIO; production worker is invoked explicitly. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.initial-delay-ms=3600000",
        "smart-mall.admin.audit-export.cleanup-initial-delay-ms=3600000",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.infrastructure.minio.enabled=true", "smart-mall.infrastructure.minio.connect-timeout=1s",
        "smart-mall.infrastructure.minio.read-timeout=1s", "smart-mall.infrastructure.minio.write-timeout=1s",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证审计分页脱敏、独立审批导出、一次下载、过期清理和对象存储故障恢复。
class AuditExportHttpIT {
    // 定义测试存储桶场景常量，为后续业务输入与断言提供稳定基准。
    private static final String BUCKET = "audit-http-it", ACCESS = "synthetic-access", SECRET = "synthetic-secret-key";
    // 定义管理员A场景常量，为后续业务输入与断言提供稳定基准。
    private static final long ADMIN_A=921001, ADMIN_B=921002, READER=921003, CUSTOMER=921004;
    // 固定本场景的业务接口路径，保证成功和拒绝请求命中同一操作。
    private static final String BASE = "/api/v1/admin/platform/audit-logs";
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("smart_mall_audit_export_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 启动隔离的对象存储容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> MINIO = new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withEnv("MINIO_ROOT_USER", ACCESS).withEnv("MINIO_ROOT_PASSWORD", SECRET)
            .withCommand("server", "/data").withExposedPorts(9000).waitingFor(Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);r.add("spring.datasource.username", MYSQL::getUsername);r.add("spring.datasource.password", MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host", REDIS::getHost);r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));r.add("spring.data.redis.password", () -> "");
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.endpoint", () -> "http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.access-key", () -> ACCESS);r.add("smart-mall.infrastructure.minio.secret-key", () -> SECRET);r.add("smart-mall.infrastructure.minio.bucket", () -> BUCKET);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ApplicationContext context;
    // 注入 worker 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AuditExportWorkerService worker;
    // 注入 auditRepository 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.admin.domain.AuditLogRepository auditRepository;
    // 注入 storage 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.file.application.FileObjectStorageService storage;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();
    // 保存本场景参与者或关联标识，供后续跨步骤调用复用。
    String adminA,adminB,reader,customer;

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(90)
    // 验证审计分页脱敏、独立审批导出、一次下载、过期清理和对象存储故障恢复。
    void queriesRedactedPagesAndExportsWithApprovalDownloadExpiryAndStorageFailure() throws Exception {
        // 保存测试对象存储客户端，供后续步骤读取、传递或核对本次业务结果。
        MinioClient minio=MinioClient.builder().endpoint("http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000)).credentials(ACCESS,SECRET).build();
        // 在隔离对象存储中创建测试存储桶，供后续上传、下载与清理使用。
        minio.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        json("anonymous-denied","GET","?actionCode=TEST_AUDIT",null,null,401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        json("customer-denied","GET","?actionCode=TEST_AUDIT",customer,null,403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var page=json("reader-page-one","GET","?actionCode=TEST_AUDIT&limit=2",reader,null,200);
        // 核对 JSON 中的业务明细 / hasMore，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("items").size()).isEqualTo(2);assertThat(page.path("hasMore").asBoolean()).isTrue();
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("items").get(0).hasNonNull("actorUserId")).isFalse();
        // 核对 JSON 中的业务明细 / actor用户标识，确认实际业务数据符合本场景的期望值。
        assertThat(page.path("items").get(1).path("actorUserId").asText()).isEqualTo(Long.toString(ADMIN_A));
        // 核对分页结果的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(page.toString()).doesNotContain("13800138000","synthetic-sensitive");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var next=json("reader-page-two","GET","?actionCode=TEST_AUDIT&limit=2&cursor="+page.path("nextCursor").asText(),reader,null,200);
        // 核对 JSON 中的业务明细 / hasMore，确认实际业务数据符合本场景的期望值。
        assertThat(next.path("items").size()).isEqualTo(1);assertThat(next.path("hasMore").asBoolean()).isFalse();
        // 核对 JSON 中的业务明细 / 业务标识，确认实际业务数据符合本场景的期望值。
        assertThat(next.path("items").get(0).path("id").asText()).isEqualTo("921100");
        // 调用场景业务接口并保存结果供后续验证。
        String id=request();
        // 调用应被拒绝的业务路径，检查权限或状态约束。
        json("self-approval-denied","PATCH","/export-requests/"+id+"/decision",adminA,Map.of("approve",true,"reason","Synthetic review"),422);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        json("reader-approval-denied","PATCH","/export-requests/"+id+"/decision",reader,Map.of("approve",true,"reason","Synthetic review"),403);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 409（状态或版本冲突）。
        json("pending-download-denied","GET","/export-requests/"+id+"/download",adminA,null,409);
        // 驱动真实任务执行器处理已领取工作，随后核对持久化状态与副作用。
        approve(id);worker.poll();
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(id)).isEqualTo("SUCCEEDED");
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(json("export-status","GET","/export-requests/"+id,adminA,null,200).path("status").asText()).isEqualTo("SUCCEEDED");
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        json("reader-download-denied","GET","/export-requests/"+id+"/download",reader,null,403);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var first=http.sendAsync(request("GET","/export-requests/"+id+"/download",adminA,null),HttpResponse.BodyHandlers.ofString());
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var second=http.sendAsync(request("GET","/export-requests/"+id+"/download",adminB,null),HttpResponse.BodyHandlers.ofString());
        // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
        var one=first.get(15,TimeUnit.SECONDS);var two=second.get(15,TimeUnit.SECONDS);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent-download","statuses",List.of(one.statusCode(),two.statusCode())));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);
        // 保存csv，供后续步骤读取、传递或核对本次业务结果。
        var csv=one.statusCode()==200?one:two;
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        assertThat(csv.headers().firstValue("Cache-Control")).contains("no-store");
        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        assertThat(csv.headers().firstValue("Content-Type").orElse("")).startsWith("text/csv");
        // 核对csv的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(csv.body()).contains("id,trace_id", "\"'=2+2\"").doesNotContain("13800138000","synthetic-sensitive");
        // 核对csv与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(csv.body().lines().count()).isEqualTo(4);
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 409（状态或版本冲突）。
        json("download-replay-denied","GET","/export-requests/"+id+"/download",adminA,null,409);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(count("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='AUDIT_EXPORT_DOWNLOADED' AND target_id=?",id)).isEqualTo(1);
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        String expiring=request();approve(expiring);worker.poll();assertThat(jobStatus(expiring)).isEqualTo("SUCCEEDED");
        // 查询运维维护任务的实际数据，供接口结果或业务状态断言使用。
        long file=jdbc.queryForObject("SELECT result_file_id FROM ops_maintenance_job WHERE id=?",Long.class,expiring);
        // 查询私有文件元数据的实际数据，供接口结果或业务状态断言使用。
        String object=jdbc.queryForObject("SELECT object_key FROM sys_file_object WHERE id=?",String.class,file);
        // 直接改变运维维护任务的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ops_maintenance_job SET result_expires_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=?",expiring);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 409（状态或版本冲突）。
        json("expired-download-denied","GET","/export-requests/"+expiring+"/download",adminA,null,409);
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        worker.cleanupExpired();assertThat(jobStatus(expiring)).isEqualTo("EXPIRED");
        // 断言数据库事实：查询私有文件元数据的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM sys_file_object WHERE id=?",Boolean.class,file)).isTrue();
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        try {minio.statObject(StatObjectArgs.builder().bucket(BUCKET).object(object).build());throw new AssertionError("Expired object still exists");}
        // 检查对象存储返回的缺失错误，确认目标对象已按预期清理。
        catch(io.minio.errors.ErrorResponseException missing){assertThat(missing.errorResponse().code()).isEqualTo("NoSuchKey");}
        // 调用场景业务接口并保存结果供后续验证。
        String failed=request();approve(failed);
        // 保存测试容器控制客户端，供后续步骤读取、传递或核对本次业务结果。
        var docker= DockerClientFactory.instance().client();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        try {worker.poll();assertThat(jobStatus(failed)).isEqualTo("FAILED");}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        // 保存恢复轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);boolean ready=false;
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        while(System.nanoTime()<until){try{ready=minio.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build());if(ready)break;}catch(Exception unavailable){}Thread.sleep(100);}
        // 核对ready的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(ready).isTrue();
        // 断言数据库事实：查询运维维护任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT result_file_id IS NULL AND error_message='EXPORT_GENERATION_FAILED' FROM ops_maintenance_job WHERE id=?",Boolean.class,failed)).isTrue();
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='ACTIVE' AND deleted_at IS NULL","audit-export/"+failed+".csv")).isZero();
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='FAILED'","audit-export/"+failed+".csv")).isEqualTo(1);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 409（状态或版本冲突）。
        json("failed-download-denied","GET","/export-requests/"+failed+"/download",adminA,null,409);
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        String recovered=request();approve(recovered);worker.poll();assertThat(jobStatus(recovered)).isEqualTo("SUCCEEDED");
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(failed)).isEqualTo("FAILED");
        // 保存失败Object，供后续步骤读取、传递或核对本次业务结果。
        String failedObject="audit-export/"+failed+".csv";
        // Model a leftover object explicitly; a timed-out PUT may have reached storage before failing.
        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
        byte[] orphan="synthetic leftover CSV".getBytes(StandardCharsets.UTF_8);
        // 直接写入合成对象作为孤儿或过期产物夹具，供真实恢复与清理逻辑处理。
        minio.putObject(PutObjectArgs.builder().bucket(BUCKET).object(failedObject)
                .stream(new java.io.ByteArrayInputStream(orphan),orphan.length,-1).contentType("text/csv").build());
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 驱动真实清理逻辑处理失败或过期产物，随后核对元数据状态与对象保留结果。
            worker.cleanupFailedArtifacts();
            // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='FAILED' AND deleted_at IS NULL",failedObject)).isEqualTo(1);
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        } finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        // 驱动真实清理逻辑处理失败或过期产物，随后核对元数据状态与对象保留结果。
        worker.cleanupFailedArtifacts();
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='DELETED' AND deleted_at IS NOT NULL",failedObject)).isEqualTo(1);
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertObjectMissing(minio,failedObject);
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(failed)).isEqualTo("FAILED");
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(recovered)).isEqualTo("SUCCEEDED");
        // 调用场景业务接口并保存结果供后续验证。
        String stale=request();approve(stale);
        // 保存claimed，供后续步骤读取、传递或核对本次业务结果。
        var claimed=auditRepository.claimApprovedExport("synthetic-crashed-worker");
        // 核对claimed与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(claimed.id()).isEqualTo(Long.parseLong(stale));
        // 保存staleFile，供后续步骤读取、传递或核对本次业务结果。
        long staleFile=storage.nextId();String staleKey="audit-export/"+stale+".csv";
        // 保存artifact，供后续步骤读取、传递或核对本次业务结果。
        Path artifact=Files.createTempFile("audit-stale-it-",".csv");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 把本测试使用的夹具或观测数据写入任务指定文件。
            Files.write(artifact,orphan);
            // 登记合成上传中文件元数据，构造未完成或孤儿对象供清理边界检查。
            storage.createUploading(staleFile,staleKey,"synthetic-stale.csv","text/csv",orphan.length,
                    java.security.MessageDigest.getInstance("SHA-256").digest(orphan),"EXPORT",ADMIN_A);
            // 调用场景业务接口并保存结果供后续验证。
            storage.put(staleKey,artifact,"text/csv");storage.activate(staleFile);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {Files.deleteIfExists(artifact);}
        // 驱动真实清理逻辑处理失败或过期产物，随后核对元数据状态与对象保留结果。
        worker.cleanupFailedArtifacts();
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(stale)).isEqualTo("RUNNING");
        // 断言数据库事实：读取私有文件元数据的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,staleFile)).isEqualTo("ACTIVE");
        // 直接改变运维维护任务的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ops_maintenance_job SET started_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 30 MINUTE) WHERE id=?",stale);
        // 驱动真实清理逻辑处理失败或过期产物，随后核对元数据状态与对象保留结果。
        worker.cleanupFailedArtifacts();
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(stale)).isEqualTo("FAILED");
        // 断言数据库事实：查询运维维护任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT error_message FROM ops_maintenance_job WHERE id=?",String.class,stale)).isEqualTo("EXPORT_WORKER_TIMEOUT");
        // 断言数据库事实：读取私有文件元数据的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,staleFile)).isEqualTo("DELETED");
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertObjectMissing(minio,staleKey);
        // 核对审计记录仓储的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(auditRepository.completeExport(Long.parseLong(stale),staleFile,java.time.LocalDateTime.now().plusHours(1))).isFalse();
        // 重复调用已接受请求，验证幂等结果或事件重放，预期 409（状态或版本冲突）。
        json("timed-out-approval-replay-denied","PATCH","/export-requests/"+stale+"/decision",adminB,Map.of("approve",true,"reason","Synthetic retry"),409);
        // 核对索引任务标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(jobStatus(recovered)).isEqualTo("SUCCEEDED");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String mismatch:List.of("bucket","creator","biz-type")){
            // 调用场景业务接口并保存结果供后续验证。
            String guarded=request();
            // 直接改变运维维护任务的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE ops_maintenance_job SET status='FAILED' WHERE id=?",guarded);
            // 保存guardFile，供后续步骤读取、传递或核对本次业务结果。
            long guardFile=storage.nextId();String guardKey="audit-export/"+guarded+".csv";
            // Intentionally inconsistent metadata fixtures prove the janitor cannot broaden its scope.
            // 插入私有文件元数据夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("""
                    INSERT INTO sys_file_object
                      (id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by)
                    VALUES (?,?,?,'synthetic-guard.csv','text/csv',1,UNHEX(SHA2('synthetic',256)),?,'ACTIVE',?)
                    """,guardFile,mismatch.equals("bucket")?"another-test-bucket":BUCKET,guardKey,
                    mismatch.equals("biz-type")?"PRODUCT_MEDIA":"EXPORT",mismatch.equals("creator")?ADMIN_B:ADMIN_A);
            // 核对审计记录仓储的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(auditRepository.findFailedExportArtifacts(BUCKET,50)).noneMatch(value->value.fileId()==guardFile);
            // 核对审计记录仓储的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(auditRepository.markFailedExportArtifactDeleted(Long.parseLong(guarded),guardFile,BUCKET)).isFalse();
            // 驱动真实清理逻辑处理失败或过期产物，随后核对元数据状态与对象保留结果。
            worker.cleanupFailedArtifacts();
            // 断言数据库事实：读取私有文件元数据的实际状态，核对生命周期转换和失败回滚。
            assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,guardFile)).isEqualTo("ACTIVE");
        }
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path out=Path.of("target/gates/audit-export-http.json");Files.createDirectories(out.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("scope","Actual application HTTP/JWT/RBAC/MySQL/Redis/MinIO; production worker invoked explicitly, synthetic audit content only","observations",observations,
                "facts",Map.of("singleDownloadWinners",1,"downloadAudits",1,"exportedRows",3,"expiredObjectDeleted",true,"storageFailureJob","FAILED","recoveredNewJob","SUCCEEDED",
                        "failedArtifactReclaimed",true,"staleWorkerCannotPublish",true,"liveExportPreserved",true)));
    }
    // 查询对象存储并确认对象已不存在，验证过期或失败产物被清理。
    private void assertObjectMissing(MinioClient minio,String key)throws Exception{
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        try{minio.statObject(StatObjectArgs.builder().bucket(BUCKET).object(key).build());throw new AssertionError("Object still exists");}
        // 检查对象存储返回的缺失错误，确认目标对象已按预期清理。
        catch(io.minio.errors.ErrorResponseException missing){assertThat(missing.errorResponse().code()).isEqualTo("NoSuchKey");}
    }
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    private String request() throws Exception{return json("export-request","POST","/export-requests?actionCode=TEST_AUDIT",adminA,Map.of("reason","Synthetic audit integration verification","confirmationText","EXPORT AUDIT LOGS"),202).path("requestId").asText();}
    // 由独立管理员批准导出请求，验证申请人与审批人职责分离。
    private void approve(String id)throws Exception{json("independent-approval","PATCH","/export-requests/"+id+"/decision",adminB,Map.of("approve",true,"reason","Synthetic approval"),200);}
    // 读取索引或维护任务的当前状态，核对重试、成功与失败路径。
    private String jobStatus(String id){return jdbc.queryForObject("SELECT status FROM ops_maintenance_job WHERE id=?",String.class,id);}
    // 查询记录数量的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    private int count(String sql,Object arg){return jdbc.queryForObject(sql,Integer.class,arg);}
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    private HttpRequest request(String method,String path,String token,Object body)throws Exception{
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+BASE+path)).timeout(Duration.ofSeconds(15));if(token!=null)b.header("Authorization",token);
        // 声明 JSON 请求体格式。
        if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    // 发送业务请求并解析 JSON 结果，让场景直接读取响应中的业务数据。
    private JsonNode json(String name,String method,String path,String bearer,Object body,int status)throws Exception{
        // Shared helper returns a Bearer header value; keep raw token out of the evidence.
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var r=http.send(request(method,path,bearer,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(status);return JSON.readTree(r.body()).path("data");}
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    private void fixtures(){
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_role (id,role_code,role_name,status) VALUES (921010,'AUDIT_READER_IT','Synthetic read-only','ACTIVE')");
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT INTO sys_role_permission (role_id,permission_id) SELECT 921010,id FROM sys_permission WHERE permission_code='audit:read'");
        // 逐个准备参与者或角色关联，覆盖不同授权范围。
        for(long user:new long[]{ADMIN_A,ADMIN_B,READER,CUSTOMER}){
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user (id,username,password_hash,nickname,status) VALUES (?,?,'unused','Synthetic','ACTIVE')",user,"audit_http_"+user);
            // 保存数据库角色，供后续步骤读取、传递或核对本次业务结果。
            String role=user==READER?"AUDIT_READER_IT":user==CUSTOMER?"CUSTOMER":"PLATFORM_ADMIN";
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role (user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",user,role);
        }
        // 生成不携带角色声明的测试 JWT，迫使应用从当前数据库读取角色与权限。
        adminA=TestAccessTokens.bearerWithoutRoleClaims(context,ADMIN_A);adminB=TestAccessTokens.bearerWithoutRoleClaims(context,ADMIN_B);
        // 生成不携带角色声明的测试 JWT，迫使应用从当前数据库读取角色与权限。
        reader=TestAccessTokens.bearerWithoutRoleClaims(context,READER);customer=TestAccessTokens.bearerWithoutRoleClaims(context,CUSTOMER);
        // 插入合成审计记录，覆盖查询、脱敏、审批或导出场景。
        for(int i=0;i<3;i++)jdbc.update("""
                INSERT INTO sys_audit_log (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json,created_at)
                VALUES (?,'01J00000000000000000000000',?,'PLATFORM_ADMIN','TEST_AUDIT','USER',?,'SUCCESS',
                  JSON_OBJECT('phone','13800138000','nested',JSON_OBJECT('accessToken','synthetic-sensitive')),JSON_OBJECT('note','safe'),'2026-10-01 00:00:00.000')
                """,921100+i,i==2?null:Long.valueOf(ADMIN_A),i==0?"=2+2":"synthetic-"+i);
    }
}
