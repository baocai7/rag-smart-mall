// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.doAnswer;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 接口与签名地址构造工具。
import java.net.URI;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 认证与权限支持。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 真实 Bean 的故障注入支持。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.*;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制等待数据库连接的时间；限制测试日志级别；固定连接池大小，便于精确构造数据库连接耗尽。
        "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        // 固定连接池大小，便于精确构造数据库连接耗尽；关闭RAG 恢复任务。
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        // 关闭知识索引工作线程；关闭商品增量工作线程。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        // 关闭订单超时任务；关闭审计导出任务。
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        // 启用对象存储集成；固定 smart-mall.infrastructure.minio.connect-timeout 的测试值为 400ms。
        "smart-mall.infrastructure.minio.enabled=true", "smart-mall.infrastructure.minio.connect-timeout=400ms",
        // 固定 smart-mall.infrastructure.minio.read-timeout 的测试值为 500ms；固定 smart-mall.infrastructure.minio.write-timeout 的测试值为 500ms。
        "smart-mall.infrastructure.minio.read-timeout=500ms", "smart-mall.infrastructure.minio.write-timeout=500ms",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 指定本地测试上游或空地址；配置合成上游标识或空值；关闭ES 健康检查；关闭Redis 仓储扫描。
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证失败媒体的归属校验与恢复的集成行为。
class OwnedFailedMediaRecoveryHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-owned-recovery";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("owned_failed_media_http_it").withUsername("test").withPassword("synthetic-test")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    // 声明真实 MinIO 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            // 只使用本地已有镜像；设置容器启动参数；将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数。
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            // 等待容器实际服务健康或端口就绪后再运行用例。
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 使用容器合成数据库口令；使用 Redis 容器实际宿主地址。
        // 使用容器合成数据库口令。
        // 使用 Redis 容器实际宿主地址。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 固定 smart-mall.infrastructure.minio.endpoint 的测试值。
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 为测试对象存储提供合成认证值；固定 smart-mall.infrastructure.minio.bucket 的测试值。
        // 为测试对象存储提供合成认证值。
        // 固定 smart-mall.infrastructure.minio.bucket 的测试值。
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        // 使用测试专用 JWT 私钥进行签名。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder passwords;
    // 从测试上下文注入MinIO 对象存储客户端。
    @Autowired io.minio.MinioClient minio;


    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> observations=new ArrayList<>();

    // 从测试上下文注入读取当前数据库角色权限的查询端口。
    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    // 从测试上下文注入并发任务线程池。
    @Autowired com.zaxxer.hikari.HikariDataSource pool;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean com.example.smartmall.file.infrastructure.JdbcFailedProductMediaRepository media;
    // 创建原子故障开关。
    final java.util.concurrent.atomic.AtomicBoolean revokeAfterWrite=new java.util.concurrent.atomic.AtomicBoolean();
    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(180)
    // 验证真实失败媒体恢复同时受当前权限、上传人归属和显式确认约束。
    void currentPermissionOwnerAndExplicitConfirmationFenceTheActualRecoveryHttp() throws Exception {
        // 建立当前场景专用存储桶。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 保存 用于角色对照的合成用户集合、当前主体的角色集合，供后续测试步骤使用。
        // 保存 用于角色对照的合成用户集合，供后续测试步骤使用。
        // 保存 当前主体的角色集合，供后续测试步骤使用。
        String[] users={"media_compensation","media_other","media_customer"};String[] roles={"PRODUCT_OPERATOR","PRODUCT_OPERATOR","CUSTOMER"};
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        for(int i=0;i<3;i++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic owned recovery','ACTIVE')",948001+i,users[i],passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",948001+i,roles[i]);}
        // 向test_media_activation_control 表写入合成前置记录，固定后续接口与事务断言的起点。
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        jdbc.execute("CREATE TABLE test_media_activation_control (id INT PRIMARY KEY,fail_active BOOLEAN NOT NULL,fail_deleted BOOLEAN NOT NULL)");jdbc.update("INSERT INTO test_media_activation_control VALUES (1,true,false)");
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("""
                CREATE TRIGGER test_media_activation_denial BEFORE UPDATE ON sys_file_object FOR EACH ROW BEGIN
                  IF NEW.created_by=948001 AND NEW.original_name='activation-failure.png' THEN
                    IF NEW.status='ACTIVE' AND (SELECT fail_active FROM test_media_activation_control WHERE id=1)=true THEN
                      DO SLEEP(4); SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation denial';
                    END IF;
                    IF NEW.status='DELETED' AND (SELECT fail_deleted FROM test_media_activation_control WHERE id=1)=true THEN
                      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic recovery metadata denial';
                    END IF;
                  END IF;
                END
                """);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
        String owner=login(),other=loginAccount("media_other"),customer=loginAccount("media_customer");byte[] png=png();
        // 保存 测试容器的 Docker 控制客户端、当前是否已暂停测试依赖的标记，供后续测试步骤使用。
        // 保存 测试容器的 Docker 控制客户端，供后续测试步骤使用。
        // 保存 当前是否已暂停测试依赖的标记，供后续测试步骤使用。
        var docker=org.testcontainers.DockerClientFactory.instance().client();boolean paused=false;
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result=inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if(revokeAfterWrite.compareAndSet(true,false)){
                // 读取权限定义的实际数据库事实，作为接口返回值之外的核对依据。
                long permission=jdbc.queryForObject("SELECT id FROM sys_permission WHERE permission_code='catalog:manage'",Long.class);
                // 更新权限定义的 permission_code='synthetic-catalog-hidden'，构造当前测试需要的状态或故障条件。
                java.util.concurrent.CompletableFuture.runAsync(()->jdbc.update("UPDATE sys_permission SET permission_code='synthetic-catalog-hidden' WHERE id=?",permission)).get(5,java.util.concurrent.TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(media).markDeleted(any());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 场景 baseline-upload：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
            long active=send("baseline-upload",owner,"baseline.png",png,201).path("data").path("fileId").asLong();
            // 组装或发送含实际文件字节的 multipart 上传请求。
            // 等待文件元数据处于上传中且远程对象已写入，定位激活失败前的窗口。
            // 保存 当前测试记录标识，供后续测试步骤使用。
            // 保存 存储键或测试幂等键，供后续测试步骤使用。
            var pending=http.sendAsync(upload(owner,"activation-failure.png",png),HttpResponse.BodyHandlers.ofString());var orphan=awaitStoredUploadingObject(png);long id=((Number)orphan.get("id")).longValue();String key=(String)orphan.get("object_key");
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            // 绑定本次调用的参数：docker.pauseContainerCmd(MINIO.getContainerId()).exec(；所属方、记录范围和预期值由当前场景明确给定。
            // 更新当前是否已暂停测试依赖的标记，供当前场景后续步骤读取。
            docker.pauseContainerCmd(MINIO.getContainerId()).exec();paused=true;verify("actual-orphan-generation",pending.get(20,java.util.concurrent.TimeUnit.SECONDS),500);
            // 场景 anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
            // 场景 customer：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
            request("anonymous",id,null,"{\"confirmed\":true}","",401);request("customer",id,customer,"{\"confirmed\":true}","",403);
            // 场景 other-operator-hidden：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
            // 场景 unknown-id：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
            request("other-operator-hidden",id,other,"{\"confirmed\":true}","",404);request("unknown-id",1,owner,"{\"confirmed\":true}","",404);
            // 场景 caller-scope-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            request("caller-scope-query",id,owner,"{\"confirmed\":true}","?creatorId=948001",400);
            // 场景 false-confirmation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            // 场景 string-confirmation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            request("false-confirmation",id,owner,"{\"confirmed\":false}","",400);request("string-confirmation",id,owner,"{\"confirmed\":\"true\"}","",400);
            // 场景 extra-storage-field：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            // 场景 duplicate-confirmation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            request("extra-storage-field",id,owner,"{\"confirmed\":true,\"objectKey\":\"x\"}","",400);request("duplicate-confirmation",id,owner,"{\"confirmed\":true,\"confirmed\":true}","",400);
            // 场景 invalid-id：核对非法路径、查询或请求体的输入边界，预期 400（参数或格式校验失败）。
            // 场景 active-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            // 场景 recent-failed-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            request("invalid-id",0,owner,"{\"confirmed\":true}","",400);request("active-protected",active,owner,"{\"confirmed\":true}","",409);request("recent-failed-protected",id,owner,"{\"confirmed\":true}","",409);
            // 更新文件对象元数据的 created_at=UTC_TIMESTAMP(3)-INTERVAL 6 MINUTE，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE sys_file_object SET created_at=UTC_TIMESTAMP(3)-INTERVAL 6 MINUTE WHERE id=?",id);
            // 断言 状态 字段值等于 "FAILED"。
            // 场景 storage-paused：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
            request("storage-paused",id,owner,"{\"confirmed\":true}","",503);assertThat(row(id).get("status")).isEqualTo("FAILED");
            // 实际读回远程字节，核对文件完整性。
            // 绑定本次调用的参数：docker.unpauseContainerCmd(MINIO.getContainerId()).exec(；所属方、记录范围和预期值由当前场景明确给定。
            // 更新当前是否已暂停测试依赖的标记，供当前场景后续步骤读取。
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();paused=false;readBack("orphan-before-recovery",row(id),png);
            // 读取权限定义的实际数据库事实，作为接口返回值之外的核对依据。
            long permission=jdbc.queryForObject("SELECT id FROM sys_permission WHERE permission_code='catalog:manage'",Long.class);
            // 更新权限定义的 permission_code='synthetic-catalog-hidden'，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE sys_permission SET permission_code='synthetic-catalog-hidden' WHERE id=?",permission);
            // 进入需要故障恢复或异常断言保护的测试步骤。
            // 断言 rbac.findActiveAuthorization(948001).orElseThrow().permissions()包含 "catalog:manage"。
            // 场景 same-jwt-fresh-permission-denial：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
            // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
            try {assertThat(rbac.findActiveAuthorization(948001).orElseThrow().permissions()).contains("catalog:manage");request("same-jwt-fresh-permission-denial",id,owner,"{\"confirmed\":true}","",403);}finally{jdbc.update("UPDATE sys_permission SET permission_code='catalog:manage' WHERE id=?",permission);}
            // 设置原子状态或故障模式。
            revokeAfterWrite.set(true);
            // 断言 状态 字段值等于 "FAILED"。
            // 场景 permission-revoked-after-owned-failed-recovery-write：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            try {request("permission-revoked-after-owned-failed-recovery-write",id,owner,"{\"confirmed\":true}","",403);assertThat(row(id).get("status")).isEqualTo("FAILED");}
            // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
            finally {jdbc.update("UPDATE sys_permission SET permission_code='catalog:manage' WHERE permission_code='synthetic-catalog-hidden'");}
            // 在独立数据库连接范围内执行操作，结束时自动释放连接。
            try(var a=pool.getConnection();var b=pool.getConnection()){request("warm-jwt-db-unavailable",id,owner,"{\"confirmed\":true}","",503);}
            // 断言 状态 字段值等于 "FAILED"。
            // 更新test_media_activation_control 表的 fail_deleted=true，构造当前测试需要的状态或故障条件。
            // 场景 metadata-failure-after-delete：发送该步骤的真实业务请求并保留响应供后续核对，预期 HTTP 500。
            // 核对指定远程对象已不存在。
            jdbc.update("UPDATE test_media_activation_control SET fail_deleted=true WHERE id=1");request("metadata-failure-after-delete",id,owner,"{\"confirmed\":true}","",500);assertThat(row(id).get("status")).isEqualTo("FAILED");missing(key);
            // 断言 done.fieldNames()恰好包含 "fileId","recoveryState"。
            // 更新test_media_activation_control 表的 fail_deleted=false，构造当前测试需要的状态或故障条件。
            // 场景 recovery-retry：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            // 断言 done中的 文件标识等于 Long.toString(id)。
            // 断言 done中的 recoveryState等于 "DELETED"。
            jdbc.update("UPDATE test_media_activation_control SET fail_deleted=false WHERE id=1");var done=request("recovery-retry",id,owner,"{\"confirmed\":true}","",200).path("data");assertThat(done.fieldNames()).toIterable().containsExactlyInAnyOrder("fileId","recoveryState");assertThat(done.path("fileId").asText()).isEqualTo(Long.toString(id));assertThat(done.path("recoveryState").asText()).isEqualTo("DELETED");
            // 断言 request("recovery-idempotent",id,owner,"{\"confirmed\":true}","",200)中的 recoveryState等于 "ALREADY_MARKED_DELETED"。
            // 实际读回远程字节，核对文件完整性。
            // 核对数据库状态和实际存储对象数量。
            assertThat(request("recovery-idempotent",id,owner,"{\"confirmed\":true}","",200).path("data").path("recoveryState").asText()).isEqualTo("ALREADY_MARKED_DELETED");readBack("active-object-preserved",row(active),png);assertCounts(1,0,1,1);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 按 (paused) 条件决定是否处理当前请求或退出等待。
            // 确定当前场景的验收证据或合成资源文件路径。
            // 创建本次验收证据的父目录，供结果写出。
            // 将请求与业务事实以可读 JSON 归档到测试输出目录。
            if(paused)docker.unpauseContainerCmd(MINIO.getContainerId()).exec();Path output=Path.of("target/gates/owned-failed-media-recovery-http.json");Files.createDirectories(output.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"gate","NOT_EVALUATED","scope","Actual signed login/current RBAC/owner-only recovery HTTP, isolated storage+SQL faults; raw permission mutation is synthetic fixture, no production permission management claim"));
        }
    }
    // 提交当前显式确认或操作请求，并返回任务结果。
    // 参数 name：验收步骤名称；id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；query：查询筛选参数；expected：预期 HTTP 状态码。
    JsonNode request(String name,long id,String token,String body,String query,int expected)throws Exception {
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/"+id+"/recovery"+query)).timeout(Duration.ofSeconds(20)).header("Content-Type","application/json");if(token!=null)builder.header("Authorization","Bearer "+token);
        // 要求成功响应带 no-store，避免浏览器缓存权限相关业务数据。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        // 仅对成功或受理响应继续核对缓存策略和业务内容。
        // 返回verify(name,response,expected)，供场景后续操作或断言复用。
        var response=http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());if(expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return verify(name,response,expected);
    }
    // 登录指定合成账户并提取访问令牌。
    // 参数 account：合成登录账号。
    String loginAccount(String account)throws Exception {
        // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();return verify("login-"+account,http.send(request,HttpResponse.BodyHandlers.ofString()),200).path("data").path("accessToken").asText();
    }
    // 断言远程对象不存在，核对补偿或清理结果。
    // 参数 key：幂等键、存储对象键或缓存键。
    void missing(String key)throws Exception {
        // 实际对象状态仍未达到补偿预期，明确让用例失败。
        // 读取远程对象元信息。
        try {minio.statObject(io.minio.StatObjectArgs.builder().bucket(BUCKET).object(key).build());Assertions.fail("Deleted orphan still exists");}
        // 断言 e.errorResponse().code()等于 "NoSuchKey"。
        catch(io.minio.errors.ErrorResponseException e){assertThat(e.errorResponse().code()).isEqualTo("NoSuchKey");}
    }
    // 同时核对元数据状态和远程对象数量，检查失败请求的实际副作用。
    // 参数 active：当前活跃索引代际；failed：本场景传入的 int 类型参数；deleted：是否构造软删除记录；objects：实际对象存储记录集合。
    void assertCounts(int active,int failed,int deleted,int objects)throws Exception {
        // 断言 文件对象元数据记录数等于 active。
        // 断言 文件对象元数据记录数等于 failed。
        // 断言 文件对象元数据记录数等于 deleted。
        // 断言 文件对象元数据记录数等于 active+failed+deleted。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(active);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(failed);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='DELETED'",Integer.class)).isEqualTo(deleted);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(active+failed+deleted);
        // 断言 实际记录数量等于 objects。
        // 保存 实际记录数量，供后续测试步骤使用。
        // 逐个处理 minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){…，验证每条记录或等待每个并发结果。
        // 累计本次成功的并发尝试数量，供唯一准入断言使用。
        int count=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){object.get();count++;}assertThat(count).isEqualTo(objects);
    }
    // 读取文件实际元数据，核对对象键、格式、摘要、状态与软删除标记。
    // 参数 id：当前操作的业务主键。
    Map<String,Object> row(long id){return jdbc.queryForMap("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE id=?",id);}
    // 等待文件元数据处于上传中且远程对象已写入，定位激活失败前的窗口。
    // 参数 expected：预期业务值或 HTTP 状态。
    Map<String,Object> awaitStoredUploadingObject(byte[] expected)throws Exception {
        // 使用单调时钟计算轮询期限，避免系统时间变化影响超时。
        long deadline=System.nanoTime()+Duration.ofSeconds(8).toNanos();
        // 在截止时间或既定条件内轮询当前结果，达到预期后退出，避免测试无限等待。
        while(System.nanoTime()<deadline) {
            // 读取文件对象元数据的实际数据库事实，作为接口返回值之外的核对依据。
            var rows=jdbc.queryForList("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE created_by=948001 AND original_name='activation-failure.png' AND status='UPLOADING'");
            // 当 !rows.isEmpty() 成立时进入该场景分支。
            if(!rows.isEmpty()) {
                // 保存 当前状态，供后续测试步骤使用。
                var current=rows.getFirst();
                // 进入需要故障恢复或异常断言保护的测试步骤。
                // 实际读回远程字节，核对文件完整性。
                // 返回当前状态，供场景后续操作或断言复用。
                try {readBack("new-object-observed-before-activation-denial",current,expected);return current;}
                // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
                catch(io.minio.errors.ErrorResponseException missing){if(!"NoSuchKey".equals(missing.errorResponse().code()))throw missing;}
            }
            // 短暂让出执行时间，避免状态轮询持续占用 CPU。
            Thread.sleep(25);
        }
        // 当前测试前置条件或等待结果不成立，直接报告断言失败。
        throw new AssertionError("Did not observe committed UPLOADING metadata and its real new object during activation delay");
    }
    // 通过真实内容访问读回对象字节，检查上传内容未被改写。
    // 参数 name：验收步骤名称；row：数据库结果记录；expected：预期业务值或 HTTP 状态。
    void readBack(String name,Map<String,Object> row,byte[] expected)throws Exception {
        // 断言 content_type 字段值等于 "image/png"。
        // 断言 size_bytes 字段值等于 expected.length。
        // 断言 sha256 字段值等于 hash(expected)。
        assertThat(row.get("content_type")).isEqualTo("image/png");assertThat(((Number)row.get("size_bytes")).longValue()).isEqualTo(expected.length);assertThat(java.util.HexFormat.of().formatHex((byte[])row.get("sha256"))).isEqualTo(hash(expected));
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try(var response=minio.getObject(io.minio.GetObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build())) {
            // 断言 本次操作取得的实际结果等于 expected。
            // 保存 本次操作取得的实际结果，供后续测试步骤使用。
            byte[] actual=response.readAllBytes();assertThat(actual).isEqualTo(expected);
            // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
            observations.add(Map.of("case",name,"scope","direct synthetic MinIO GET, not application HTTP","status",200,"metadataStatus",row.get("status"),"sizeBytes",actual.length,"sha256",hash(actual)));
        }
    }
    // 组装或发送含实际文件字节的 multipart 上传请求。
    // 参数 token：当前身份的 Bearer 令牌，空值表示匿名；filename：上传文件名；bytes：合成文件或响应的原始字节。
    HttpRequest upload(String token,String filename,byte[] bytes)throws Exception {
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        // 保存 multipart 字段分隔标记，供后续测试步骤使用。
        // 创建内存字节缓冲区以构造 multipart 内容。
        // 将当前商品事实写入索引代际。
        String boundary="SyntheticCompensationBoundary";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: image/png\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // 返回指向本次随机端口 /api/v1 资源的完整请求地址。
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
    }
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；filename：上传文件名；bytes：合成文件或响应的原始字节；expected：预期 HTTP 状态码。
    JsonNode send(String name,String token,String filename,byte[] bytes,int expected)throws Exception {return verify(name,http.send(upload(token,filename,bytes),HttpResponse.BodyHandlers.ofString()),expected);}
    // 核对 HTTP 状态与响应内容，并返回业务 JSON。
    // 参数 name：验收步骤名称；response：实际 HTTP 响应；expected：预期 HTTP 状态码。
    JsonNode verify(String name,HttpResponse<String> response,int expected)throws Exception {
        // 断言 HTTP 响应状态码等于 expected。
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        var json=JSON.readTree(response.body());observations.add(Map.of("case",name,"status",response.statusCode(),"errorCode",json.path("code").asText()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        // 返回json，供场景后续操作或断言复用。
        assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","java.io.");return json;
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    String login()throws Exception {
        // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","media_compensation","password",PASSWORD)))).build();
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        return verify("login",http.send(request,HttpResponse.BodyHandlers.ofString()),200).path("data").path("accessToken").asText();
    }
    // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
    // 创建可编码为真实格式的合成图像。
    // 绑定本次调用的参数：image.setRGB(0,0,0x336699；所属方、记录范围和预期值由当前场景明确给定。
    // 创建内存字节缓冲区以构造 multipart 内容。
    // 断言 javax.imageio.ImageIO.write(image,"png",out)为真。
    // 返回out.toByteArray()，供场景后续操作或断言复用。
    byte[] png()throws Exception {var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);image.setRGB(0,0,0x336699);var out=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",out)).isTrue();return out.toByteArray();}
    // 计算内容摘要，用于文件完整性或去重断言。
    // 参数 bytes：合成文件或响应的原始字节。
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
}
