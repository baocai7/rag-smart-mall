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
class DashboardFulfillmentTasksFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboardFulfillFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withDatabaseName("dashboard_fulfillment_tasks_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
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
    @Autowired com.example.smartmall.admin.domain.DashboardRepository countProjection;
    @Autowired com.example.smartmall.admin.domain.DashboardTaskRepository taskProjection;
    @Autowired AccessTokenIssuer issuer;
    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(120)
    void fulfillmentGroupsFollowCurrentWarehouseAssignmentsAndExplicitCombinedRole() throws Exception {
        fixtures();List<String> tokens=new ArrayList<>();for(int n=1;n<=10;n++)tokens.add(login(n));String a=tokens.getFirst(),b=tokens.get(1),admin=tokens.get(5),moving=tokens.get(6);
        tasks("anonymous-denied",null,"metric=FULFILLMENT_WAITING",401);
        for(int n:List.of(2,3,4,9))tasks("other-work-role-denied-"+n,tokens.get(n),"metric=FULFILLMENT_WAITING",403);
        String forgedCustomer=issuer.issue(939005,"synthetic-fulfill-forged",List.of("PLATFORM_ADMIN","FULFILLMENT_OPERATOR")).value();
        tasks("customer-high-role-claim-denied",forgedCustomer,"metric=FULFILLMENT_WAITING",403);
        String forgedWorker=issuer.issue(939001,"synthetic-fulfill-forged-admin",List.of("PLATFORM_ADMIN","FULFILLMENT_OPERATOR")).value();
        var forged=data(tasks("worker-high-admin-claim-stays-in-current-warehouse",forgedWorker,"metric=FULFILLMENT_WAITING",200));assertThat(ids(forged)).containsExactly("939401:939101","939402:939101");
        var first=data(tasks("warehouse-a-oldest-first",a,"metric=FULFILLMENT_WAITING&size=1",200));assertThat(first.path("total").asLong()).isEqualTo(2);assertThat(ids(first)).containsExactly("939401:939101");
        var item=first.path("items").get(0);Set<String> fields=new HashSet<>();item.fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id","resourceId","taskType","status","updatedAt","route","warehouseId");
        assertThat(item.path("resourceId").asText()).isEqualTo("939401");assertThat(item.path("warehouseId").asText()).isEqualTo("939101");assertThat(item.path("route").asText()).isEqualTo("/fulfillment/queue");
        assertThat(item.path("taskType").asText()).isEqualTo("FULFILLMENT_GROUP");assertThat(item.path("updatedAt").asText()).startsWith("2026-10-24T00:00:00.123");
        var second=data(tasks("warehouse-a-page-two",a,"metric=FULFILLMENT_WAITING&page=2&size=1",200));assertThat(ids(second)).containsExactly("939402:939101");assertThat(second.path("items").get(0).path("status").asText()).isEqualTo("PICKING");
        var beyond=data(tasks("warehouse-a-beyond-last-page",a,"metric=FULFILLMENT_WAITING&page=3&size=1",200));assertThat(beyond.path("total").asLong()).isEqualTo(2);assertThat(ids(beyond)).isEmpty();
        var other=data(tasks("warehouse-b-does-not-see-a",b,"metric=FULFILLMENT_WAITING",200));assertThat(ids(other)).containsExactly("939401:939102","939403:939102");
        var global=data(tasks("explicit-admin-fulfillment-global-groups",admin,"metric=FULFILLMENT_WAITING",200));assertThat(global.path("total").asLong()).isEqualTo(4);assertThat(ids(global)).containsExactly("939401:939101","939401:939102","939402:939101","939403:939102");
        var noWarehouse=data(tasks("worker-with-no-current-warehouse",tokens.get(8),"metric=FULFILLMENT_WAITING",200));assertThat(noWarehouse.path("total").asLong()).isZero();assertThat(ids(noWarehouse)).isEmpty();
        assertThat(countView(a)).containsEntry("FULFILLMENT_WAITING",2L);assertThat(countView(b)).containsEntry("FULFILLMENT_WAITING",2L);assertThat(countView(admin)).containsEntry("FULFILLMENT_WAITING",4L);
        verifyWarmAdminScopeChanges(admin);
        for(String invalid:List.of("metric=FULFILLMENT_WAITING&page=0","metric=FULFILLMENT_WAITING&page=201","metric=FULFILLMENT_WAITING&size=51","metric=FULFILLMENT_WAITING&page=01","metric=FULFILLMENT_WAITING&status=PAID","metric=FULFILLMENT_WAITING&warehouseId=939102","metric=FULFILLMENT_WAITING&userId=939006","metric=FULFILLMENT_WAITING&role=PLATFORM_ADMIN","metric=FULFILLMENT_WAITING&allWarehouses=true","metric=FULFILLMENT_WAITING&metric=CATALOG_REVIEW","metric=FULFILLMENT_WAITING&view=tasks"))tasks("strict-query-"+observations.size(),a,invalid,400);
        var max=data(tasks("maximum-bounded-page",a,"metric=FULFILLMENT_WAITING&page=200&size=50",200));assertThat(max.path("total").asLong()).isEqualTo(2);assertThat(ids(max)).isEmpty();
        assertThat(ids(data(tasks("moving-worker-before-assignment-change",moving,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939101","939402:939101");
        jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=939102 WHERE user_id=939007 AND warehouse_id=939101");
        try {
            assertThat(ids(data(tasks("same-jwt-new-warehouse-without-cache-invalidation",moving,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939102","939403:939102");
            assertThat(countView(moving)).containsEntry("FULFILLMENT_WAITING",2L);
        } finally {jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=939101 WHERE user_id=939007 AND warehouse_id=939102");}
        assertThat(ids(data(tasks("same-jwt-assignment-restored",moving,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939101","939402:939101");
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 939007)).isEqualTo(1);rbac.invalidate(939007);
        try {tasks("same-jwt-actor-role-revoked",moving,"metric=FULFILLMENT_WAITING",403);}
        finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'", 939007);rbac.invalidate(939007);}
        tasks("same-jwt-actor-role-restored",moving,"metric=FULFILLMENT_WAITING",200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_shipment",Integer.class)).isEqualTo(1);
        jdbc.update("INSERT INTO mall_shipment(id,shipment_no,order_id,warehouse_id,status) VALUES (939802,'SYNTHETIC-CLAIM-A',939401,939101,'CREATED')");
        var after=data(tasks("claimed-fixture-disappears-only-from-a-group",a,"metric=FULFILLMENT_WAITING",200));assertThat(after.path("total").asLong()).isEqualTo(1);assertThat(ids(after)).containsExactly("939402:939101");
        assertThat(countView(a)).containsEntry("FULFILLMENT_WAITING",1L);assertThat(countView(admin)).containsEntry("FULFILLMENT_WAITING",3L);
        assertThat(ids(data(tasks("b-group-of-same-order-remains",b,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939102","939403:939102");
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("warm-authorization-query-db-failure",a,"metric=FULFILLMENT_WAITING",503);}
        tasks("query-db-recovery",a,"metric=FULFILLMENT_WAITING",200);
        String cold=issuer.issue(939008,"synthetic-fulfill-cold",List.of("PLATFORM_ADMIN")).value();
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("cold-authorization-db-failure",cold,"metric=FULFILLMENT_WAITING",503);}
        tasks("cold-authorization-db-recovery",cold,"metric=FULFILLMENT_WAITING",200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-fulfillment-tasks-actor-final-authority-output","target/gates/dashboard-fulfillment-tasks-actor-final-authority.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("initialWarehouseA",2,"initialWarehouseB",2,"initialCombinedAdmin",4,"afterClaimA",1,"afterClaimCombinedAdmin",3,"sameJwtAssignmentWithoutInvalidation",true,"splitOrderGroupIdsUnique",true,"privateFieldsNotSelected",true,"excludedFixtures",List.of("disabled warehouse","existing shipment","missing address snapshot","zero reserved sum","cancelled","unpaid","missing paid_at"),"dbFailureStatus",503),
                "scope","Real local HTTP/login/JWT/RBAC, actual MySQL warehouse scope/count/page and Redis; isolated synthetic permission, assignment and shipment fixtures",
                "limitations","Preserved compatibility dependency baseline; fixtures are not actual warehouse-management or shipment-claim API acceptance. No current-root build, shipping action, PII decryption, UI or system gate acceptance"));
    }
    void verifyWarmAdminScopeChanges(String token) throws Exception {
        assertThat(rbac.findActiveAuthorization(939006).orElseThrow().roles()).contains("PLATFORM_ADMIN");
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (939006,939101)");
        try {
            var scopedQuery=new com.example.smartmall.admin.domain.DashboardTaskQuery(
                    com.example.smartmall.admin.domain.DashboardMetric.FULFILLMENT_WAITING,1,10);
            assertThat(taskProjection.findFulfillmentPage(scopedQuery,939006,false).total()).isEqualTo(2);
            assertThat(countProjection.counts(Set.of(com.example.smartmall.admin.domain.DashboardMetric.FULFILLMENT_WAITING),939006,false))
                    .containsEntry(com.example.smartmall.admin.domain.DashboardMetric.FULFILLMENT_WAITING,2L);
            jdbc.update("DELETE FROM sys_user_role WHERE user_id=939006 AND role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN')");
            try {
                assertWarmAdminScope("warm-admin-membership-revoked",token,2,List.of("939401:939101","939402:939101"));
                jdbc.update("DELETE FROM sys_user_warehouse WHERE user_id=939006 AND warehouse_id=939101");
                try { assertWarmAdminScope("warm-admin-revoked-without-warehouse",token,0,List.of()); }
                finally { jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (939006,939101)"); }
            } finally {
                jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 939006,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
            }
            assertWarmAdminScope("warm-admin-membership-restored",token,4,List.of("939401:939101","939401:939102","939402:939101","939403:939102"));
            jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PLATFORM_ADMIN'");
            try { assertWarmAdminScope("warm-admin-role-disabled",token,2,List.of("939401:939101","939402:939101")); }
            finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PLATFORM_ADMIN'"); }
            jdbc.update("UPDATE sys_role SET role_code='SYNTHETIC_REVOKED_ADMIN' WHERE role_code='PLATFORM_ADMIN'");
            try { assertWarmAdminScope("warm-admin-role-code-revoked",token,2,List.of("939401:939101","939402:939101")); }
            finally { jdbc.update("UPDATE sys_role SET role_code='PLATFORM_ADMIN' WHERE role_code='SYNTHETIC_REVOKED_ADMIN'"); }
            assertWarmAdminScope("warm-admin-role-restored",token,4,List.of("939401:939101","939401:939102","939402:939101","939403:939102"));
        } finally { jdbc.update("DELETE FROM sys_user_warehouse WHERE user_id=939006 AND warehouse_id=939101"); }
    }
    void assertWarmAdminScope(String name,String token,long total,List<String> expected) throws Exception {
        assertThat(rbac.findActiveAuthorization(939006).orElseThrow().roles()).contains("PLATFORM_ADMIN");
        var current=data(tasks(name,token,"metric=FULFILLMENT_WAITING",200));
        assertThat(current.path("total").asLong()).isEqualTo(total);
        assertThat(ids(current)).containsExactlyElementsOf(expected);
        assertThat(countView(token)).containsEntry("FULFILLMENT_WAITING",total);
        assertThat(rbac.findActiveAuthorization(939006).orElseThrow().roles()).contains("PLATFORM_ADMIN");
    }
    void fixtures() {
        String[] roles={"FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER","PLATFORM_ADMIN","FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","CUSTOMER_SERVICE"};
        for(int n=1;n<=10;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic fulfillment','ACTIVE')",939000+n,"dashboard_fulfill_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",939000+n,roles[n-1]);
        }
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 939006,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'");
        for(long id=939101;id<=939103;id++)jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (?,?, 'synthetic-private-warehouse',?)",id,"FULFILL-W-"+id,id==939103?"DISABLED":"ENABLED");
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (939001,939101),(939002,939102),(939007,939101),(939008,939101)");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (939201,'FULFILL-C','Synthetic')");
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by) VALUES (939202,'FULFILL-P',939201,'synthetic-private-title','ON_SALE',939004,939004)");
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (939205,939202,'FULFILL-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),10,'ENABLED')");
        for(int n=1;n<=10;n++) {
            String status=n==2?"PICKING":n==8?"CANCELLED":n==9?"PENDING_PAYMENT":"PAID";
            jdbc.update("INSERT INTO mall_order(id,order_no,user_id,status,idempotency_key,request_hash,preview_token_hash,paid_at) VALUES (?,?,939005,?,?,UNHEX(SHA2('synthetic',256)),UNHEX(SHA2('preview',256)),?)",939400+n,"synthetic-private-order-"+n,status,"fulfill-order-"+n,n>=9?null:java.sql.Timestamp.valueOf("2026-10-24 00:00:00.123"));
            if(n!=6)jdbc.update("INSERT INTO mall_order_address(id,order_id,receiver_cipher,phone_cipher,phone_hash,province_code,city_code,district_code,detail_cipher,snapshot_hash) VALUES (?,?,UNHEX('01'),UNHEX('01'),UNHEX(SHA2('synthetic-private-phone',256)),'x','x','x',UNHEX('01'),UNHEX(SHA2('synthetic',256)))",939500+n,939400+n);
            long warehouse=n==3?939102:n==4?939103:939101;reserve(939600+n,939400+n,warehouse,1);
        }
        reserve(939620,939401,939102,1);reserve(939621,939407,939101,-1);
        jdbc.update("INSERT INTO mall_shipment(id,shipment_no,order_id,warehouse_id,status) VALUES (939801,'SYNTHETIC-EXISTING-CLAIM',939405,939101,'CREATED')");
    }
    void reserve(long id,long order,long warehouse,int delta) {
        jdbc.update("INSERT INTO mall_inventory_log(id,warehouse_id,sku_id,order_id,biz_type,idempotency_key,delta_reserved,before_on_hand,after_on_hand,before_reserved,after_reserved,reason,trace_id) VALUES (?,?,939205,?,?,?,?,5,5,?,?,'synthetic-private-ledger',?)",id,warehouse,order,delta>0?"RESERVE":"RELEASE","fulfill-log-"+id,delta,delta>0?0:1,delta>0?1:0,"0".repeat(26));
    }
    Map<String,Long> countView(String token)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard")).header("Authorization","Bearer "+token).GET().build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","count-and-list-predicates-agree","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        Map<String,Long> result=new HashMap<>();for(var item:data(response).path("metrics"))result.put(item.path("code").asText(),item.path("count").asLong());return result;
    }
    List<String> ids(JsonNode data){List<String> result=new ArrayList<>();for(var item:data.path("items"))result.add(item.path("id").asText());return result;}
    String login(int n)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_fulfill_"+n,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> tasks(String name,String token,String query,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=tasks"+(query.isEmpty()?"":"&"+query))).timeout(Duration.ofSeconds(10));if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain("synthetic-private","credential=","error_message","job_no","created_by","source_code","title","summary","acknowledgedBy","orderNo","receiver","phone","cipher","userId","content","jdbc:");return response;
    }
}
