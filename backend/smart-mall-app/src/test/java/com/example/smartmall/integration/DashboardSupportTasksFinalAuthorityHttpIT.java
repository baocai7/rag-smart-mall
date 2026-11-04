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
class DashboardSupportTasksFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboardSupportFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_support_tasks_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(120)
    void supportWorkAreaShowsActiveUserAndGuestMetadataWithoutPrivateContent() throws Exception {
        fixtures();List<String> tokens=new ArrayList<>();for(int n=1;n<=7;n++)tokens.add(login(n));String cs=tokens.getFirst();
        tasks("anonymous-denied",null,"metric=SUPPORT_ACTIVE",401);
        for(int n=1;n<=4;n++)tasks("other-work-role-denied-"+n,tokens.get(n),"metric=SUPPORT_ACTIVE",403);
        String forged=issuer.issue(938005,"synthetic-support-forged",List.of("PLATFORM_ADMIN","CUSTOMER_SERVICE")).value();
        tasks("signed-high-role-claim-denied",forged,"metric=SUPPORT_ACTIVE",403);
        var first=data(tasks("support-page-one",cs,"metric=SUPPORT_ACTIVE&size=2",200));
        assertThat(first.path("total").asLong()).isEqualTo(3);assertThat(ids(first)).containsExactly("938103","938102");
        var item=first.path("items").get(0);Set<String> fields=new HashSet<>();item.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id","resourceId","taskType","status","updatedAt","route");
        assertThat(item.path("resourceId").asText()).isEqualTo("938103");assertThat(item.path("route").asText()).isEqualTo("/cs/inbox");
        assertThat(item.path("taskType").asText()).isEqualTo("SUPPORT_CONVERSATION");
        assertThat(item.path("updatedAt").asText()).startsWith("2026-10-24T00:00:00.123");
        var second=data(tasks("support-page-two-other-user",cs,"metric=SUPPORT_ACTIVE&page=2&size=2",200));assertThat(ids(second)).containsExactly("938101");
        var beyond=data(tasks("support-beyond-last-page",cs,"metric=SUPPORT_ACTIVE&page=3&size=2",200));assertThat(beyond.path("total").asLong()).isEqualTo(3);assertThat(ids(beyond)).isEmpty();
        assertThat(countView(cs)).containsEntry("SUPPORT_ACTIVE",3L);
        tasks("explicit-admin-customer-service-work-roles",tokens.get(5),"metric=SUPPORT_ACTIVE",200);
        tasks("support-cannot-read-platform-work-area",cs,"metric=PLATFORM_ALERTS",403);
        for(String invalid:List.of("metric=SUPPORT_ACTIVE&page=0","metric=SUPPORT_ACTIVE&page=201","metric=SUPPORT_ACTIVE&size=51","metric=SUPPORT_ACTIVE&page=01","metric=SUPPORT_ACTIVE&status=CLOSED","metric=SUPPORT_ACTIVE&warehouseId=1","metric=SUPPORT_ACTIVE&userId=938005","metric=SUPPORT_ACTIVE&ownerId=938005","metric=SUPPORT_ACTIVE&guestKey=synthetic","metric=SUPPORT_ACTIVE&intent=ORDER","metric=SUPPORT_ACTIVE&metric=CATALOG_REVIEW","metric=SUPPORT_ACTIVE&view=tasks"))tasks("strict-query-"+observations.size(),cs,invalid,400);
        var max=data(tasks("maximum-bounded-page",cs,"metric=SUPPORT_ACTIVE&page=200&size=50",200));assertThat(max.path("total").asLong()).isEqualTo(3);assertThat(ids(max)).isEmpty();
        String limited=tokens.get(6);tasks("read-permission-present",limited,"metric=SUPPORT_ACTIVE",200);
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 938007)).isEqualTo(1);rbac.invalidate(938007);
        try {tasks("same-jwt-actor-role-revoked",limited,"metric=SUPPORT_ACTIVE",403);}
        finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER_SERVICE'", 938007);rbac.invalidate(938007);}
        tasks("same-jwt-actor-role-restored",limited,"metric=SUPPORT_ACTIVE",200);
        // Actual JDBC results with an injected SQL wait between count and page prove fixed expiry time.
        jdbc.update("INSERT INTO ai_chat_session(id,session_no,user_id,title,status,expires_at,last_message_at) VALUES (938109,?,938005,'synthetic-private-boundary','ACTIVE',DATE_ADD(UTC_TIMESTAMP(3),INTERVAL 1 SECOND),'2026-10-24 00:00:00.123')",no(938109));
        JdbcTemplate delayed=new JdbcTemplate(pool) {
            @Override public <T> T queryForObject(String sql,Class<T> type,Object... args) {
                T result=super.queryForObject(sql,type,args);
                if(sql.startsWith("SELECT COUNT(*) FROM ai_chat_session"))super.queryForObject("SELECT SLEEP(2)",Integer.class);
                return result;
            }
        };
        var tx=new org.springframework.transaction.support.TransactionTemplate(transactions);tx.setReadOnly(true);tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        var snapshot=tx.execute(status->new com.example.smartmall.admin.infrastructure.JdbcDashboardTaskRepository(delayed).findPage(new com.example.smartmall.admin.domain.DashboardTaskQuery(com.example.smartmall.admin.domain.DashboardMetric.SUPPORT_ACTIVE,1,50)));
        assertThat(snapshot).isNotNull();assertThat(snapshot.total()).isEqualTo(4);assertThat(snapshot.items()).hasSize(4);assertThat(snapshot.items()).extracting(com.example.smartmall.admin.domain.DashboardTaskRepository.Row::id).contains("938109");
        assertThat(jdbc.queryForObject("SELECT expires_at<=UTC_TIMESTAMP(3) FROM ai_chat_session WHERE id=938109",Boolean.class)).isTrue();
        var afterExpiry=data(tasks("new-request-excludes-expired-boundary",cs,"metric=SUPPORT_ACTIVE",200));assertThat(afterExpiry.path("total").asLong()).isEqualTo(3);assertThat(ids(afterExpiry)).doesNotContain("938109");
        jdbc.update("UPDATE ai_chat_session SET status='CLOSED' WHERE id=938103");
        var after=data(tasks("closed-guest-fixture-disappears",cs,"metric=SUPPORT_ACTIVE",200));assertThat(after.path("total").asLong()).isEqualTo(2);assertThat(ids(after)).containsExactly("938102","938101");
        assertThat(countView(cs)).containsEntry("SUPPORT_ACTIVE",2L);
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("warm-authorization-query-db-failure",cs,"metric=SUPPORT_ACTIVE",503);}
        tasks("query-db-recovery",cs,"metric=SUPPORT_ACTIVE",200);
        String cold=issuer.issue(938008,"synthetic-support-cold",List.of("PLATFORM_ADMIN")).value();
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("cold-authorization-db-failure",cold,"metric=SUPPORT_ACTIVE",503);}
        tasks("cold-authorization-db-recovery",cold,"metric=SUPPORT_ACTIVE",200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cs_ticket",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-support-tasks-actor-final-authority-output","target/gates/dashboard-support-tasks-actor-final-authority.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("initialActiveSessions",3,"twoUserOwnersAndGuest",true,"privateFieldsNotSelected",true,"stableTieBreak",true,"countListPredicateAgreement",true,"sameJwtExplicitCacheInvalidation",true,"dbFailureStatus",503,"chatMessageRowsUnchanged",1,"ticketRows",0,"expiryBoundary",Map.of("scope","Direct repository with real JDBC and REPEATABLE_READ; injected SELECT SLEEP(2) after count, not an HTTP sample","snapshotCountAndRows",4,"nextHttpTotal",3)),
                "scope","Real local HTTP/login/JWT/RBAC with isolated MySQL/Redis; production metadata query and explicit synthetic permission/status fixtures",
                "limitations","Preserved passing dependency baseline; expiry delay is direct repository verification; no current root compile, raw conversation access, ticket takeover, UI or system acceptance"));
    }
    String no(long id){return "00000000000000000000"+id;}
    void fixtures() {
        String[] roles={"CUSTOMER_SERVICE","PRODUCT_OPERATOR","PLATFORM_ADMIN","FULFILLMENT_OPERATOR","CUSTOMER","CUSTOMER_SERVICE","CUSTOMER_SERVICE","CUSTOMER_SERVICE","CUSTOMER"};
        for(int n=1;n<=9;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic support','ACTIVE')",938000+n,"dashboard_support_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",938000+n,roles[n-1]);
        }
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 938006,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        for(int n=1;n<=7;n++)jdbc.update("INSERT INTO ai_chat_session(id,session_no,user_id,title,status,last_message_at) VALUES (?,?,?,'synthetic-private-title-13800138000',?,'2026-10-24 00:00:00.123')",938100+n,no(938100+n),n==2?938009L:938005L,n==4?"CLOSED":n==5?"DELETED":"ACTIVE");
        jdbc.update("UPDATE ai_chat_session SET user_id=NULL,guest_key_hash=UNHEX(SHA2('synthetic-private-guest',256)),expires_at=DATE_ADD(UTC_TIMESTAMP(3),INTERVAL 1 HOUR),ai_paused=1 WHERE id=938103");
        jdbc.update("UPDATE ai_chat_session SET deleted_at=UTC_TIMESTAMP(3) WHERE id=938106");
        jdbc.update("UPDATE ai_chat_session SET expires_at=DATE_SUB(UTC_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=938107");
        jdbc.update("INSERT INTO ai_chat_message(id,message_no,session_id,sequence_no,sender_type,content,content_hash) VALUES (938201,?,938101,1,'USER','synthetic-private-content',UNHEX(SHA2('synthetic-private-content',256)))",no(938201));
    }
    Map<String,Long> countView(String token)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard")).header("Authorization","Bearer "+token).GET().build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","count-and-list-predicates-agree","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        Map<String,Long> result=new HashMap<>();for(var item:data(response).path("metrics"))result.put(item.path("code").asText(),item.path("count").asLong());return result;
    }
    List<String> ids(JsonNode data){List<String> result=new ArrayList<>();for(var item:data.path("items"))result.add(item.path("id").asText());return result;}
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_support_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> tasks(String name,String token,String query,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=tasks"+(query.isEmpty()?"":"&"+query))).timeout(Duration.ofSeconds(10));if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain("synthetic-private","credential=","error_message","job_no","created_by","source_code","title","summary","acknowledgedBy","userId","guest_key_hash","content","13800138000","jdbc:");return response;
    }
}
