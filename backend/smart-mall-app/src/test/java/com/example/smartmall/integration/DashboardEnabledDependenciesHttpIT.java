package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.*;
import org.testcontainers.DockerClientFactory;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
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
class DashboardEnabledDependenciesHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String BUCKET="synthetic-private-health-bucket",ACCESS="synthetic-health-access",SECRET="synthetic-health-secret";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("dashboard_enabled_health_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withImagePullPolicy(name->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET)
            .withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);
        r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired io.minio.MinioClient minio;
    @Autowired AccessTokenIssuer issuer;
    @Autowired ModelCallBudgetStatusPort budget;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();
    final List<Map<String,Object>> fixtureRequests=new ArrayList<>();

    @Test @Timeout(180)
    void enabledSearchAndObjectStorageReflectRealFaultsAndRecoveryWithoutLeakingDetails() throws Exception {
        String[] roles={"PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER"};
        for(int n=1;n<=3;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic enabled health','ACTIVE')",940000+n,"dashboard_enabled_health_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",940000+n,roles[n-1]);
        }
        String admin=login(1),operator=login(2),customer=login(3);
        health("anonymous-denied",null,401);health("product-role-denied",operator,403);health("customer-denied",customer,403);
        health("signed-high-role-claim-denied",issuer.issue(940003,"synthetic-forged-health",List.of("PLATFORM_ADMIN")).value(),403);
        var missing=data(health("enabled-minio-missing-bucket-is-down",admin,200));assertThat(missing.path("infrastructure").path("objectStorage").asText()).isEqualTo("DOWN");assertThat(missing.path("status").asText()).isEqualTo("DOWN");
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        allUp(data(health("all-four-infrastructure-probes-up",admin,200)));
        es("PUT","/_cluster/settings","{\"persistent\":{\"cluster.routing.allocation.enable\":\"none\"}}",200);
        try {
            es("PUT","/synthetic-private-health-index?wait_for_active_shards=0","{\"settings\":{\"number_of_shards\":1,\"number_of_replicas\":0}}",200);
            assertThat(es("GET","/_cluster/health",null,200).path("status").asText()).isEqualTo("red");
            var red=data(health("red-es-cluster-is-out-of-service-not-healthy-http-200",admin,200));assertThat(red.path("infrastructure").path("search").asText()).isEqualTo("OUT_OF_SERVICE");assertThat(red.path("status").asText()).isEqualTo("OUT_OF_SERVICE");
        } finally {es("PUT","/_cluster/settings","{\"persistent\":{\"cluster.routing.allocation.enable\":\"all\"}}",200);}
        assertThat(es("GET","/_cluster/health?wait_for_status=green&timeout=10s",null,200).path("status").asText()).isEqualTo("green");
        allUp(data(health("red-cluster-allocation-recovered",admin,200)));
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        try {var down=data(health("paused-es-transport-is-down",admin,200));assertThat(down.path("infrastructure").path("search").asText()).isEqualTo("DOWN");assertThat(down.path("status").asText()).isEqualTo("DOWN");health("denied-role-during-es-outage",customer,403);}
        finally {docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        allUp(data(health("es-transport-recovered",admin,200)));
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        try {var down=data(health("paused-minio-is-down",admin,200));assertThat(down.path("infrastructure").path("objectStorage").asText()).isEqualTo("DOWN");assertThat(down.path("status").asText()).isEqualTo("DOWN");}
        finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        allUp(data(health("minio-transport-recovered",admin,200)));
        assertThat(minio.listBuckets()).extracting(io.minio.messages.Bucket::name).containsExactly(BUCKET);
        assertThat(minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build()).iterator().hasNext()).isFalse();
        assertThat(es("GET","/synthetic-private-health-index/_count",null,200).path("count").asLong()).isZero();
        assertThat(budget.snapshot().chatUsed()).isZero();assertThat(budget.snapshot().embeddingUsed()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-enabled-health-output","target/gates/dashboard-enabled-health.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"fixtureRequests",fixtureRequests,
                "facts",Map.of("enabledInfrastructureBaseline","UP","missingBucket","DOWN","redEsCluster","OUT_OF_SERVICE","pausedEs","DOWN","pausedMinio","DOWN","recovery","UP","modelProbeStatus","NOT_PROBED","chatAndEmbeddingUsed",0,"bucketObjectCount",0,"indexDocumentCount",0),
                "scope","Actual local HTTP/login/database RBAC, production Actuator/ES/MinIO clients and isolated MySQL/Redis/ES/MinIO; no mocked health indicators",
                "limitations","Preserved dependency compatibility baseline, synthetic empty bucket/index and configuration, not current-root build, provider quality, search data quality, uploads, capacity or system acceptance"));
    }
    void allUp(JsonNode value) {
        assertThat(value.path("status").asText()).isEqualTo("UP");assertThat(value.path("applicationStatus").asText()).isEqualTo("UP");
        assertThat(value.path("infrastructure").size()).isEqualTo(4);value.path("infrastructure").forEach(s->assertThat(s.asText()).isEqualTo("UP"));
        assertThat(value.path("degraded").asBoolean()).isTrue(); // Models are explicitly not configured.
    }
    JsonNode es(String method,String path,String body,int expected)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://"+ES.getHost()+":"+ES.getMappedPort(9200)+path)).timeout(Duration.ofSeconds(15));
        if(body!=null)req.header("Content-Type","application/json");
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        fixtureRequests.add(Map.of("method",method,"path",path,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(expected);return JSON.readTree(response.body());
    }
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_enabled_health_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> health(String name,String token,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=health")).timeout(Duration.ofSeconds(20));
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200) {
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
            var value=data(response);for(String model:List.of("chat","embedding")) {
                assertThat(value.path("models").path(model).path("configuration").asText()).isEqualTo("NOT_CONFIGURED");
                assertThat(value.path("models").path(model).path("probeStatus").asText()).isEqualTo("NOT_PROBED");
            }
        }
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","private-key","modelName","dimensions","queue_name","failedTasks",BUCKET,ACCESS,SECRET,"synthetic-private-health-index","bucket does not exist","exception","stackTrace","localhost:","127.0.0.1:","AccessDenied");return response;
    }
}
