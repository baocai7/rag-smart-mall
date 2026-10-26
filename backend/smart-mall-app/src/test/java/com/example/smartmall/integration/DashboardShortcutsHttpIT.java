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
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=",
        "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class DashboardShortcutsHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_shortcuts_it").withUsername("test").withPassword("synthetic-test");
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
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(90)
    void currentDatabaseRolesStableUnionAndRevocationDriveOnlyFixedShortcuts() throws Exception {
        String[] roles={"PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PRODUCT_OPERATOR","PRODUCT_OPERATOR"};
        for(int n=1;n<=8;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic shortcut','ACTIVE')",935000+n,"dashboard_shortcuts_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",935000+n,roles[n-1]);
        }
        for(String role:List.of("CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN"))jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 935006,id FROM sys_role WHERE role_code=?",role);
        List<String> tokens=new ArrayList<>();for(int n=1;n<=7;n++)tokens.add(login(n));
        shortcuts("anonymous-denied",null,"",401);
        shortcuts("customer-denied",tokens.get(4),"",403);
        assertCodes("product",tokens.get(0),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        assertCodes("support",tokens.get(1),"SUPPORT_CONVERSATIONS","FAQ_REVIEW");
        assertCodes("fulfillment",tokens.get(2),"FULFILLMENT_QUEUE","INVENTORY_ADJUSTMENTS");
        assertCodes("single-admin-does-not-borrow-other-work-roles",tokens.get(3),"PLATFORM_HEALTH","AUDIT_LOGS","RBAC_ASSIGNMENTS");
        var combined=assertCodes("multi-role-unique-union",tokens.get(5),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS","SUPPORT_CONVERSATIONS","FAQ_REVIEW","FULFILLMENT_QUEUE","INVENTORY_ADJUSTMENTS","PLATFORM_HEALTH","AUDIT_LOGS","RBAC_ASSIGNMENTS");
        Set<String> routes=new TreeSet<>();for(var item:data(combined).path("items"))routes.add(item.path("route").asText());assertThat(routes).hasSize(11);
        String forged=issuer.issue(935005,"synthetic-shortcut-forged",List.of("PLATFORM_ADMIN","PRODUCT_OPERATOR")).value();
        shortcuts("signed-high-role-claim-cannot-expand",forged,"",403);
        shortcuts("client-role-is-not-accepted",tokens.get(0),"&role=PLATFORM_ADMIN",400);
        shortcuts("client-user-scope-is-not-accepted",tokens.get(0),"&userId=935006",400);
        shortcuts("client-warehouse-scope-is-not-accepted",tokens.get(2),"&warehouseId=999",400);
        shortcuts("duplicate-view-is-not-accepted",tokens.get(0),"&view=shortcuts",400);
        assertCodes("target-before-revocation",tokens.get(6),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        replaceRoles("revoke-via-real-role-api",tokens.get(3),List.of("CUSTOMER"));
        shortcuts("same-jwt-after-revocation",tokens.get(6),"",403);
        replaceRoles("restore-via-real-role-api",tokens.get(3),List.of("PRODUCT_OPERATOR"));
        assertCodes("same-jwt-after-restoration",tokens.get(6),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        String cold=issuer.issue(935008,"synthetic-shortcut-cold",List.of("PLATFORM_ADMIN")).value();
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            shortcuts("cold-role-lookup-db-failure-is-503",cold,"",503);
        }
        assertCodes("authorization-db-recovered",cold,"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard"))
                .header("Authorization","Bearer "+tokens.get(3)).GET().build();
        var counts=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","default-count-view-still-selected","status",counts.statusCode()));
        assertThat(counts.statusCode()).isEqualTo(200);assertThat(data(counts).has("metrics")).isTrue();assertThat(data(counts).has("items")).isFalse();
        var healthRequest=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=health"))
                .header("Authorization","Bearer "+tokens.get(3)).GET().build();
        var health=http.send(healthRequest,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","health-view-still-selected","status",health.statusCode()));
        assertThat(health.statusCode()).isEqualTo(200);assertThat(data(health).has("infrastructure")).isTrue();assertThat(data(health).has("items")).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-shortcuts-output","target/gates/dashboard-shortcuts.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"routes",routes,
                "facts",Map.of("catalogLinks",4,"supportLinks",2,"fulfillmentLinks",2,"platformLinks",3,"combinedUniqueLinks",11,"sameJwtRevocationAndRestore",true,"coldAuthFailureStatus",503,"chatMessageRows",0),
                "scope","Real login/HTTP/JWT/database work roles and per-link permissions; existing synthetic role replacement API and cache invalidation; static local navigation only",
                "limitations","No frontend navigation/UI integration or business task details; returning a route does not authorize destination actions or widen warehouse scope; no P1 handoff/quality/MCP execution acceptance"));
    }
    void replaceRoles(String name,String token,List<String> roles)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/users/935007/roles"))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("roleCodes",roles)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(200);
    }
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_shortcuts_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> assertCodes(String name,String token,String... codes)throws Exception {
        var response=shortcuts(name,token,"",200);var values=new ArrayList<String>();for(var item:data(response).path("items"))values.add(item.path("code").asText());
        assertThat(values).as(name).containsExactly(codes);return response;
    }
    HttpResponse<String> shortcuts(String name,String token,String query,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=shortcuts"+query)).timeout(Duration.ofSeconds(10));
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200) {
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
            for(var item:data(response).path("items"))assertThat(item.path("route").asText()).startsWith("/").doesNotContain("//","?",":");
        }
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","warehouseId","userId","permissions","/cs/takeover","/cs/quality","/governance/mcp");return response;
    }
}
