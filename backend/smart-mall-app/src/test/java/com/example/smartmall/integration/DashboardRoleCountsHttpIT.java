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
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class DashboardRoleCountsHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_counts_it").withUsername("test").withPassword("synthetic-test");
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
    void realDatabaseRolesOnlySeeTheirCountsAndWarehouseRevocationAppliesToSameToken() throws Exception {
        fixtures();
        List<String> tokens=new ArrayList<>();for(int i=1;i<=8;i++)tokens.add(login(i));
        dashboard("anonymous-denied",null,401,"");
        dashboard("customer-denied",tokens.get(5),403,"");
        assertCounts("support",tokens.get(0),Map.of("SUPPORT_ACTIVE",2L));
        var product=assertCounts("product",tokens.get(1),Map.of("CATALOG_REVIEW",1L,"PRODUCT_INDEX_FAILURES",2L,"KNOWLEDGE_INDEX_FAILURES",1L));
        assertThat(product.body()).doesNotContain("synthetic-private","password","orderId","warehouseId","guest_key");
        assertCounts("warehouse-a",tokens.get(2),Map.of("FULFILLMENT_WAITING",1L));
        assertCounts("warehouse-b",tokens.get(3),Map.of("FULFILLMENT_WAITING",2L));
        assertCounts("platform",tokens.get(4),Map.of("PLATFORM_ALERTS",2L));
        assertCounts("no-warehouse-grant",tokens.get(6),Map.of("FULFILLMENT_WAITING",0L));
        assertCounts("explicit-admin-fulfillment",tokens.get(7),Map.of("FULFILLMENT_WAITING",3L,"PLATFORM_ALERTS",2L));
        String forged=issuer.issue(925003,"synthetic-dashboard",List.of("PLATFORM_ADMIN")).value();
        assertCounts("signed-token-admin-claim-cannot-widen-warehouse",forged,Map.of("FULFILLMENT_WAITING",1L));
        dashboard("client-scope-rejected",tokens.get(2),400,"?role=PLATFORM_ADMIN&warehouseId=925102");
        jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=925102 WHERE user_id=925003 AND warehouse_id=925101");
        assertCounts("same-jwt-current-warehouse-grant",tokens.get(2),Map.of("FULFILLMENT_WAITING",2L));
        try(var a=pool.getConnection();var b=pool.getConnection()) {
            var unavailable=dashboard("business-database-unavailable",tokens.get(1),200,"");
            assertThat(data(unavailable).path("degraded").asBoolean()).isTrue();
            for(var metric:data(unavailable).path("metrics")) {
                assertThat(metric.path("status").asText()).isEqualTo("UNAVAILABLE");
                assertThat(metric.has("count")).isFalse();
                assertThat(metric.path("errorCode").asText()).isEqualTo("ERR-009");
            }
            assertThat(unavailable.body()).doesNotContain("jdbc:","synthetic-test","Hikari");
        }
        assertCounts("database-recovered",tokens.get(1),Map.of("CATALOG_REVIEW",1L,"PRODUCT_INDEX_FAILURES",2L,"KNOWLEDGE_INDEX_FAILURES",1L));
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-output","target/gates/dashboard-counts-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Real login/HTTP/JWT/database RBAC/MySQL/Redis, synthetic role and business fixtures, signed inflated role claim checked against database roles",
                "limitations","Count projection only; no UI/live health probes, workflow creation or production capacity acceptance",
                "requests",observations,"facts",Map.of("warehouseA",1,"warehouseB",2,"globalWarehouseGroups",3,"catalogReview",1,"productFailures",2,"knowledgeFailures",1,"supportActive",2,"openOrAcknowledgedAlerts",2)));
    }

    void fixtures() {
        String[] roles={"CUSTOMER_SERVICE","PRODUCT_OPERATOR","FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","CUSTOMER","FULFILLMENT_OPERATOR","PLATFORM_ADMIN"};
        for(int i=1;i<=8;i++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic dashboard','ACTIVE')",925000+i,"dashboard_"+i,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",925000+i,roles[i-1]);
        }
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 925008,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'");
        for(long id=925101;id<=925103;id++)jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (?,?, 'Synthetic warehouse',?)",id,"DASH-W-"+id,id==925103?"DISABLED":"ENABLED");
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (925003,925101),(925004,925102)");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (925201,'DASH-C','Synthetic')");
        for(long id=925202;id<=925204;id++)jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,deleted_at,created_by,updated_by) VALUES (?,?,925201,'synthetic-private-product',?,?,925002,925002)",
                id,"DASH-P-"+id,id==925204?"DRAFT":"PENDING_REVIEW",id==925203?java.sql.Timestamp.valueOf("2026-10-20 00:00:00"):null);
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (925205,925202,'DASH-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),10,'ENABLED')");
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by) VALUES (925301,'DASH-K','MANUAL','synthetic-private-source','ENABLED',925002)");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status) VALUES (925302,925301,1,'synthetic',UNHEX(SHA2('synthetic',256)),'UPLOADED')");
        String[] jobTypes={"PRODUCT_UPSERT","PRODUCT_DELETE","KNOWLEDGE_INDEX","KNOWLEDGE_INDEX"};
        for(int i=0;i<4;i++)jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,knowledge_version_id,status) VALUES (?,?,UNHEX(SHA2(?,256)),?,?,?,?)",
                925310+i,"DASH-J-"+i,"dash-job-"+i,jobTypes[i],i<2?925202L:null,i>=2?925302L:null,i==3?"RETRY_WAIT":"FAILED");
        for(long id=925401;id<=925404;id++)jdbc.update("INSERT INTO ai_chat_session(id,session_no,user_id,title,status,expires_at) VALUES (?,?,925006,'synthetic-private-session',?,?)",
                id,String.format(Locale.ROOT,"%026d",id),id==925403?"CLOSED":"ACTIVE",id==925404?java.sql.Timestamp.valueOf("2026-01-01 00:00:00"):null);
        for(int i=0;i<3;i++)jdbc.update("INSERT INTO ops_alert_event(id,alert_code,component,status,summary) VALUES (?,?,'MYSQL',?,'synthetic-private-summary')",925501+i,"DASH-ALERT-"+i,List.of("OPEN","ACKNOWLEDGED","CLOSED").get(i));
        for(int i=0;i<4;i++) {
            long order=925601+i,warehouse=i==0?925101:i<3?925102:925103;
            jdbc.update("INSERT INTO mall_order(id,order_no,user_id,status,idempotency_key,request_hash,preview_token_hash,paid_at) VALUES (?,?,925006,'PAID',?,UNHEX(SHA2('synthetic',256)),UNHEX(SHA2('preview',256)),UTC_TIMESTAMP(3))",order,"DASH-O-"+i,"dash-order-"+i);
            jdbc.update("INSERT INTO mall_order_address(id,order_id,receiver_cipher,phone_cipher,phone_hash,province_code,city_code,district_code,detail_cipher,snapshot_hash) VALUES (?,?,UNHEX('01'),UNHEX('01'),UNHEX(SHA2('synthetic',256)),'x','x','x',UNHEX('01'),UNHEX(SHA2('synthetic',256)))",925611+i,order);
            jdbc.update("INSERT INTO mall_inventory_log(id,warehouse_id,sku_id,order_id,biz_type,idempotency_key,delta_reserved,before_on_hand,after_on_hand,before_reserved,after_reserved,reason,trace_id) VALUES (?,?,925205,?,'RESERVE',?,1,5,5,0,1,'synthetic',?)",925621+i,warehouse,order,"dash-reserve-"+i,"0".repeat(26));
        }
    }
    String login(int n)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_"+n,"password",PASSWORD)))).build();
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login","status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    HttpResponse<String> assertCounts(String name,String token,Map<String,Long> expected)throws Exception {
        var response=dashboard(name,token,200,"");assertThat(data(response).path("degraded").asBoolean()).isFalse();
        assertThat(counts(response)).isEqualTo(expected);return response;
    }
    Map<String,Long> counts(HttpResponse<String> response)throws Exception {
        Map<String,Long> result=new TreeMap<>();
        for(var item:data(response).path("metrics")){assertThat(item.path("status").asText()).isEqualTo("AVAILABLE");result.put(item.path("code").asText(),item.path("count").asLong());}
        return result;
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> dashboard(String name,String token,int status,String query)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard"+query)).timeout(Duration.ofSeconds(10));
        if(token!=null)req.header("Authorization","Bearer "+token);
        var response=http.send(req.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        return response;
    }
}
