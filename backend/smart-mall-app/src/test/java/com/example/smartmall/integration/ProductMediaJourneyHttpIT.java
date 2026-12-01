// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 com.example.smartmall.auth.domain.AccessTokenIssuer，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 com.zaxxer.hikari.HikariDataSource，用于本场景的依赖装配。
import com.zaxxer.hikari.HikariDataSource;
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
// 验证商品媒体上传、绑定和公开读取的集成行为。
class ProductMediaJourneyHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-journey";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("product_media_journey_it").withUsername("test").withPassword("synthetic-test");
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
    // 通过 HTTP 创建商品及私有媒体，并验证发布状态控制新的公开内容地址。
    void productAndPrivateMediaAreCreatedThroughHttpAndPublicationControlsNewPublicUrls() throws Exception {
        // 建立当前场景专用存储桶。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 保存 当前主体的角色集合，供后续测试步骤使用。
        String[] roles={"PRODUCT_OPERATOR","CUSTOMER","CUSTOMER_SERVICE"};
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for(int n=1;n<=3;n++) {
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic media journey','ACTIVE')",942000+n,"media_journey_"+n,passwords.encode(PASSWORD));
            // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",942000+n,roles[n-1]);
        }
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (942101,'MEDIA-JOURNEY-C','Synthetic leaf')");
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
        String operator=login(1),customer=login(2),support=login(3);byte[] png=png();
        // 保存 create，供后续测试步骤使用。
        Map<String,Object> create=Map.of("productNo","MEDIA-JOURNEY-P1","categoryId",942101,"title","Synthetic media product","description","Synthetic plain text","servicePolicy","Synthetic policy");
        // 场景 create-anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 create-customer-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        json("create-anonymous","POST","/admin/products",null,create,401);json("create-customer-denied","POST","/admin/products",customer,create,403);
        // 断言 product中的 状态等于 "DRAFT"。
        // 场景 create-draft-through-http：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 计算当前配置项对应的接口路径。
        // 断言 product中的 mysqlVersion为零。
        var product=json("create-draft-through-http","POST","/admin/products",operator,create,201);String id=product.path("id").asText();assertThat(product.path("status").asText()).isEqualTo("DRAFT");assertThat(product.path("mysqlVersion").asLong()).isZero();
        // 场景 duplicate-number-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        json("duplicate-number-conflict","POST","/admin/products",operator,create,409);
        // 场景 draft-not-public：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        json("draft-not-public","GET","/products/"+id,null,null,404);
        // 场景 upload-anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 upload-customer-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 场景 upload-support-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        upload("upload-anonymous",null,"cover.png","image/png",png,401);upload("upload-customer-denied",customer,"cover.png","image/png",png,403);upload("upload-support-denied",support,"cover.png","image/png",png,403);
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        // 场景 mime-extension-mismatch：发送该步骤的真实业务请求并保留响应供后续核对，预期 HTTP 422。
        upload("mime-extension-mismatch",operator,"cover.jpg","image/png",png,422);upload("invalid-content-signature",operator,"cover.png","image/png","not-a-png".getBytes(java.nio.charset.StandardCharsets.UTF_8),422);
        // 断言 文件对象元数据记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isZero();
        // 保存 测试容器的 Docker 控制客户端，供后续测试步骤使用。
        // 绑定本次调用的参数：docker.pauseContainerCmd(MINIO.getContainerId()).exec(；所属方、记录范围和预期值由当前场景明确给定。
        var docker=org.testcontainers.DockerClientFactory.instance().client();docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        // 场景 storage-outage-is-503：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try {upload("storage-outage-is-503",operator,"cover.png","image/png",png,503);}finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        // 断言 文件对象元数据记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(1);
        // 断言 minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build()).iterator().hasNex…为假。
        assertThat(minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build()).iterator().hasNext()).isFalse();
        // 场景 storage-recovered-upload-active：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 计算当前配置项对应的接口路径。
        var uploaded=upload("storage-recovered-upload-active",operator,"cover.png","image/png",png,201);String file=uploaded.path("fileId").asText();
        // 断言 uploaded中的 sha256等于 hash(png)。
        // 断言 uploaded中的 sizeBytes等于 png.length。
        // 断言 uploaded中的 状态等于 "ACTIVE"。
        assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(png));assertThat(uploaded.path("sizeBytes").asLong()).isEqualTo(png.length);assertThat(uploaded.path("status").asText()).isEqualTo("ACTIVE");
        // 场景 active-but-unbound-is-not-previewable：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        file("active-but-unbound-is-not-previewable","/admin/files/"+file+"/content",operator,404);
        // 保存 media，供后续测试步骤使用。
        Map<String,Object> media=Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"altText","Synthetic cover","productVersion",0);
        // 场景 binding-customer-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        json("binding-customer-denied","POST","/admin/products/"+id+"/media",customer,media,403);
        // 断言 bound中的 mysqlVersion等于 1。
        // 场景 bind-real-upload-as-main：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 断言 bound中的 media、文件标识等于 file。
        var bound=json("bind-real-upload-as-main","POST","/admin/products/"+id+"/media",operator,media,201);assertThat(bound.path("mysqlVersion").asLong()).isEqualTo(1);assertThat(bound.path("media").get(0).path("fileId").asText()).isEqualTo(file);
        // 场景 stale-media-version-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        json("stale-media-version-conflict","POST","/admin/products/"+id+"/media",operator,media,409);
        // 创建测试字段映射。
        // 记录当前业务事实。
        // 场景 duplicate-file-binding-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        var duplicate=new HashMap<>(media);duplicate.put("productVersion",1);json("duplicate-file-binding-conflict","POST","/admin/products/"+id+"/media",operator,duplicate,409);
        // 断言 商品媒体关联记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product_media WHERE product_id=?",Integer.class,Long.parseLong(id))).isEqualTo(1);
        // 场景 managed-preview-needs-auth：发送该步骤的真实业务请求并保留响应供后续核对，预期 401（未认证拒绝）。
        // 场景 managed-preview-customer-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        file("managed-preview-needs-auth","/admin/files/"+file+"/content",null,401);file("managed-preview-customer-denied","/admin/files/"+file+"/content",customer,403);
        // 场景 managed-preview-real-bytes：发送该步骤的真实业务请求并保留响应供后续核对，预期 307（临时内容重定向）。
        // 场景 managed-signed-object：发送该步骤的真实业务请求并保留响应供后续核对。
        var managed=file("managed-preview-real-bytes","/admin/files/"+file+"/content",operator,307);signedBytes("managed-signed-object",managed,png);
        // 场景 draft-media-not-public：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        file("draft-media-not-public","/files/"+file+"/content",null,404);
        // 保存 sku，供后续测试步骤使用。
        Map<String,Object> sku=Map.of("skuCode","MEDIA-JOURNEY-S1","specs",List.of(),"salePrice","99.00","marketPrice","109.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1);
        // 断言 withSku中的 mysqlVersion等于 2。
        // 场景 create-sku-through-http：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 断言 withSku中的 skus等于 1。
        var withSku=json("create-sku-through-http","POST","/admin/products/"+id+"/skus",operator,sku,201);assertThat(withSku.path("mysqlVersion").asLong()).isEqualTo(2);assertThat(withSku.path("skus").size()).isEqualTo(1);
        // 断言 pending中的 product、状态等于 "PENDING_REVIEW"。
        // 场景 submit-for-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var pending=json("submit-for-review","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","PENDING_REVIEW","version",2),200);assertThat(pending.path("product").path("status").asText()).isEqualTo("PENDING_REVIEW");
        // 场景 review-media-still-not-public：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        file("review-media-still-not-public","/files/"+file+"/content",null,404);
        // 场景 publish-stale-version-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        json("publish-stale-version-conflict","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","ON_SALE","version",2),409);
        // 断言 published中的 product、mysqlVersion等于 4。
        // 场景 publish-with-real-main-image-and-sku：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var published=json("publish-with-real-main-image-and-sku","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","ON_SALE","version",3),200);assertThat(published.path("product").path("mysqlVersion").asLong()).isEqualTo(4);
        // 断言 detail中的 images等于 "/api/v1/files/"+file+"/content"。
        // 场景 public-product-real-media-link：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 detail中的 skus、price等于 "99.00"。
        var detail=json("public-product-real-media-link","GET","/products/"+id,null,null,200);assertThat(detail.path("images").get(0).asText()).isEqualTo("/api/v1/files/"+file+"/content");assertThat(detail.path("skus").get(0).path("price").asText()).isEqualTo("99.00");
        // 场景 on-sale-public-file-redirect：发送该步骤的真实业务请求并保留响应供后续核对，预期 307（临时内容重定向）。
        // 场景 public-signed-object：发送该步骤的真实业务请求并保留响应供后续核对。
        var publicUrl=file("on-sale-public-file-redirect","/files/"+file+"/content",null,307);signedBytes("public-signed-object",publicUrl,png);
        // 场景 take-off-sale：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("take-off-sale","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","OFF_SALE","version",4),200);
        // 场景 off-sale-product-not-public：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        // 场景 off-sale-new-public-url-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        json("off-sale-product-not-public","GET","/products/"+id,null,null,404);file("off-sale-new-public-url-denied","/files/"+file+"/content",null,404);
        // 场景 previously-issued-url-remains-valid-within-ttl：发送该步骤的真实业务请求并保留响应供后续核对。
        signedBytes("previously-issued-url-remains-valid-within-ttl",publicUrl,png);
        // 场景 off-sale-managed-preview-remains-authorized：发送该步骤的真实业务请求并保留响应供后续核对，预期 307（临时内容重定向）。
        file("off-sale-managed-preview-remains-authorized","/admin/files/"+file+"/content",operator,307);
        // 断言 finalDetail中的 状态等于 "OFF_SALE"。
        // 场景 final-managed-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 finalDetail中的 mysqlVersion等于 5。
        var finalDetail=json("final-managed-product","GET","/admin/products/"+id,operator,null,200);assertThat(finalDetail.path("status").asText()).isEqualTo("OFF_SALE");assertThat(finalDetail.path("mysqlVersion").asLong()).isEqualTo(5);
        // 断言 商品记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product WHERE product_no='MEDIA-JOURNEY-P1'",Integer.class)).isEqualTo(1);
        // 断言 文件对象元数据记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(1);
        // 断言 Outbox 事件记录数等于 3。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND aggregate_id=?",Integer.class,Long.parseLong(id))).isEqualTo(3);
        // 断言 索引任务记录数为零。
        // 断言 聊天消息记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 断言 实际对象存储记录集合等于 1。
        // 保存 实际对象存储记录集合，供后续测试步骤使用。
        // 逐个处理 minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build())){object.get()，验证每条记录或等待每个并发结果。
        // 累计本次成功的并发尝试数量，供唯一准入断言使用。
        int objects=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build())){object.get();objects++;}assertThat(objects).isEqualTo(1);
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of(System.getProperty("smartmall.gate.product-media-journey-output","target/gates/product-media-journey.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"facts",Map.of("productRows",1,"activeFileRows",1,"failedFileRows",1,"mediaLinks",1,"skuRows",1,"storedObjects",1,"outboxRows",3,"finalProductVersion",5,"pngSha256",hash(png),"previouslySignedUrlStillValid",true),"scope","Actual login/HTTP/multipart/MySQL/Redis/MinIO; product/media/SKU/status mutations all through API, only category/identity/bucket seeded","limitations","Synthetic PNG and isolated storage, no ES/Embedding/index worker, no formal data/provider, multi-process cleanup, expiry waiting, UI or full system acceptance; signed URLs are not revoked by off-sale until expiry"));
    }
    // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
    // 创建可编码为真实格式的合成图像。
    // 绑定本次调用的参数：image.setRGB(0,0,0x336699；所属方、记录范围和预期值由当前场景明确给定。
    // 创建内存字节缓冲区以构造 multipart 内容。
    // 断言 javax.imageio.ImageIO.write(image,"png",bytes)为真。
    // 返回bytes.toByteArray()，供场景后续操作或断言复用。
    byte[] png()throws Exception {var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);image.setRGB(0,0,0x336699);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    // 计算内容摘要，用于文件完整性或去重断言。
    // 参数 bytes：合成文件或响应的原始字节。
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 n：固定主键段中的夹具序号。
    String login(int n)throws Exception {return json("login-"+n,"POST","/auth/login",null,Map.of("account","media_journey_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    JsonNode json(String name,String method,String path,String token,Object body,int expected)throws Exception {
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));if(token!=null)req.header("Authorization","Bearer "+token);if(body!=null)req.header("Content-Type","application/json");
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言 HTTP 响应状态码等于 expected。
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","private-key","password_hash");return JSON.readTree(response.body()).path("data");
    }
    // 组装或发送含实际文件字节的 multipart 上传请求。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；filename：上传文件名；mime：文件实际 MIME 类型；bytes：合成文件或响应的原始字节；expected：预期业务值或 HTTP 状态。
    JsonNode upload(String name,String token,String filename,String mime,byte[] bytes,int expected)throws Exception {
        // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
        // 保存 multipart 字段分隔标记，供后续测试步骤使用。
        // 创建内存字节缓冲区以构造 multipart 内容。
        // 将当前商品事实写入索引代际。
        String boundary="SyntheticMediaJourneyBoundary";var data=new java.io.ByteArrayOutputStream();data.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));data.write(bytes);data.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Content-Type","multipart/form-data; boundary="+boundary);if(token!=null)req.header("Authorization","Bearer "+token);
        // 断言 HTTP 响应状态码等于 expected。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        var response=http.send(req.POST(HttpRequest.BodyPublishers.ofByteArray(data.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey");return JSON.readTree(response.body()).path("data");
    }
    // 请求真实文件内容入口，以字节响应验证认证、可见性或重定向。
    // 参数 name：验收步骤名称；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期 HTTP 状态码。
    HttpResponse<byte[]> file(String name,String path,String token,int expected)throws Exception {
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));if(token!=null)req.header("Authorization","Bearer "+token);
        // 要求成功响应带 no-store，避免浏览器缓存权限相关业务数据。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 断言 HTTP 响应状态码等于 expected。
        // 按 (expected==307) 条件决定是否处理当前请求或退出等待。
        // 返回HTTP 响应，供场景后续操作或断言复用。
        var response=http.send(req.GET().build(),HttpResponse.BodyHandlers.ofByteArray());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(expected);if(expected==307)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return response;
    }
    // 访问返回的签名地址并比对原始文件字节。
    // 参数 name：验收步骤名称；redirect：本场景传入的 HttpResponse<byte[]> 类型参数；expected：预期业务值或 HTTP 状态。
    void signedBytes(String name,HttpResponse<byte[]> redirect,byte[] expected)throws Exception {
        // 断言 uri.getHost()等于 MINIO.getHost()。
        // 保存 本次实际资源地址，供后续测试步骤使用。
        // 断言 uri.getPort()等于 MINIO.getMappedPort(9000)。
        URI uri=URI.create(redirect.headers().firstValue("Location").orElseThrow());assertThat(uri.getHost()).isEqualTo(MINIO.getHost());assertThat(uri.getPort()).isEqualTo(MINIO.getMappedPort(9000));
        // 断言 HTTP 响应状态码等于 200。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 断言 HTTP 响应的响应内容等于 expected。
        var response=http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());observations.add(Map.of("case",name,"status",response.statusCode(),"scope","synthetic MinIO signed GET; no URL recorded"));assertThat(response.statusCode()).as(name).isEqualTo(200);assertThat(response.body()).isEqualTo(expected);
    }
}
