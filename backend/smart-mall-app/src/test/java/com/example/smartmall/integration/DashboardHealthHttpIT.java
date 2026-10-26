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
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class DashboardHealthHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_health_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired HikariDataSource pool;
    @Autowired AccessTokenIssuer issuer;
    @Autowired ModelCallBudgetStatusPort budget;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(90)
    void databaseRolesRealDependencyProbesAndUnprobedModelsRemainDistinct() throws Exception {
        String[] roles={"PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER","CUSTOMER_SERVICE"};
        for(int n=1;n<=4;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic health','ACTIVE')",934000+n,"dashboard_health_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",934000+n,roles[n-1]);
        }
        // Isolated fixture: permission alone is insufficient without the platform work role.
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='health:read' WHERE r.role_code='CUSTOMER_SERVICE'");
        List<String> tokens=new ArrayList<>();for(int n=1;n<=4;n++)tokens.add(login(n));String admin=tokens.getFirst();
        health("anonymous-denied",null,401);
        health("operator-denied",tokens.get(1),403);
        health("customer-denied",tokens.get(2),403);
        health("permission-without-work-role-denied",tokens.get(3),403);
        String forged=issuer.issue(934003,"synthetic-health-forged",List.of("PLATFORM_ADMIN")).value();
        health("signed-role-claim-cannot-expand-access",forged,403);
        var countsRequest=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard"))
                .header("Authorization","Bearer "+admin).GET().build();
        var counts=http.send(countsRequest,HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case","default-dashboard-counts-still-selected","status",counts.statusCode()));
        assertThat(counts.statusCode()).isEqualTo(200);assertThat(data(counts).has("metrics")).isTrue();
        assertThat(data(counts).has("infrastructure")).isFalse();
        var first=data(health("real-healthy-db-redis-unknown-disabled-dependencies",admin,200));
        assertThat(first.path("infrastructure").path("database").asText()).isEqualTo("UP");
        assertThat(first.path("infrastructure").path("redis").asText()).isEqualTo("UP");
        assertThat(first.path("infrastructure").path("search").asText()).isEqualTo("UNKNOWN");
        assertThat(first.path("infrastructure").path("objectStorage").asText()).isEqualTo("UNKNOWN");
        assertThat(first.path("status").asText()).isEqualTo("UNKNOWN");assertThat(first.path("degraded").asBoolean()).isTrue();
        for(String model:List.of("chat","embedding")) {
            assertThat(first.path("models").path(model).path("configuration").asText()).isEqualTo("NOT_CONFIGURED");
            assertThat(first.path("models").path(model).path("probeStatus").asText()).isEqualTo("NOT_PROBED");
        }
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            var down=data(health("redis-pause-real-health-down",admin,200));
            assertThat(down.path("infrastructure").path("redis").asText()).isEqualTo("DOWN");assertThat(down.path("status").asText()).isEqualTo("DOWN");
        } finally { docker.unpauseContainerCmd(REDIS.getContainerId()).exec(); }
        assertThat(data(health("redis-probe-recovered",admin,200)).path("infrastructure").path("redis").asText()).isEqualTo("UP");
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            var down=data(health("mysql-pool-probe-down",admin,200));
            assertThat(down.path("infrastructure").path("database").asText()).isEqualTo("DOWN");assertThat(down.path("status").asText()).isEqualTo("DOWN");
        }
        assertThat(data(health("database-probe-recovered",admin,200)).path("infrastructure").path("database").asText()).isEqualTo("UP");
        assertThat(budget.snapshot().chatUsed()).isZero();assertThat(budget.snapshot().embeddingUsed()).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-health-output","target/gates/dashboard-health.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("databaseProbeBaseline","UP","redisProbeBaseline","UP","pausedRedisProbe","DOWN","saturatedDatabaseProbe","DOWN","disabledSearchAndStorage","UNKNOWN","chatBudgetUsed",0,"embeddingBudgetUsed",0,"modelProbeStatus","NOT_PROBED"),
                "scope","Real HTTP/login/JWT/current DB roles and permissions, production Actuator adapter, isolated MySQL/Redis probes and recovery",
                "limitations","B01 health projection only; ES/MinIO disabled and remain UNKNOWN, models deliberately not configured or probed, no business capacity, model/provider quality, UI or system gate acceptance"));
    }
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_health_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> health(String name,String token,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=health")).timeout(Duration.ofSeconds(10));
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","private-key","modelName","dimensions","queue_name","failedTasks");return response;
    }
}
