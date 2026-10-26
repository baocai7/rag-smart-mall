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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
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
class DashboardQueryContractHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_query_contract_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(120)
    void validViewsKeepTheirContractsAndMalformedQueriesAreRejected() throws Exception {
        for(int n=1;n<=2;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic dashboard query','ACTIVE')",941000+n,"dashboard_query_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",941000+n,n==1?"PLATFORM_ADMIN":"CUSTOMER");
        }
        String admin=login(1),customer=login(2);boolean diagnostic=Boolean.getBoolean("smartmall.gate.dashboard-query-diagnostic");
        List<String> valid=List.of("","view=health","view=shortcuts","view=tasks&metric=PLATFORM_ALERTS");
        for(String query:valid)call("valid-view",admin,query,200,diagnostic);
        List<String> invalid=List.of("view=unknown","view=","view=HEALTH","view=health&view=shortcuts","view=shortcuts&view=health","view=health&view=tasks&metric=PLATFORM_ALERTS","view=tasks&view=health&metric=PLATFORM_ALERTS","view=health&view=health","view=health&userId=941001","view=health&warehouseId=999","view=health&foo=bar","role=PLATFORM_ADMIN","metric=PLATFORM_ALERTS","page=1","view=shortcuts&role=PLATFORM_ADMIN","view=tasks&metric=PLATFORM_ALERTS&foo=x","%76iew=health&view=shortcuts","view%5B%5D=health","view=health&%75serId=941001");
        for(String query:invalid)call("malformed-query",admin,query,400,diagnostic);
        call("anonymous-valid",null,"view=health",401,diagnostic);call("anonymous-malformed",null,"view=unknown",401,diagnostic);
        for(String query:valid)call("customer-valid-view-denied",customer,query,403,diagnostic);
        String forged=issuer.issue(941002,"synthetic-query-forged",List.of("PLATFORM_ADMIN")).value();call("signed-high-role-claim-denied",forged,"view=health",403,diagnostic);
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-query-output","target/gates/dashboard-query.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"mode",diagnostic?"DIAGNOSTIC_NOT_ACCEPTANCE":"CONTRACT_ACCEPTANCE","requests",observations,"invalidCaseCount",invalid.size(),"scope","Actual HTTP/login/JWT/database role authorization; isolated MySQL/Redis; healthy ES/MinIO probes disabled","limitations","Dependency compatibility snapshot, not current root build or system acceptance; no task execution or raw private content"));
    }
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_query_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());assertThat(response.statusCode()).isEqualTo(200);observations.add(Map.of("case","login-"+n,"status",response.statusCode()));return JSON.readTree(response.body()).path("data").path("accessToken").asText();
    }
    void call(String name,String token,String query,int expected,boolean diagnostic)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard"+(query.isEmpty()?"":"?"+query))).timeout(Duration.ofSeconds(10));
        if(token!=null)req.header("Authorization","Bearer "+token);
        var response=http.send(req.GET().build(),HttpResponse.BodyHandlers.ofString());var json=JSON.readTree(response.body());
        observations.add(Map.of("case",name,"query",query,"expectedStatus",expected,"status",response.statusCode(),"code",json.path("code").asText()));
        if(!diagnostic) { assertThat(response.statusCode()).as(query+" "+response.body()).isEqualTo(expected);if(expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store"); }
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","private-key","password_hash","warehouse_code");
    }
}
