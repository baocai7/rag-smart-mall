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
class DashboardProductTasksFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboardProductFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_product_tasks_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    void productOperationsTaskPagesMatchCountsAndFailClosedOnRevokedPermissionOrDatabaseFailure() throws Exception {
        fixtures();List<String> tokens=new ArrayList<>();for(int n=1;n<=7;n++)tokens.add(login(n));String product=tokens.getFirst();
        tasks("anonymous-denied",null,"metric=CATALOG_REVIEW",401);
        tasks("support-cannot-read-product-tasks",tokens.get(1),"metric=CATALOG_REVIEW",403);
        tasks("fulfillment-cannot-read-product-tasks",tokens.get(2),"metric=CATALOG_REVIEW",403);
        tasks("admin-without-product-work-role-denied",tokens.get(3),"metric=CATALOG_REVIEW",403);
        tasks("customer-denied",tokens.get(4),"metric=CATALOG_REVIEW",403);
        String forged=issuer.issue(936005,"synthetic-tasks-forged",List.of("PLATFORM_ADMIN","PRODUCT_OPERATOR")).value();
        tasks("signed-high-role-claim-denied",forged,"metric=CATALOG_REVIEW",403);
        var page=data(tasks("review-page-one",product,"metric=CATALOG_REVIEW&page=1&size=2",200));
        assertThat(page.path("total").asLong()).isEqualTo(3);assertThat(ids(page)).containsExactly("936103","936102");
        assertThat(page.path("items").get(0).path("route").asText()).isEqualTo("/catalog/products/936103");
        assertThat(page.path("items").get(0).has("errorCode")).isFalse();
        var second=data(tasks("review-page-two",product,"metric=CATALOG_REVIEW&page=2&size=2",200));assertThat(ids(second)).containsExactly("936101");
        var beyond=data(tasks("beyond-last-page-preserves-total",product,"metric=CATALOG_REVIEW&page=3&size=2",200));assertThat(beyond.path("total").asLong()).isEqualTo(3);assertThat(ids(beyond)).isEmpty();
        var productFailures=data(tasks("product-failure-page-one",product,"metric=PRODUCT_INDEX_FAILURES&size=1",200));
        assertThat(productFailures.path("total").asLong()).isEqualTo(2);assertThat(ids(productFailures)).containsExactly("936302");
        assertThat(productFailures.path("items").get(0).path("resourceId").asText()).isEqualTo("936104");
        assertThat(productFailures.path("items").get(0).path("errorCode").asText()).isEqualTo("INDEX_JOB_FAILED");
        var productSecond=data(tasks("product-failure-page-two",product,"metric=PRODUCT_INDEX_FAILURES&page=2&size=1",200));
        assertThat(ids(productSecond)).containsExactly("936301");assertThat(productSecond.path("items").get(0).path("errorCode").asText()).isEqualTo("INDEX_UNAVAILABLE");
        var knowledge=data(tasks("knowledge-failures-only",product,"metric=KNOWLEDGE_INDEX_FAILURES",200));
        assertThat(knowledge.path("total").asLong()).isEqualTo(2);assertThat(ids(knowledge)).containsExactly("936307","936306");
        assertThat(knowledge.path("items").get(1).path("errorCode").asText()).isEqualTo("EMBEDDING_UNAVAILABLE");
        tasks("explicit-admin-product-combined-role",tokens.get(5),"metric=CATALOG_REVIEW",200);
        var counts=countView(product);assertThat(counts).containsEntry("CATALOG_REVIEW",3L).containsEntry("PRODUCT_INDEX_FAILURES",2L).containsEntry("KNOWLEDGE_INDEX_FAILURES",2L);
        for(String invalid:List.of("","metric=UNSUPPORTED","metric=CATALOG_REVIEW%27%20OR%201%3D1","metric=CATALOG_REVIEW&page=0","metric=CATALOG_REVIEW&page=201","metric=CATALOG_REVIEW&size=51","metric=CATALOG_REVIEW&size=0","metric=CATALOG_REVIEW&page=1.5","metric=CATALOG_REVIEW&page=01","metric=CATALOG_REVIEW&metric=PRODUCT_INDEX_FAILURES","metric=CATALOG_REVIEW&warehouseId=999","metric=CATALOG_REVIEW&userId=936006","metric=CATALOG_REVIEW&status=DRAFT","metric=CATALOG_REVIEW&view=tasks")) {
            tasks("strict-query-"+observations.size(),product,invalid,400);
        }
        var max=data(tasks("maximum-bounded-page",product,"metric=CATALOG_REVIEW&page=200&size=50",200));assertThat(max.path("total").asLong()).isEqualTo(3);assertThat(ids(max)).isEmpty();
        String limited=tokens.get(6);tasks("index-permission-before-change",limited,"metric=PRODUCT_INDEX_FAILURES",200);
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 936007)).isEqualTo(1);rbac.invalidate(936007);
        try {
            tasks("same-jwt-actor-role-revoked-catalog",limited,"metric=CATALOG_REVIEW",403);
            tasks("same-jwt-actor-role-revoked-product-index",limited,"metric=PRODUCT_INDEX_FAILURES",403);
            tasks("same-jwt-actor-role-revoked-knowledge-index",limited,"metric=KNOWLEDGE_INDEX_FAILURES",403);
        } finally {
            jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'", 936007);rbac.invalidate(936007);
        }
        tasks("same-jwt-actor-role-restored",limited,"metric=PRODUCT_INDEX_FAILURES",200);
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            var unavailable=tasks("warm-authorization-query-db-failure-is-503",product,"metric=CATALOG_REVIEW",503);assertThat(data(unavailable).has("items")).isFalse();
        }
        tasks("query-db-recovery",product,"metric=CATALOG_REVIEW",200);
        String cold=issuer.issue(936008,"synthetic-tasks-cold",List.of("PLATFORM_ADMIN")).value();
        try(var one=pool.getConnection();var two=pool.getConnection()) { tasks("cold-authorization-db-failure-is-503",cold,"metric=CATALOG_REVIEW",503); }
        tasks("cold-authorization-db-recovery",cold,"metric=CATALOG_REVIEW",200);
        var shortcutRequest=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=shortcuts")).header("Authorization","Bearer "+product).GET().build();
        var shortcut=http.send(shortcutRequest,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","shortcut-view-unaffected","status",shortcut.statusCode()));assertThat(shortcut.statusCode()).isEqualTo(200);assertThat(data(shortcut).has("metric")).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-product-tasks-actor-final-authority-output","target/gates/dashboard-product-tasks-actor-final-authority.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("reviewTotal",3,"productFailureTotal",2,"knowledgeFailureTotal",2,"countListPredicateAgreement",true,"stableTieBreak",true,"permissionChangeSameJwt",true,"unknownErrorCode","INDEX_JOB_FAILED","warmAndColdDbFailureStatus",503,"chatMessageRows",0),
                "scope","Real HTTP/login/JWT/RBAC, actual MySQL count and page projections with repeatable-read transaction, Redis authorization cache and synthetic permission-change fixture",
                "limitations","Product operations only; no support/fulfillment/platform task detail, business action or retry execution, frontend integration, capacity or full system gate acceptance"));
    }
    void fixtures() {
        String[] roles={"PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PRODUCT_OPERATOR","PRODUCT_OPERATOR"};
        for(int n=1;n<=8;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic tasks','ACTIVE')",936000+n,"dashboard_tasks_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",936000+n,roles[n-1]);
        }
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 936006,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (936100,'TASKS-C','Synthetic tasks')");
        for(long id=936101;id<=936106;id++)jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,deleted_at,created_by,updated_by,updated_at) VALUES (?,?,936100,'synthetic-private-product',?,?,936001,936001,'2026-10-24 00:00:00.123')",
                id,"TASKS-P-"+id,id<=936104?"PENDING_REVIEW":id==936105?"DRAFT":"ON_SALE",id==936104?java.sql.Timestamp.valueOf("2026-10-24 00:00:00"):null);
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by) VALUES (936201,'TASKS-K','MANUAL','synthetic-private-source','ENABLED',936001)");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status) VALUES (936202,936201,1,'synthetic-private-content',UNHEX(SHA2('synthetic',256)),'UPLOADED')");
        String[] types={"PRODUCT_UPSERT","PRODUCT_DELETE","PRODUCT_UPSERT","PRODUCT_DELETE","PRODUCT_UPSERT","KNOWLEDGE_INDEX","KNOWLEDGE_DELETE","KNOWLEDGE_INDEX","KNOWLEDGE_INDEX","FULL_REBUILD"};
        String[] states={"FAILED","FAILED","RETRY_WAIT","SUCCEEDED","CANCELLED","FAILED","FAILED","RETRY_WAIT","SUCCEEDED","FAILED"};
        for(int n=0;n<types.length;n++) {
            boolean product=types[n].startsWith("PRODUCT_");boolean knowledge=types[n].startsWith("KNOWLEDGE_");
            String error=n==0?"INDEX_UNAVAILABLE":n==5?"EMBEDDING_UNAVAILABLE":"credential=synthetic-private-error";
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,knowledge_version_id,status,error_code,error_message,updated_at) VALUES (?,?,UNHEX(SHA2(?,256)),?,?,?,?,?,?,'2026-10-24 00:00:00.123')",
                    936301+n,"TASKS-J-"+n,"tasks-job-"+n,types[n],product?(n==1?936104L:936101L):null,knowledge?936202L:null,states[n],error,"synthetic-private-upstream-body");
        }
    }
    Map<String,Long> countView(String token)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard")).header("Authorization","Bearer "+token).GET().build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","count-and-list-predicates-agree","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        Map<String,Long> result=new HashMap<>();for(var item:data(response).path("metrics"))result.put(item.path("code").asText(),item.path("count").asLong());return result;
    }
    List<String> ids(JsonNode data){List<String> result=new ArrayList<>();for(var item:data.path("items"))result.add(item.path("id").asText());return result;}
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_tasks_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> tasks(String name,String token,String query,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=tasks"+(query.isEmpty()?"":"&"+query))).timeout(Duration.ofSeconds(10));if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain("synthetic-private","credential=","error_message","job_no","created_by","source_code","title","jdbc:");return response;
    }
}
