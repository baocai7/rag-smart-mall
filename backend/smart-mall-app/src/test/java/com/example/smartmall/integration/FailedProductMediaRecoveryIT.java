package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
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
        "smart-mall.infrastructure.minio.enabled=true", "smart-mall.infrastructure.minio.connect-timeout=400ms",
        "smart-mall.infrastructure.minio.read-timeout=500ms", "smart-mall.infrastructure.minio.write-timeout=500ms",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证失败商品媒体的孤儿恢复拒绝不安全范围，并正确应对对象存储与元数据故障。
class FailedProductMediaRecoveryIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 定义访问场景常量，为后续业务输入与断言提供稳定基准。
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-recovery";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("failed_media_recovery_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    // 启动隔离的对象存储容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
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
    // 注入 minio 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired io.minio.MinioClient minio;


    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();

    // 注入 recovery 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.file.application.FailedProductMediaRecoveryService recovery;
    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证失败商品媒体的孤儿恢复拒绝不安全范围，并正确应对对象存储与元数据故障。
    void actualOrphanRecoveryRejectsUnsafeScopesAndSurvivesStorageAndMetadataFailures() throws Exception {
        // 在隔离对象存储中创建测试存储桶，供后续上传、下载与清理使用。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (947001,'media_compensation',?,'Synthetic recovery','ACTIVE')",passwords.encode(PASSWORD));
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 947001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 建立测试故障控制表，通过开关控制后续 SQL 失败时机。
        jdbc.execute("CREATE TABLE test_media_activation_control (id INT PRIMARY KEY,fail_active BOOLEAN NOT NULL,fail_deleted BOOLEAN NOT NULL)");
        // 插入test_media_activation_control夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO test_media_activation_control VALUES (1,false,false)");
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("""
                CREATE TRIGGER test_media_activation_denial BEFORE UPDATE ON sys_file_object
                FOR EACH ROW BEGIN
                  IF NEW.created_by=947001 AND NEW.biz_type='PRODUCT_MEDIA' AND NEW.original_name='activation-failure.png' THEN
                    IF NEW.status='ACTIVE' AND (SELECT fail_active FROM test_media_activation_control WHERE id=1)=true THEN
                      DO SLEEP(4);
                      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation denial';
                    END IF;
                    IF NEW.status='DELETED' AND (SELECT fail_deleted FROM test_media_activation_control WHERE id=1)=true THEN
                      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic recovery metadata denial';
                    END IF;
                  END IF;
                END
                """);
        // 通过真实登录取得指定参与者身份，后续持续复用该令牌检验授权变化。
        String token=login();byte[] png=png();
        // 保存测试容器控制客户端，供后续步骤读取、传递或核对本次业务结果。
        var docker=org.testcontainers.DockerClientFactory.instance().client();boolean paused=false;
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 201（成功创建记录）。
            var baseline=send("baseline-upload",token,"baseline.png",png,201).path("data");long baselineId=baseline.path("fileId").asLong();
            // 直接改变test_media_activation_control的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE test_media_activation_control SET fail_active=true WHERE id=1");
            // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
            var pending=http.sendAsync(upload(token,"activation-failure.png",png),HttpResponse.BodyHandlers.ofString());
            // 调用场景业务接口并保存结果供后续验证。
            var orphan=awaitStoredUploadingObject(png);long id=((Number)orphan.get("id")).longValue();String key=(String)orphan.get("object_key");
            // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
            docker.pauseContainerCmd(MINIO.getContainerId()).exec();paused=true;
            // 核对 JSON 中的编码，确认实际业务数据符合本场景的期望值。
            assertThat(verify("activation-and-compensation-storage-failure",pending.get(20,java.util.concurrent.TimeUnit.SECONDS),500).path("code").asText()).isEqualTo("ERR-017");
            // 核对数据库记录与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(row(id).get("status")).isEqualTo("FAILED");
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("quiet-period-refused",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            // Synthetic eligibility timestamp; this is not a five-minute wall-clock/late-write test.
            // 直接改变私有文件元数据的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_file_object SET created_at=UTC_TIMESTAMP(3)-INTERVAL 6 MINUTE WHERE id=?",id);
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("paused-storage-recovery-fails-closed",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.DEPENDENCY_UNAVAILABLE);
            // 核对数据库记录与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(row(id).get("status")).isEqualTo("FAILED");assertThat(row(id).get("deleted_at")).isNull();
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();paused=false;
            // 从对象存储读回文件字节，确认恢复后的对象内容与预期完整一致。
            readBack("orphan-remains-after-storage-delete-failure",row(id),png);
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("creator-mismatch",()->recovery.recover(id,947002,key),com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND);
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("object-key-mismatch",()->recovery.recover(id,947001,key.replace(".png",".pdf")),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            // 调用场景业务接口并保存结果供后续验证。
            expect("active-file-protected",()->recovery.recover(baselineId,947001,(String)row(baselineId).get("object_key")),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            // 直接改变私有文件元数据的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_file_object SET biz_type='KNOWLEDGE' WHERE id=?",id);
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("other-business-protected",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND);
            // 直接改变私有文件元数据的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_file_object SET biz_type='PRODUCT_MEDIA',bucket='synthetic-other-bucket' WHERE id=?",id);
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("other-bucket-protected",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND);
            // 直接改变私有文件元数据的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_file_object SET bucket=? WHERE id=?",BUCKET,id);
            // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_user SET avatar_file_id=? WHERE id=947001",id);
            // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
            expect("existing-business-reference-protected",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_user SET avatar_file_id=NULL WHERE id=947001");
            // 从对象存储读回文件字节，确认恢复后的对象内容与预期完整一致。
            readBack("orphan-preserved-by-all-eligibility-guards",row(id),png);
            // 直接改变test_media_activation_control的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE test_media_activation_control SET fail_deleted=true WHERE id=1");
            // 断言该操作被拒绝或失败并抛出 DataAccessException，验证异常路径不会按成功处理。
            org.assertj.core.api.Assertions.assertThatThrownBy(()->recovery.recover(id,947001,key)).isInstanceOf(org.springframework.dao.DataAccessException.class);
            // 核对数据库记录与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(row(id).get("status")).isEqualTo("FAILED");assertThat(row(id).get("deleted_at")).isNull();missing(key);
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            observations.add(Map.of("case","metadata-write-failure-after-real-delete","scope","internal recovery application call","metadataStatus","FAILED","objectMissing",true));
            // 直接改变test_media_activation_control的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE test_media_activation_control SET fail_deleted=false WHERE id=1");
            // 核对恢复与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(recovery.recover(id,947001,key)).isEqualTo(com.example.smartmall.file.application.FailedProductMediaRecoveryService.Result.DELETED);
            // 核对数据库记录与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(row(id).get("status")).isEqualTo("DELETED");assertThat(row(id).get("deleted_at")).isNotNull();
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            observations.add(Map.of("case","retry-deletes-already-absent-object-and-marks-deleted","scope","internal recovery application call","result","DELETED"));
            // 核对恢复与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(recovery.recover(id,947001,key)).isEqualTo(com.example.smartmall.file.application.FailedProductMediaRecoveryService.Result.ALREADY_MARKED_DELETED);
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            observations.add(Map.of("case","idempotent-metadata-result","scope","internal recovery application call","result","ALREADY_MARKED_DELETED"));
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            readBack("active-baseline-object-preserved",row(baselineId),png);assertCounts(1,0,1,1);
            // 断言数据库事实：统计商品、聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product",Integer.class)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            observations.add(Map.of("case","final-persistence","scope","internal SQL/list","activeFiles",1,"failedFiles",0,"deletedFiles",1,"storedObjects",1));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复被暂停的测试容器，随后验证依赖恢复和业务可重试性。
            if(paused)docker.unpauseContainerCmd(MINIO.getContainerId()).exec();
            // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
            Path output=Path.of("target/gates/failed-media-recovery.json");Files.createDirectories(output.toAbsolutePath().getParent());
            // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"gate","NOT_EVALUATED","scope","Actual HTTP generates orphan, internal recovery application+real SQL/MinIO faults; synthetic age eligibility","limitations","No recovery HTTP/RBAC/job/scanner, no multi-process or arbitrary late PUT cleanup guarantee; successful GETs are not total storage probes"));
        }
    }
    // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
    void expect(String name,Runnable action,com.example.smartmall.shared.error.ErrorCode expected){
        // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(action::run).isInstanceOf(com.example.smartmall.shared.error.ApiException.class).satisfies(e->{var error=(com.example.smartmall.shared.error.ApiException)e;assertThat(error.errorCode()).isEqualTo(expected);observations.add(Map.of("case",name,"scope","internal recovery application call","errorCode",error.errorCode().code()));});
    }
    // 验证对象已不存在或资源不可见，核对失败清理与范围拒绝结果。
    void missing(String key)throws Exception {
        try {minio.statObject(io.minio.StatObjectArgs.builder().bucket(BUCKET).object(key).build());Assertions.fail("Deleted orphan still exists");}
        // 检查对象存储返回的缺失错误，确认目标对象已按预期清理。
        catch(io.minio.errors.ErrorResponseException e){assertThat(e.errorResponse().code()).isEqualTo("NoSuchKey");}
    }
    // 核对计数，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertCounts(int active,int failed,int deleted,int objects)throws Exception {
        // 断言数据库事实：统计私有文件元数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(active);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(failed);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='DELETED'",Integer.class)).isEqualTo(deleted);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(active+failed+deleted);
        // 核对记录数量与预期一致，检查业务状态或持久化结果是否按约定变化。
        int count=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){object.get();count++;}assertThat(count).isEqualTo(objects);
    }
    // 读取文件对象元数据，核对清理范围、状态与归属。
    Map<String,Object> row(long id){return jdbc.queryForMap("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE id=?",id);}
    // 在限定时间内等待StoredUploadingObject，避免异步场景无限阻塞。
    Map<String,Object> awaitStoredUploadingObject(byte[] expected)throws Exception {
        // 保存轮询截止时间，供后续步骤读取、传递或核对本次业务结果。
        long deadline=System.nanoTime()+Duration.ofSeconds(8).toNanos();
        // 在截止时间内重复检查异步结果或依赖恢复，超时后由断言明确失败。
        while(System.nanoTime()<deadline) {
            // 查询私有文件元数据的实际数据，供接口结果或业务状态断言使用。
            var rows=jdbc.queryForList("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE created_by=947001 AND original_name='activation-failure.png' AND status='UPLOADING'");
            // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
            if(!rows.isEmpty()) {
                // 保存当前业务状态，供后续步骤读取、传递或核对本次业务结果。
                var current=rows.getFirst();
                // 从对象存储读回文件字节，确认恢复后的对象内容与预期完整一致。
                try {readBack("new-object-observed-before-activation-denial",current,expected);return current;}
                // 检查对象存储返回的缺失错误，确认目标对象已按预期清理。
                catch(io.minio.errors.ErrorResponseException missing){if(!"NoSuchKey".equals(missing.errorResponse().code()))throw missing;}
            }
            // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
            Thread.sleep(25);
        }
        // 将未达到预期的场景结果标记为测试失败，保留原因供定位。
        throw new AssertionError("Did not observe committed UPLOADING metadata and its real new object during activation delay");
    }
    // 从对象存储读回文件字节，确认恢复后的对象内容与预期完整一致。
    void readBack(String name,Map<String,Object> row,byte[] expected)throws Exception {
        // 核对数据库记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(row.get("content_type")).isEqualTo("image/png");assertThat(((Number)row.get("size_bytes")).longValue()).isEqualTo(expected.length);assertThat(java.util.HexFormat.of().formatHex((byte[])row.get("sha256"))).isEqualTo(hash(expected));
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var response=minio.getObject(io.minio.GetObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build())) {
            // 核对actual与预期一致，检查业务状态或持久化结果是否按约定变化。
            byte[] actual=response.readAllBytes();assertThat(actual).isEqualTo(expected);
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            observations.add(Map.of("case",name,"scope","direct synthetic MinIO GET, not application HTTP","status",200,"metadataStatus",row.get("status"),"sizeBytes",actual.length,"sha256",hash(actual)));
        }
    }
    // 构造 multipart 上传请求，经过真实文件登记和索引任务创建路径，并核对期望响应。
    HttpRequest upload(String token,String filename,byte[] bytes)throws Exception {
        // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
        String boundary="SyntheticCompensationBoundary";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: image/png\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // 拼接应用随机端口、API 前缀和相对路径，返回可直接请求的 URI。
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
    }
    // 发送测试请求并保留响应，供成功、拒绝和依赖异常路径的断言使用。 参数依次提供场景名称、访问令牌、预期状态码。
    JsonNode send(String name,String token,String filename,byte[] bytes,int expected)throws Exception {return verify(name,http.send(upload(token,filename,bytes),HttpResponse.BodyHandlers.ofString()),expected);}
    // 验证，覆盖当前业务条件及拒绝路径的断言。
    JsonNode verify(String name,HttpResponse<String> response,int expected)throws Exception {
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var json=JSON.readTree(response.body());observations.add(Map.of("case",name,"status",response.statusCode(),"errorCode",json.path("code").asText()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","java.io.");return json;
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login()throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","media_compensation","password",PASSWORD)))).build();
        // 从登录响应中提取访问令牌，供后续请求携带认证身份。
        return verify("login",http.send(request,HttpResponse.BodyHandlers.ofString()),200).path("data").path("accessToken").asText();
    }
    // 生成合成 PNG 测试字节，用于验证媒体上传和对象内容完整性。
    byte[] png()throws Exception {var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);image.setRGB(0,0,0x336699);var out=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",out)).isTrue();return out.toByteArray();}
    // 对本场景内容计算摘要，验证上传内容或引用证据与持久化摘要一致。
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
}
