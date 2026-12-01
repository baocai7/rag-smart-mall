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
// 验证媒体格式与文件签名校验的集成行为。
class ProductMediaFormatsHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-formats";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("product_media_formats_it").withUsername("test").withPassword("synthetic-test");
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

    // 把当前夹具的标识、所属方等关联数据绑定为不可变记录，供后续断言复用。
    record Sample(String name,String filename,String mime,String declaredMime,byte[] bytes) {}

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(150)
    // 验证真实格式的合成文件按原字节存储，文件签名不匹配时不写入元数据或对象。
    void syntheticRealFormatsAreStoredExactlyAndSignatureMismatchesHaveNoPersistence() throws Exception {
        // 建立当前场景专用存储桶。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (945001,'media_formats',?,'Synthetic formats','ACTIVE')",passwords.encode(PASSWORD));
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 945001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String token=login();
        // 保存 jpeg，供后续测试步骤使用。
        var jpeg=com.example.smartmall.test.SyntheticProductMediaFormats.jpeg();
        // 保存 webp，供后续测试步骤使用。
        var webp=com.example.smartmall.test.SyntheticProductMediaFormats.webp();
        // 保存 pdf，供后续测试步骤使用。
        var pdf=com.example.smartmall.test.SyntheticProductMediaFormats.pdf();
        // 保存 mp4，供后续测试步骤使用。
        var mp4=com.example.smartmall.test.SyntheticProductMediaFormats.mp4();
        // 绑定测试文件名、实际格式、声明 MIME 和原始字节，逐项验证上传校验。
        var samples=List.of(new Sample("jpeg-jpg","fixture.jpg","image/jpeg","image/jpeg",jpeg),
                // 绑定测试文件名、实际格式、声明 MIME 和原始字节，逐项验证上传校验。
                new Sample("jpeg-normalized","fixture.JPEG","image/jpeg","IMAGE/JPEG; charset=binary",jpeg),
                // 绑定测试文件名、实际格式、声明 MIME 和原始字节，逐项验证上传校验。
                new Sample("webp","fixture.webp","image/webp","image/webp",webp),
                // 绑定测试文件名、实际格式、声明 MIME 和原始字节，逐项验证上传校验。
                new Sample("pdf","fixture.pdf","application/pdf","application/pdf",pdf),
                // 绑定测试文件名、实际格式、声明 MIME 和原始字节，逐项验证上传校验。
                new Sample("mp4","fixture.mp4","video/mp4","video/mp4",mp4));
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 逐个处理 samples)accept(sample,token)，验证每条记录或等待每个并发结果。
            for(var sample:samples)accept(sample,token);
            // 核对数据库状态和实际存储对象数量。
            assertCounts(5);
            // 逐一验证各类实际文件格式；PNG 大小限制及授权由已有场景单独覆盖。
            // Each distinctive format, independent of the already covered PNG size/auth contracts.
            // 保存 unique，供后续测试步骤使用。
            var unique=List.of(samples.get(0),samples.get(2),samples.get(3),samples.get(4));
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            for(int i=0;i<unique.size();i++) {
                // 保存 sample、corrupt，供后续测试步骤使用。
                // 保存 sample，供后续测试步骤使用。
                // 保存 corrupt，供后续测试步骤使用。
                // 绑定本次调用的参数：Arrays.fill(corrupt,0,Math.min(16,corrupt.length),(byte)0；所属方、记录范围和预期值由当前场景明确给定。
                var sample=unique.get(i);byte[] corrupt=sample.bytes().clone();Arrays.fill(corrupt,0,Math.min(16,corrupt.length),(byte)0);
                // 发送预期拒绝的上传请求并检查没有持久化副作用。
                reject(sample.name()+"-unrecognized-header",sample.filename(),sample.declaredMime(),corrupt,token);
                // 发送预期拒绝的上传请求并检查没有持久化副作用。
                reject(sample.name()+"-declared-mime-mismatch",sample.filename(),"application/octet-stream",sample.bytes(),token);
                // 发送预期拒绝的上传请求并检查没有持久化副作用。
                reject(sample.name()+"-other-recognized-format",sample.filename(),sample.declaredMime(),unique.get((i+1)%unique.size()).bytes(),token);
            }
            // 核对数据库状态和实际存储对象数量。
            assertCounts(5);
            // 断言 商品记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product",Integer.class)).isZero();
            // 断言 聊天消息记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
            // 断言 索引任务记录数为零。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isZero();
            // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
            observations.add(Map.of("case","final-persistence","scope","internal SQL/list, not application HTTP","activeFiles",5,"storedObjects",5,"nonActiveFiles",0,"products",0,"messages",0,"indexJobs",0));
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 创建本次验收证据的父目录，供结果写出。
            // 确定当前场景的验收证据或合成资源文件路径。
            Path output=Path.of(System.getProperty("smartmall.gate.product-media-formats-output","target/gates/product-media-formats.json"));Files.createDirectories(output.toAbsolutePath().getParent());
            // 将请求与业务事实以可读 JSON 归档到测试输出目录。
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"scope","Actual login/servlet/multipart/MySQL/Redis/MinIO; owned JPEG/PDF generated+decoded in Java, WebP/MP4 generated+decoded offline and embedded in Java","limitations","Signature contract and exact storage only, not full content validation, malware scanning, type exhaustiveness, format attachment/publication, provider, UI or system acceptance","gate","NOT_EVALUATED"));
        }
    }
    // 发送预期成功的上传请求并验证实际存储内容。
    // 参数 sample：本场景传入的 Sample 类型参数；token：当前身份的 Bearer 令牌，空值表示匿名。
    void accept(Sample sample,String token)throws Exception {
        // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
        var uploaded=send(sample.name()+"-accepted",sample.filename(),sample.declaredMime(),sample.bytes(),token,201).path("data");
        // 断言 uploaded中的 状态等于 "ACTIVE"。
        // 断言 uploaded中的 contentType等于 sample.mime()。
        assertThat(uploaded.path("status").asText()).isEqualTo("ACTIVE");assertThat(uploaded.path("contentType").asText()).isEqualTo(sample.mime());
        // 断言 uploaded中的 originalName等于 sample.filename()。
        // 断言 uploaded中的 sizeBytes等于 sample.bytes(。
        // 断言 uploaded中的 sha256等于 hash(sample.bytes())。
        assertThat(uploaded.path("originalName").asText()).isEqualTo(sample.filename());assertThat(uploaded.path("sizeBytes").asLong()).isEqualTo(sample.bytes().length);assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(sample.bytes()));
        // 读取文件对象元数据的实际数据库事实，作为接口返回值之外的核对依据。
        var row=jdbc.queryForMap("SELECT bucket,object_key,original_name,content_type,size_bytes,sha256,status,created_by FROM sys_file_object WHERE id=?",uploaded.path("fileId").asLong());
        // 断言 original_name 字段值等于 sample.filename()。
        // 断言 状态 字段值等于 "ACTIVE"。
        // 断言 content_type 字段值等于 sample.mime()。
        // 断言 created_by 字段值等于 945001L。
        assertThat(row.get("original_name")).isEqualTo(sample.filename());assertThat(row.get("status")).isEqualTo("ACTIVE");assertThat(row.get("content_type")).isEqualTo(sample.mime());assertThat(((Number)row.get("created_by")).longValue()).isEqualTo(945001L);
        // 断言 size_bytes 字段值等于 sample.bytes(。
        // 断言 sha256 字段值等于 hash(sample.bytes())。
        assertThat(((Number)row.get("size_bytes")).longValue()).isEqualTo(sample.bytes().length);assertThat(java.util.HexFormat.of().formatHex((byte[])row.get("sha256"))).isEqualTo(hash(sample.bytes()));
        // 选取object_key 字段值作为断言对象，后续检查其值、状态或可见性。
        assertThat((String)row.get("object_key")).endsWith(sample.filename().substring(sample.filename().lastIndexOf('.')).toLowerCase(Locale.ROOT));
        // 断言 stat.contentType()等于 sample.mime()。
        // 读取远程对象元信息。
        // 断言 stat.size()等于 sample.bytes(。
        var stat=minio.statObject(io.minio.StatObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build());assertThat(stat.contentType()).isEqualTo(sample.mime());assertThat(stat.size()).isEqualTo(sample.bytes().length);
        // 限定本次外部资源的使用范围，退出时自动关闭资源。
        try(var stream=minio.getObject(io.minio.GetObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build())) {
            // 断言 本次操作取得的实际结果等于 sample.bytes()。
            // 保存 本次操作取得的实际结果，供后续测试步骤使用。
            // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
            byte[] actual=stream.readAllBytes();assertThat(actual).isEqualTo(sample.bytes());observations.add(Map.of("case",sample.name()+"-storage-get","scope","direct synthetic MinIO GET, not application HTTP","status",200,"sizeBytes",actual.length,"sha256",hash(actual),"contentType",stat.contentType()));
        }
    }
    // 发送预期拒绝的上传请求并检查没有持久化副作用。
    // 参数 name：验收步骤名称；filename：上传文件名；mime：文件实际 MIME 类型；bytes：合成文件或响应的原始字节；token：当前身份的 Bearer 令牌，空值表示匿名。
    void reject(String name,String filename,String mime,byte[] bytes,String token)throws Exception {
        // 断言 业务错误中的 code等于 "ERR-007"。
        // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
        // 核对数据库状态和实际存储对象数量。
        var error=send(name,filename,mime,bytes,token,422);assertThat(error.path("code").asText()).isEqualTo("ERR-007");assertCounts(5);
    }
    // 同时核对元数据状态和远程对象数量，检查失败请求的实际副作用。
    // 参数 expected：预期业务值或 HTTP 状态。
    void assertCounts(int expected)throws Exception {
        // 断言 文件对象元数据记录数等于 expected。
        // 断言 文件对象元数据记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(expected);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status<>'ACTIVE'",Integer.class)).isZero();
        // 断言 object.get().isDir()等于 expected。
        // 保存 实际记录数量，供后续测试步骤使用。
        // 逐个处理 minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){…，验证每条记录或等待每个并发结果。
        // 累计本次成功的并发尝试数量，供唯一准入断言使用。
        // 断言 实际记录数量等于 expected。
        int count=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){assertThat(object.get().isDir()).isFalse();count++;}assertThat(count).isEqualTo(expected);
    }
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 name：验收步骤名称；filename：上传文件名；mime：文件实际 MIME 类型；bytes：合成文件或响应的原始字节；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期 HTTP 状态码。
    JsonNode send(String name,String filename,String mime,byte[] bytes,String token,int expected)throws Exception {
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        // 保存 multipart 字段分隔标记，供后续测试步骤使用。
        // 创建内存字节缓冲区以构造 multipart 内容。
        // 将当前商品事实写入索引代际。
        String boundary="SyntheticFormatsBoundary";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Content-Type","multipart/form-data; boundary="+boundary).header("Authorization","Bearer "+token).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());var json=JSON.readTree(response.body());observations.add(Map.of("case",name,"status",response.statusCode(),"errorCode",json.path("code").asText(),"sizeBytes",bytes.length));
        // 断言 HTTP 响应状态码等于 expected。
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        // 返回json，供场景后续操作或断言复用。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","java.io.");return json;
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    String login()throws Exception {
        // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","media_formats","password",PASSWORD)))).build();
        // 断言 HTTP 响应状态码等于 200。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return JSON.readTree(response.body()).path("data").path("accessToken").asText();
    }
    // 计算内容摘要，用于文件完整性或去重断言。
    // 参数 bytes：合成文件或响应的原始字节。
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
}
