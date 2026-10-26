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
class DashboardPlatformTasksHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_platform_tasks_it").withUsername("test").withPassword("synthetic-test");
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
    void platformAlertPagesRespectWorkRolePermissionsAndCurrentOpenState() throws Exception {
        fixtures();List<String> tokens=new ArrayList<>();for(int n=1;n<=7;n++)tokens.add(login(n));String admin=tokens.getFirst();
        tasks("anonymous-denied",null,"metric=PLATFORM_ALERTS",401);
        for(int n=1;n<=4;n++)tasks("other-work-role-denied-"+n,tokens.get(n),"metric=PLATFORM_ALERTS",403);
        String forged=issuer.issue(937005,"synthetic-alerts-forged",List.of("PLATFORM_ADMIN")).value();
        tasks("signed-high-role-claim-denied",forged,"metric=PLATFORM_ALERTS",403);
        var first=data(tasks("alert-page-one",admin,"metric=PLATFORM_ALERTS&size=2",200));
        assertThat(first.path("total").asLong()).isEqualTo(3);assertThat(ids(first)).containsExactly("937103","937102");
        var item=first.path("items").get(0);Set<String> fields=new HashSet<>();item.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id","resourceId","taskType","status","updatedAt","route");
        assertThat(item.path("resourceId").asText()).isEqualTo("937103");assertThat(item.path("route").asText()).isEqualTo("/governance/health");
        assertThat(item.path("taskType").asText()).isEqualTo("PLATFORM_ALERT");
        var second=data(tasks("alert-page-two",admin,"metric=PLATFORM_ALERTS&page=2&size=2",200));assertThat(ids(second)).containsExactly("937101");
        var beyond=data(tasks("alert-beyond-last-page",admin,"metric=PLATFORM_ALERTS&page=3&size=2",200));assertThat(beyond.path("total").asLong()).isEqualTo(3);assertThat(ids(beyond)).isEmpty();
        assertThat(countView(admin)).containsEntry("PLATFORM_ALERTS",3L);
        tasks("explicit-multiple-work-roles",tokens.get(5),"metric=PLATFORM_ALERTS",200);
        tasks("admin-cannot-read-product-work-area",admin,"metric=CATALOG_REVIEW",403);
        for(String invalid:List.of("metric=PLATFORM_ALERTS&page=0","metric=PLATFORM_ALERTS&page=201","metric=PLATFORM_ALERTS&size=51","metric=PLATFORM_ALERTS&page=01","metric=PLATFORM_ALERTS&status=CLOSED","metric=PLATFORM_ALERTS&warehouseId=1","metric=PLATFORM_ALERTS&userId=937006","metric=PLATFORM_ALERTS&metric=CATALOG_REVIEW","metric=PLATFORM_ALERTS&view=tasks"))tasks("strict-query-"+observations.size(),admin,invalid,400);
        var max=data(tasks("maximum-bounded-page",admin,"metric=PLATFORM_ALERTS&page=200&size=50",200));assertThat(max.path("total").asLong()).isEqualTo(3);assertThat(ids(max)).isEmpty();
        String limited=tokens.get(6);tasks("both-permissions-present",limited,"metric=PLATFORM_ALERTS",200);
        for(String permission:List.of("alert:manage","health:read")) {
            jdbc.update("UPDATE sys_permission SET permission_code=? WHERE permission_code=?","fixture:"+permission,permission);rbac.invalidate(937007);
            try {tasks("same-jwt-missing-"+permission,limited,"metric=PLATFORM_ALERTS",403);}
            finally {jdbc.update("UPDATE sys_permission SET permission_code=? WHERE permission_code=?",permission,"fixture:"+permission);rbac.invalidate(937007);}
            tasks("same-jwt-restored-"+permission,limited,"metric=PLATFORM_ALERTS",200);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_alert_event WHERE status IN ('OPEN','ACKNOWLEDGED')",Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_alert_event WHERE status='CLOSED'",Integer.class)).isEqualTo(1);
        // Synthetic status transition fixture; no acknowledgement or closure business action is claimed.
        jdbc.update("UPDATE ops_alert_event SET status='CLOSED',closed_at=UTC_TIMESTAMP(3) WHERE id=937103");
        var after=data(tasks("closed-fixture-disappears",admin,"metric=PLATFORM_ALERTS",200));assertThat(after.path("total").asLong()).isEqualTo(2);assertThat(ids(after)).containsExactly("937102","937101");
        assertThat(countView(admin)).containsEntry("PLATFORM_ALERTS",2L);
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("warm-authorization-query-db-failure",admin,"metric=PLATFORM_ALERTS",503);}
        tasks("query-db-recovery",admin,"metric=PLATFORM_ALERTS",200);
        String cold=issuer.issue(937008,"synthetic-alerts-cold",List.of("PLATFORM_ADMIN")).value();
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("cold-authorization-db-failure",cold,"metric=PLATFORM_ALERTS",503);}
        tasks("cold-authorization-db-recovery",cold,"metric=PLATFORM_ALERTS",200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-platform-tasks-output","target/gates/dashboard-platform-tasks.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("initialActiveAlerts",3,"closedExcluded",true,"stableTieBreak",true,"countListPredicateAgreement",true,"metadataFields",List.of("id","resourceId","taskType","status","updatedAt","route"),"bothPermissionsRequired",true,"sameJwtExplicitCacheInvalidation",true,"dbFailureStatus",503,"chatMessageRows",0),
                "scope","Real local HTTP/login/JWT/RBAC, isolated MySQL count/page and Redis authorization cache; explicit synthetic permission and closure fixtures",
                "limitations","Preserved passing dependency baseline; no current root compile, alert business action, production permission mutation, UI integration or full system acceptance"));
    }
    void fixtures() {
        String[] roles={"PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","CUSTOMER","PLATFORM_ADMIN","PLATFORM_ADMIN","PLATFORM_ADMIN"};
        for(int n=1;n<=8;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic alerts','ACTIVE')",937000+n,"dashboard_alerts_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",937000+n,roles[n-1]);
        }
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 937006,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        for(int n=1;n<=4;n++)jdbc.update("INSERT INTO ops_alert_event(id,alert_code,severity,component,status,trace_id,summary,updated_at) VALUES (?,'SYNTHETIC_ALERT','CRITICAL','MYSQL',?,'synthetic-private-trace','synthetic-private-summary credential=hidden','2026-10-24 00:00:00.123')",937100+n,n==4?"CLOSED":n==2?"ACKNOWLEDGED":"OPEN");
    }
    Map<String,Long> countView(String token)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard")).header("Authorization","Bearer "+token).GET().build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","count-and-list-predicates-agree","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        Map<String,Long> result=new HashMap<>();for(var item:data(response).path("metrics"))result.put(item.path("code").asText(),item.path("count").asLong());return result;
    }
    List<String> ids(JsonNode data){List<String> result=new ArrayList<>();for(var item:data.path("items"))result.add(item.path("id").asText());return result;}
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_alerts_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> tasks(String name,String token,String query,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=tasks"+(query.isEmpty()?"":"&"+query))).timeout(Duration.ofSeconds(10));if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain("synthetic-private","credential=","error_message","job_no","created_by","source_code","title","summary","acknowledgedBy","jdbc:");return response;
    }
}
