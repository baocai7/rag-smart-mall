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
        // 指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        // 隔离测试索引命名空间。
        "smart-mall.deployment.elasticsearch-index-prefix=creation-search-http-it",
        // 固定测试向量维度以匹配索引契约；固定 smart-mall.search.product.analyzer 的测试值为 ik_smart。
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.product.analyzer=ik_smart",
        // 固定测试向量维度以匹配索引契约；固定合成向量模型名称。
        "smart-mall.embedding.dimensions=2", "smart-mall.embedding.model-name=synthetic-embedding",
        // 配置合成上游标识或空值；固定 smart-mall.embedding.max-retries 的测试值为 0。
        "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.max-retries=0",
        // 固定 smart-mall.embedding.request-timeout 的测试值为 2s；固定 spring.elasticsearch.socket-timeout 的测试值为 3s；关闭ES 健康检查；关闭Redis 仓储扫描。
        "smart-mall.embedding.request-timeout=2s", "spring.elasticsearch.socket-timeout=3s", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证新建商品进入搜索投影的集成行为。
class ProductCreationSearchHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 创建线程安全调用计数器。
    static final java.util.concurrent.atomic.AtomicInteger MODEL_CALLS=new java.util.concurrent.atomic.AtomicInteger();
    // 创建场景所需线程池，支持受控并发或心跳调度。
    static final java.util.concurrent.ExecutorService MODEL_THREADS=java.util.concurrent.Executors.newCachedThreadPool();
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    static final com.sun.net.httpserver.HttpServer MODEL=model();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 保存 MinIO 合成访问标识、MinIO 合成访问密钥、测试私有存储桶，供本类场景共享。
    static final String ACCESS="synthetic-created-search-access",SECRET="synthetic-created-search-secret",BUCKET="synthetic-created-search";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("product_creation_search_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    // 声明真实 MinIO 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            // 只使用本地已有镜像；设置容器启动参数；将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数。
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            // 等待容器实际服务健康或端口就绪后再运行用例。
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            // 只使用本地已有镜像；设置单节点、测试认证或内存等容器环境参数。
            .withImagePullPolicy(name->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            // 将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数。
            .withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            // 等待容器实际服务健康或端口就绪后再运行用例。
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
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
        // 设置测试 Elasticsearch 地址。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 指定本地测试上游或空地址。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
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
    // 从测试上下文注入任务租约服务。
    @Autowired com.example.smartmall.search.application.ProductOutboxLeaseService leases;
    // 从测试上下文注入实际工作执行器或租约所有者名称。
    @Autowired com.example.smartmall.search.application.ProductOutboxWorkerService worker;
    // 从测试上下文注入商品物理索引与别名管理器。
    @Autowired com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner indexes;
    // 从测试上下文注入Elasticsearch 客户端。
    @Autowired co.elastic.clients.elasticsearch.ElasticsearchClient es;
    // 从测试上下文注入模型调用预算状态端口。
    @Autowired com.example.smartmall.shared.model.ModelCallBudgetStatusPort budget;


    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> observations=new ArrayList<>();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> projections=new ArrayList<>();
    // 关闭测试创建的本地合成模型服务。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void closeModel(){MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(180)
    // 通过真实商品、媒体和 SKU 创建流程验证搜索别名可查，并确认下架过滤生效。
    void actualCreatedProductMediaAndSkuReachVerifiedSearchAliasAndOffSaleFiltering()throws Exception {
        // 建立当前场景专用存储桶。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (943001,'media_journey_1',?,'Synthetic created search','ACTIVE')",passwords.encode(PASSWORD));
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 943001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (943101,'CREATED-SEARCH-C','Synthetic leaf')");
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 在内存生成合成 PNG 图像，提供真实图片结构用于上传测试。
        String operator=login(1);byte[] png=png();
        // 场景 create-product-through-http：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 计算当前配置项对应的接口路径。
        var product=json("create-product-through-http","POST","/admin/products",operator,Map.of("productNo","CREATED-SEARCH-P1","categoryId",943101,"title","CreatedSearch synthetic headphones","description","Synthetic searchable text","servicePolicy","Synthetic policy"),201);String id=product.path("id").asText();
        // 断言 uploaded中的 sha256等于 hash(png)。
        // 场景 real-multipart-cover-upload：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 计算当前配置项对应的接口路径。
        var uploaded=upload("real-multipart-cover-upload",operator,"cover.png","image/png",png,201);String file=uploaded.path("fileId").asText();assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(png));
        // 断言 media中的 mysqlVersion等于 1。
        // 场景 bind-uploaded-main-image：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        var media=json("bind-uploaded-main-image","POST","/admin/products/"+id+"/media",operator,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);assertThat(media.path("mysqlVersion").asLong()).isEqualTo(1);
        // 断言 sku中的 mysqlVersion等于 2。
        // 场景 create-sku-through-http：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        // 计算当前配置项对应的接口路径。
        var sku=json("create-sku-through-http","POST","/admin/products/"+id+"/skus",operator,Map.of("skuCode","CREATED-SEARCH-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201);assertThat(sku.path("mysqlVersion").asLong()).isEqualTo(2);String skuId=sku.path("skus").get(0).path("id").asText();
        // 场景 submit-created-product-for-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("submit-created-product-for-review","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","PENDING_REVIEW","version",2),200);
        // 场景 no-alias-before-projection：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        search("no-alias-before-projection",503);
        // 断言 状态 字段值等于 "OFF_SALE"。
        // 推进商品索引投影，等待新建商品可被查询。
        project("review-tombstone",id,3,0);assertThat(source(id).get("status")).isEqualTo("OFF_SALE");
        // 断言 es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()为假。
        // 场景 review-worker-did-not-publish-alias：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isFalse();search("review-worker-did-not-publish-alias",503);
        // 场景 publish-created-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("publish-created-product","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","ON_SALE","version",3),200);
        // 场景 mysql-on-sale-without-published-alias：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        search("mysql-on-sale-without-published-alias",503);
        // 断言 productNo 字段值等于 "CREATED-SEARCH-P1"。
        // 推进商品索引投影，等待新建商品可被查询。
        // 从指定物理索引读回商品文档内容。
        // 断言 商品标题 字段值等于 "CreatedSearch synthetic headphones"。
        // 断言 状态 字段值等于 "ON_SALE"。
        project("on-sale-full-document",id,4,1);var indexed=source(id);assertThat(indexed.get("productNo")).isEqualTo("CREATED-SEARCH-P1");assertThat(indexed.get("title")).isEqualTo("CreatedSearch synthetic headphones");assertThat(indexed.get("status")).isEqualTo("ON_SALE");
        // 选取priceMin 字段值作为断言对象，后续检查其值、状态或可见性。
        assertThat(new java.math.BigDecimal(indexed.get("priceMin").toString())).isEqualByComparingTo("99.00");
        // 断言 embedding 字段值的数量为 2。
        // 断言 skuSummaries 字段值的数量为 1。
        // 断言 skuSummaries 字段值等于 skuId。
        assertThat((List<?>)indexed.get("embedding")).hasSize(2);assertThat(((List<?>)indexed.get("skuSummaries"))).hasSize(1);assertThat(((Map<?,?>)((List<?>)indexed.get("skuSummaries")).getFirst()).get("skuId")).isEqualTo(skuId);
        // 断言 es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()为假。
        // 场景 complete-worker-snapshot-still-no-read-alias：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isFalse();search("complete-worker-snapshot-still-no-read-alias",503);
        // 断言 Outbox 事件记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status<>'PUBLISHED'",Integer.class)).isZero();
        // 读回完整投影后显式设置隔离部署夹具，这一步不代表调度器自动发布。
        // Explicit isolated deployment fixture after read-back, not automatic scheduler publication.
        // 设置测试索引读别名的目标代际。
        indexes.switchReadAlias(null);
        // 断言 found中的 结果列表等于 1。
        // 场景 created-product-search-visible：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 计算当前配置项对应的接口路径。
        // 断言 card中的 主键等于 id。
        // 断言 card中的 defaultSkuId为空集合或空值。
        // 断言 card中的 stockAvailable为假。
        // 断言 card中的 price等于 "99.00"。
        // 断言 card中的 cover等于 "/api/v1/files/"+file+"/content"。
        var found=search("created-product-search-visible",200);assertThat(found.path("items").size()).isEqualTo(1);var card=found.path("items").get(0);assertThat(card.path("id").asText()).isEqualTo(id);assertThat(card.path("defaultSkuId").asText()).isEmpty();assertThat(card.path("stockAvailable").asBoolean()).isFalse();assertThat(card.path("price").asText()).isEqualTo("99.00");assertThat(card.path("cover").asText()).isEqualTo("/api/v1/files/"+file+"/content");
        // 场景 search-card-real-media-redirect：发送该步骤的真实业务请求并保留响应供后续核对，预期 307（临时内容重定向）。
        // 场景 search-card-signed-image-bytes：发送该步骤的真实业务请求并保留响应供后续核对。
        var cover=file("search-card-real-media-redirect","/files/"+file+"/content",null,307);signedBytes("search-card-signed-image-bytes",cover,png);
        // 断言 publicDetail中的 skus、主键等于 skuId。
        // 场景 current-public-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var publicDetail=json("current-public-detail","GET","/products/"+id,null,null,200);assertThat(publicDetail.path("skus").get(0).path("id").asText()).isEqualTo(skuId);
        // 场景 take-created-product-off-sale：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("take-created-product-off-sale","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","OFF_SALE","version",4),200);
        // 断言 状态 字段值等于 "ON_SALE"。
        // 场景 off-sale-hidden-before-es-catches-up：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 stale中的 结果列表为零。
        // 断言 stale中的 indexStale为真。
        assertThat(source(id).get("status")).isEqualTo("ON_SALE");var stale=search("off-sale-hidden-before-es-catches-up",200);assertThat(stale.path("items").size()).isZero();assertThat(stale.path("indexStale").asBoolean()).isTrue();
        // 场景 new-public-cover-denied-immediately：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        file("new-public-cover-denied-immediately","/files/"+file+"/content",null,404);
        // 断言 状态 字段值等于 "OFF_SALE"。
        // 推进商品索引投影，等待新建商品可被查询。
        // 断言 search("off-sale-alias-result-empty",200)中的 总条数为零。
        project("off-sale-tombstone",id,5,1);assertThat(source(id).get("status")).isEqualTo("OFF_SALE");assertThat(search("off-sale-alias-result-empty",200).path("total").asLong()).isZero();
        // 断言 detail中的 状态等于 "OFF_SALE"。
        // 场景 final-admin-product-state：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 detail中的 esVersion等于 5。
        var detail=json("final-admin-product-state","GET","/admin/products/"+id,operator,null,200);assertThat(detail.path("status").asText()).isEqualTo("OFF_SALE");assertThat(detail.path("esVersion").asLong()).isEqualTo(5);
        // 断言 Outbox 事件记录数等于 3。
        // 断言 索引任务记录数等于 3。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status='PUBLISHED'",Integer.class)).isEqualTo(3);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(3);
        // 断言 文件对象元数据记录数等于 1。
        // 断言 商品媒体关联记录数等于 1。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product_media WHERE product_id=?",Integer.class,Long.parseLong(id))).isEqualTo(1);
        // 断言 已使用的向量调用预算等于 1。
        // 断言 已使用的聊天调用预算为零。
        // 断言 聊天消息记录数为零。
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(1);assertThat(budget.snapshot().chatUsed()).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of(System.getProperty("smartmall.gate.product-creation-search-output","target/gates/product-creation-search.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"projections",projections,"facts",Map.of("finalMysqlVersion",5,"finalSearchVersion",5,"publishedOutbox",3,"succeededIndexJobs",3,"embeddingHttpCalls",MODEL_CALLS.get(),"embeddingBudgetUsed",1,"chatBudgetUsed",0,"offSaleFilteredBeforeProjection",true,"uploadedMediaActive",1,"aliasPublication","EXPLICIT_ISOLATED_FIXTURE"),"scope","Actual login/product/media/SKU/status/search/file HTTP, production lease/worker/assembler, local synthetic Embedding HTTP, real MySQL/Redis/MinIO/ES-IK","limitations","Worker and alias publication explicitly invoked; synthetic 2D vector and namespace, no production provider/formal data, semantic ranking quality, UI or scheduler/multi-process acceptance"));
    }
    // 推进商品索引投影，等待新建商品可被查询。
    // 参数 phase：记录投影过程的业务阶段名；id：当前操作的业务主键；version：预期业务版本或配置版本；expectedModelCalls：本场景传入的 int 类型参数。
    void project(String phase,String id,int version,int expectedModelCalls)throws Exception {
        // 断言 claims的数量为 1。
        // 按当前租约规则领取待处理任务。
        var claims=leases.claim("created-search-worker",10);assertThat(claims).hasSize(1);
        // 断言 worker.process(claim,"created-search-worker").status()等于 com.example.smartmall.search.application.ProductOutboxWorkerService.Status.CONFIRMED。
        for(var claim:claims)assertThat(worker.process(claim,"created-search-worker").status()).isEqualTo(com.example.smartmall.search.application.ProductOutboxWorkerService.Status.CONFIRMED);
        // 断言 商品的 search_version 查询值等于 (long)version。
        // 断言 版本 字段值等于 version。
        // 断言 MODEL_CALLS.get()等于 expectedModelCalls。
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Long.class,Long.parseLong(id))).isEqualTo((long)version);assertThat(((Number)source(id).get("version")).longValue()).isEqualTo(version);assertThat(MODEL_CALLS.get()).isEqualTo(expectedModelCalls);
        // 将本次观察结果加入集合。
        projections.add(Map.of("phase",phase,"version",version,"embeddingHttpCalls",MODEL_CALLS.get(),"processedClaims",claims.size()));
    }
    // 从指定物理索引读回商品文档内容。
    // 参数 id：当前操作的业务主键。
    Map<String,Object> source(String id)throws Exception{return es.get(r->r.index(indexes.configuredContract().physicalIndexName()).id(id),Map.class).source();}
    // 通过公开搜索接口查询，验证发布后的商品可见性。
    // 参数 name：验收步骤名称；expected：预期业务值或 HTTP 状态。
    JsonNode search(String name,int expected)throws Exception {return json(name,"GET","/search/products?q=CreatedSearch&mode=bm25",null,null,expected);}
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    private static com.sun.net.httpserver.HttpServer model() {
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 选择本机回环地址与随机可用端口，隔离合成模型服务。
            // 给本地服务配置测试线程池。
            var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
            // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
            // 启动本地合成服务或独立测试工作进程。
            // 返回本地合成 HTTP 服务，供场景后续操作或断言复用。
            server.createContext("/v1/embeddings",exchange->{try(exchange){MODEL_CALLS.incrementAndGet();var input=JSON.readTree(exchange.getRequestBody()).path("input");var items=new ArrayList<Map<String,Object>>();for(int n=0;n<input.size();n++)items.add(Map.of("index",n,"embedding",List.of(0.9,0.1)));byte[] bytes=JSON.writeValueAsBytes(Map.of("data",items));exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);}});server.start();return server;
        // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
        } catch(Exception ex){throw new ExceptionInInitializerError(ex);}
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
