// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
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
        // 固定 smart-mall.infrastructure.minio.read-timeout 的测试值为 5s；固定 smart-mall.infrastructure.minio.write-timeout 的测试值为 5s。
        "smart-mall.infrastructure.minio.read-timeout=5s", "smart-mall.infrastructure.minio.write-timeout=5s",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 指定本地测试上游或空地址；配置合成上游标识或空值；关闭ES 健康检查；关闭Redis 仓储扫描。
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证媒体激活失败后的对象补偿的集成行为。
class ProductMediaCompensationHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-compensation";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("product_media_compensation_it").withUsername("test").withPassword("synthetic-test")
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

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(150)
    // 模拟真实文件激活失败，验证只补偿本次新增对象，重试创建新的活跃文件。
    void realActivationFailureDeletesOnlyItsNewObjectAndRetryCreatesANewActiveFile() throws Exception {
        // 建立当前场景专用存储桶。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (946001,'media_compensation',?,'Synthetic compensation','ACTIVE')",passwords.encode(PASSWORD));
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 946001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        jdbc.execute("CREATE TABLE test_media_activation_control (id INT PRIMARY KEY,fail_active BOOLEAN NOT NULL)");
        // 向test_media_activation_control 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO test_media_activation_control VALUES (1,false)");
        // 触发器只安装在新建的测试数据库，通过开关控制故障而不反复删除触发器。
        // This trigger belongs only to the fresh test database; toggled rather than dropped.
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("""
                CREATE TRIGGER test_media_activation_denial BEFORE UPDATE ON sys_file_object
                FOR EACH ROW BEGIN
                  IF NEW.created_by=946001 AND NEW.biz_type='PRODUCT_MEDIA'
                    AND NEW.original_name='activation-failure.png' AND NEW.status='ACTIVE'
                    AND (SELECT fail_active FROM test_media_activation_control WHERE id=1)=true THEN
                    DO SLEEP(4);
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation denial';
                  END IF;
                END
                """);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
        String token=login();byte[] png=png();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 场景 baseline-upload：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
            var baseline=send("baseline-upload",token,"baseline.png",png,201).path("data");
            // 计算当前配置项对应的接口路径。
            // 读取文件实际元数据，核对对象键、格式、摘要、状态与软删除标记。
            long baselineId=baseline.path("fileId").asLong();var baselineRow=row(baselineId);
            // 实际读回远程字节，核对文件完整性。
            // 核对数据库状态和实际存储对象数量。
            readBack("baseline-object-before-fault",baselineRow,png);assertCounts(1,0,1);
            // 更新test_media_activation_control 表的 fail_active=true，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE test_media_activation_control SET fail_active=true WHERE id=1");
            // 组装或发送含实际文件字节的 multipart 上传请求。
            var pending=http.sendAsync(upload(token,"activation-failure.png",png),HttpResponse.BodyHandlers.ofString());
            // 等待文件元数据处于上传中且远程对象已写入，定位激活失败前的窗口。
            Map<String,Object> pendingRow=awaitStoredUploadingObject(png);
            // 断言 failedId不等于 baselineId。
            // 保存 failedId 业务标识，供后续测试步骤使用。
            long failedId=((Number)pendingRow.get("id")).longValue();assertThat(failedId).isNotEqualTo(baselineId);
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            var failure=verify("activation-failure-compensated",pending.get(20,java.util.concurrent.TimeUnit.SECONDS),500);
            // 断言 预期故障中的 code等于 "ERR-017"。
            assertThat(failure.path("code").asText()).isEqualTo("ERR-017");
            // 断言 failure.toString()不泄露或不包含 "synthetic activation denial","test_media_activation_control","SIGNAL","SQLException"。
            assertThat(failure.toString()).doesNotContain("synthetic activation denial","test_media_activation_control","SIGNAL","SQLException");
            // 断言 状态 字段值等于 "FAILED"。
            // 读取文件实际元数据，核对对象键、格式、摘要、状态与软删除标记。
            // 断言 deleted_at 字段值为空。
            var failedRow=row(failedId);assertThat(failedRow.get("status")).isEqualTo("FAILED");assertThat(failedRow.get("deleted_at")).isNull();
            // 断言 object_key 字段值等于 pendingRow.get("object_key")。
            assertThat((String)failedRow.get("object_key")).isEqualTo(pendingRow.get("object_key"));
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try {
                // 读取远程对象元信息。
                minio.statObject(io.minio.StatObjectArgs.builder().bucket((String)failedRow.get("bucket")).object((String)failedRow.get("object_key")).build());
                // 实际对象状态仍未达到补偿预期，明确让用例失败。
                Assertions.fail("New failed upload object still exists after compensation");
            // 断言 missing.errorResponse().code()等于 "NoSuchKey"。
            } catch(io.minio.errors.ErrorResponseException missing){assertThat(missing.errorResponse().code()).isEqualTo("NoSuchKey");}
            // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
            observations.add(Map.of("case","new-object-absent-after-compensation","scope","direct MinIO HEAD, not application HTTP","storageErrorCode","NoSuchKey"));
            // 实际读回远程字节，核对文件完整性。
            // 核对数据库状态和实际存储对象数量。
            readBack("baseline-object-preserved-after-fault",row(baselineId),png);assertCounts(1,1,1);
            // 更新test_media_activation_control 表的 fail_active=false，构造当前测试需要的状态或故障条件。
            jdbc.update("UPDATE test_media_activation_control SET fail_active=false WHERE id=1");
            // 场景 retry-after-fixture-disabled：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
            var recovered=send("retry-after-fixture-disabled",token,"activation-failure.png",png,201).path("data");
            // 选取newId作为断言对象，后续检查其值、状态或可见性。
            // 计算当前配置项对应的接口路径。
            long newId=recovered.path("fileId").asLong();assertThat(newId).isNotIn(baselineId,failedId);
            // 断言 object_key 字段值不等于 failedRow.get("object_key")。
            // 读取文件实际元数据，核对对象键、格式、摘要、状态与软删除标记。
            var newRow=row(newId);assertThat(newRow.get("object_key")).isNotEqualTo(failedRow.get("object_key"));
            // 断言 状态 字段值等于 "FAILED"。
            // 实际读回远程字节，核对文件完整性。
            // 核对数据库状态和实际存储对象数量。
            assertThat(row(failedId).get("status")).isEqualTo("FAILED");readBack("recovered-new-object",newRow,png);assertCounts(2,1,2);
            // 断言 商品记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product",Integer.class)).isZero();
            // 断言 聊天消息记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
            // 断言 索引任务记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isZero();
            // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
            observations.add(Map.of("case","final-persistence","scope","internal SQL/recursive list, not HTTP","activeFiles",2,"failedFiles",1,"storedObjects",2,"uploadingFiles",0,"products",0,"messages",0,"indexJobs",0));
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 创建本次验收证据的父目录，供结果写出。
            // 确定当前场景的验收证据或合成资源文件路径。
            Path output=Path.of(System.getProperty("smartmall.gate.product-media-compensation-output","target/gates/product-media-compensation.json"));Files.createDirectories(output.toAbsolutePath().getParent());
            // 将请求与业务事实以可读 JSON 归档到测试输出目录。
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"scope","Real login/HTTP/MySQL/Redis/MinIO; SQL trigger activation failure, stored bytes observed during bounded delay then production compensation DELETE; no mock/spy","limitations","Successful compensation only, not delete failure/retry, orphan reconciliation, process death, commit ambiguity, capacity, provider, frontend or global acceptance","gate","NOT_EVALUATED"));
        }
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
            var rows=jdbc.queryForList("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE created_by=946001 AND original_name='activation-failure.png' AND status='UPLOADING'");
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
    // 同时核对元数据状态和远程对象数量，检查失败请求的实际副作用。
    // 参数 active：当前活跃索引代际；failed：本场景传入的 int 类型参数；objects：实际对象存储记录集合。
    void assertCounts(int active,int failed,int objects)throws Exception {
        // 断言 文件对象元数据记录数等于 active。
        // 断言 文件对象元数据记录数等于 failed。
        // 断言 文件对象元数据记录数等于 active+failed。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(active);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(failed);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(active+failed);
        // 断言 object.get().isDir()等于 objects。
        // 保存 实际记录数量，供后续测试步骤使用。
        // 逐个处理 minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){…，验证每条记录或等待每个并发结果。
        // 累计本次成功的并发尝试数量，供唯一准入断言使用。
        // 断言 实际记录数量等于 objects。
        int count=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){assertThat(object.get().isDir()).isFalse();count++;}assertThat(count).isEqualTo(objects);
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
