package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AccessTokenIssuer 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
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
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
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
        "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "spring.data.redis.timeout=500ms", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true", "smart-mall.infrastructure.minio.connect-timeout=400ms",
        "smart-mall.infrastructure.minio.read-timeout=500ms", "smart-mall.infrastructure.minio.write-timeout=500ms",
        "spring.elasticsearch.connection-timeout=400ms", "spring.elasticsearch.socket-timeout=500ms",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=true", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证启用的搜索和对象存储健康状态反映真实故障与恢复，同时不泄露内部连接信息。
class DashboardEnabledDependenciesHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 定义测试存储桶场景常量，为后续业务输入与断言提供稳定基准。
    static final String BUCKET="synthetic-private-health-bucket",ACCESS="synthetic-health-access",SECRET="synthetic-health-secret";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("dashboard_enabled_health_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    // 启动隔离的搜索服务容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withImagePullPolicy(name->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 启动隔离的对象存储容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET)
            .withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 连接本场景 ES 容器。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);
        // 绑定本场景对象存储配置。
        r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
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
    // 注入 issuer 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AccessTokenIssuer issuer;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ModelCallBudgetStatusPort budget;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> fixtureRequests=new ArrayList<>();

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 验证启用的搜索和对象存储健康状态反映真实故障与恢复，同时不泄露内部连接信息。
    void enabledSearchAndObjectStorageReflectRealFaultsAndRecoveryWithoutLeakingDetails() throws Exception {
        // 保存测试参与者角色集合，供后续步骤读取、传递或核对本次业务结果。
        String[] roles={"PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER"};
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=3;n++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic enabled health','ACTIVE')",940000+n,"dashboard_enabled_health_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",940000+n,roles[n-1]);
        }
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login(1),operator=login(2),customer=login(3);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        health("anonymous-denied",null,401);health("product-role-denied",operator,403);health("customer-denied",customer,403);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        health("signed-high-role-claim-denied",issuer.issue(940003,"synthetic-forged-health",List.of("PLATFORM_ADMIN")).value(),403);
        // 核对 JSON 中的infrastructure / 对象存储键Storage / 状态，确认实际业务数据符合本场景的期望值。
        var missing=data(health("enabled-minio-missing-bucket-is-down",admin,200));assertThat(missing.path("infrastructure").path("objectStorage").asText()).isEqualTo("DOWN");assertThat(missing.path("status").asText()).isEqualTo("DOWN");
        // 在隔离对象存储中创建测试存储桶，供后续上传、下载与清理使用。
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // 断言已启用且实际探测的基础依赖均处于正常状态。
        allUp(data(health("all-four-infrastructure-probes-up",admin,200)));
        // 通过当前身份请求搜索相关健康状态，核对实际依赖故障是否被正确反映。
        es("PUT","/_cluster/settings","{\"persistent\":{\"cluster.routing.allocation.enable\":\"none\"}}",200);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 通过当前身份请求搜索相关健康状态，核对实际依赖故障是否被正确反映。
            es("PUT","/synthetic-private-health-index?wait_for_active_shards=0","{\"settings\":{\"number_of_shards\":1,\"number_of_replicas\":0}}",200);
            // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
            assertThat(es("GET","/_cluster/health",null,200).path("status").asText()).isEqualTo("red");
            // 核对 JSON 中的infrastructure / search / 状态，确认实际业务数据符合本场景的期望值。
            var red=data(health("red-es-cluster-is-out-of-service-not-healthy-http-200",admin,200));assertThat(red.path("infrastructure").path("search").asText()).isEqualTo("OUT_OF_SERVICE");assertThat(red.path("status").asText()).isEqualTo("OUT_OF_SERVICE");
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {es("PUT","/_cluster/settings","{\"persistent\":{\"cluster.routing.allocation.enable\":\"all\"}}",200);}
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(es("GET","/_cluster/health?wait_for_status=green&timeout=10s",null,200).path("status").asText()).isEqualTo("green");
        // 断言已启用且实际探测的基础依赖均处于正常状态。
        allUp(data(health("red-cluster-allocation-recovered",admin,200)));
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 核对 JSON 中的infrastructure / search / 状态，确认实际业务数据符合本场景的期望值。
        try {var down=data(health("paused-es-transport-is-down",admin,200));assertThat(down.path("infrastructure").path("search").asText()).isEqualTo("DOWN");assertThat(down.path("status").asText()).isEqualTo("DOWN");health("denied-role-during-es-outage",customer,403);}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally {docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        // 断言已启用且实际探测的基础依赖均处于正常状态。
        allUp(data(health("es-transport-recovered",admin,200)));
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        // 核对 JSON 中的infrastructure / 对象存储键Storage / 状态，确认实际业务数据符合本场景的期望值。
        try {var down=data(health("paused-minio-is-down",admin,200));assertThat(down.path("infrastructure").path("objectStorage").asText()).isEqualTo("DOWN");assertThat(down.path("status").asText()).isEqualTo("DOWN");}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        // 断言已启用且实际探测的基础依赖均处于正常状态。
        allUp(data(health("minio-transport-recovered",admin,200)));
        // 核对测试对象存储客户端的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(minio.listBuckets()).extracting(io.minio.messages.Bucket::name).containsExactly(BUCKET);
        // 核对测试对象存储客户端的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build()).iterator().hasNext()).isFalse();
        // 核对 JSON 中的记录数量，确认实际业务数据符合本场景的期望值。
        assertThat(es("GET","/synthetic-private-health-index/_count",null,200).path("count").asLong()).isZero();
        // 断言模型调用预算接口为零，确认失败或拒绝路径没有额外副作用。
        assertThat(budget.snapshot().chatUsed()).isZero();assertThat(budget.snapshot().embeddingUsed()).isZero();
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-enabled-health-output","target/gates/dashboard-enabled-health.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"fixtureRequests",fixtureRequests,
                "facts",Map.of("enabledInfrastructureBaseline","UP","missingBucket","DOWN","redEsCluster","OUT_OF_SERVICE","pausedEs","DOWN","pausedMinio","DOWN","recovery","UP","modelProbeStatus","NOT_PROBED","chatAndEmbeddingUsed",0,"bucketObjectCount",0,"indexDocumentCount",0),
                "scope","Actual local HTTP/login/database RBAC, production Actuator/ES/MinIO clients and isolated MySQL/Redis/ES/MinIO; no mocked health indicators",
                "limitations","Preserved dependency compatibility baseline, synthetic empty bucket/index and configuration, not current-root build, provider quality, search data quality, uploads, capacity or system acceptance"));
    }
    // 断言已启用且实际探测的基础依赖均处于正常状态。
    void allUp(JsonNode value) {
        // 核对 JSON 中的状态 / application状态，确认实际业务数据符合本场景的期望值。
        assertThat(value.path("status").asText()).isEqualTo("UP");assertThat(value.path("applicationStatus").asText()).isEqualTo("UP");
        // 核对 JSON 中的infrastructure / infrastructure，确认实际业务数据符合本场景的期望值。
        assertThat(value.path("infrastructure").size()).isEqualTo(4);value.path("infrastructure").forEach(s->assertThat(s.asText()).isEqualTo("UP"));
        // 核对 JSON 中的degraded，确认实际业务数据符合本场景的期望值。
        assertThat(value.path("degraded").asBoolean()).isTrue(); // Models are explicitly not configured.
    }
    // 通过当前身份请求搜索相关健康状态，核对实际依赖故障是否被正确反映。
    JsonNode es(String method,String path,String body,int expected)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://"+ES.getHost()+":"+ES.getMappedPort(9200)+path)).timeout(Duration.ofSeconds(15));
        // 声明 JSON 请求体格式。
        if(body!=null)req.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        fixtureRequests.add(Map.of("method",method,"path",path,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(expected);return JSON.readTree(response.body());
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_enabled_health_"+n,"password",PASSWORD)))).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 封装健康状态的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> health(String name,String token,int status)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=health")).timeout(Duration.ofSeconds(20));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)request.header("Authorization","Bearer "+token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if(status==200) {
            // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
            // 保存当前计算值，供后续步骤读取、传递或核对本次业务结果。
            var value=data(response);for(String model:List.of("chat","embedding")) {
                // 核对 JSON 中的models / configuration，确认实际业务数据符合本场景的期望值。
                assertThat(value.path("models").path(model).path("configuration").asText()).isEqualTo("NOT_CONFIGURED");
                // 核对 JSON 中的models / probe状态，确认实际业务数据符合本场景的期望值。
                assertThat(value.path("models").path(model).path("probeStatus").asText()).isEqualTo("NOT_PROBED");
            }
        }
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","private-key","modelName","dimensions","queue_name","failedTasks",BUCKET,ACCESS,SECRET,"synthetic-private-health-index","bucket does not exist","exception","stackTrace","localhost:","127.0.0.1:","AccessDenied");return response;
    }
}
