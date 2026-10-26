package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=1",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class SupportQueueHttpAcceptanceIT {
    static final String PATH = "/api/v1/admin/cs/conversations";
    static final String PASSWORD = "SyntheticQueue123!";
    static final ObjectMapper JSON = new ObjectMapper();
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("support_queue_http_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl); r.add("spring.datasource.username", MYSQL::getUsername);
        r.add("spring.datasource.password", MYSQL::getPassword); r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379)); r.add("spring.data.redis.password", () -> "");
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired HikariDataSource pool;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations = new ArrayList<>();

    @Test @Timeout(90)
    void queueUsesLatestVisibleFactsProtectsPrivacyAndFailsClosedOnDatabaseOutage() throws Exception {
        fixtures();
        String cs = login(0), admin = login(1), customer = login(2), operator = login(3);
        call("anonymous-denied", PATH, null, 401);
        call("customer-denied", PATH, customer, 403);
        call("operator-without-queue-permission-denied", PATH, operator, 403);
        var all = call("customer-service-queue", PATH, cs, 200);
        assertThat(all.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(all.body()).doesNotContain("synthetic-private", "13800138000", "guest_key", "userId", "content", "title", "comment");
        var page = data(all);
        assertThat(page.path("total").asInt()).isEqualTo(5);
        assertThat(data(call("platform-admin-queue", PATH, admin, 200)).path("total").asInt()).isEqualTo(5);
        var first = data(call("first-page", PATH + "?size=2", cs, 200));
        var second = data(call("second-page", PATH + "?size=2&page=2", cs, 200));
        assertThat(first.path("items").get(0).path("sessionNo").asText()).isEqualTo(no(922108));
        Set<String> seen = new HashSet<>();
        first.path("items").forEach(item -> assertThat(seen.add(item.path("sessionNo").asText())).isTrue());
        second.path("items").forEach(item -> assertThat(seen.add(item.path("sessionNo").asText())).isTrue());
        total("knowledge-positive", "?intent=KNOWLEDGE&satisfaction=POSITIVE&knowledgeHit=true&toolFailed=false", cs, 1);
        total("tool-failure", "?toolFailed=true&satisfaction=NEGATIVE&status=CLOSED", cs, 1);
        total("known-no-hit", "?knowledgeHit=false", cs, 1);
        total("unknown-not-false", "?toolFailed=false", cs, 1);
        total("latest-attempt-not-old-feedback", "?intent=UNKNOWN&satisfaction=UNRATED", cs, 3);
        jdbc.update("UPDATE ai_mcp_call SET status='ERROR',result_code='SYNTHETIC_ERROR' WHERE id=922501");
        total("tool-audit-failure-without-trace-error-code", "?toolFailed=true", cs, 2);
        total("unknown-or-failed-never-counted-as-tool-success", "?toolFailed=false", cs, 0);
        total("time-range-empty", "?from=2026-10-21T00:00:00", cs, 0);
        total("out-of-range-page", "?page=10000", cs, 5);
        for (String query : List.of("?page=0", "?size=101", "?intent=INVALID", "?satisfaction=NONE", "?knowledgeHit=0",
                "?toolFailed=maybe", "?from=invalid", "?from=2026-10-22T00:00:00&to=2026-10-21T00:00:00")) {
            call("invalid-query", PATH + query, cs, 400);
        }
        // Warm RBAC cache above, then fail this business query's own connection acquisition.
        try (var a = pool.getConnection(); var b = pool.getConnection()) {
            var failed = call("queue-database-pool-unavailable", PATH, cs, 503);
            assertThat(failed.headers().firstValue("Retry-After")).contains("1");
            assertThat(failed.body()).doesNotContain("jdbc:", "synthetic-test", "Hikari");
        }
        total("database-recovered", "", cs, 5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cs_ticket", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_session", Integer.class)).isEqualTo(8);
        Path output = Path.of(System.getProperty("smartmall.gate.support-output", "target/gates/support-queue-http.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("generatedAt", Instant.now().toString(),
                "scope", "Real login/HTTP/JWT/database RBAC/MySQL/Redis; synthetic queue fixtures; no business mocks or raw conversation fields",
                "requests", observations, "visibleSessions", 5, "storedSessions", 8));
    }

    void fixtures() {
        String[] roles = {"CUSTOMER_SERVICE", "PLATFORM_ADMIN", "CUSTOMER", "PRODUCT_OPERATOR"};
        for (int i=0;i<roles.length;i++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic queue','ACTIVE')",
                    922001+i, "support_queue_"+i, passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?", 922001+i, roles[i]);
        }
        for (long id=922101;id<=922108;id++) {
            jdbc.update("""
                    INSERT INTO ai_chat_session(id,session_no,user_id,title,status,last_message_at)
                    VALUES (?,?,922003,'synthetic-private-title-13800138000','ACTIVE','2026-10-20 10:00:00.123')
                    """, id, no(id));
        }
        jdbc.update("UPDATE ai_chat_session SET status='CLOSED' WHERE id=922102");
        jdbc.update("UPDATE ai_chat_session SET status='DELETED' WHERE id=922104");
        jdbc.update("UPDATE ai_chat_session SET deleted_at=UTC_TIMESTAMP(3) WHERE id=922105");
        jdbc.update("UPDATE ai_chat_session SET user_id=NULL,guest_key_hash=UNHEX(SHA2('synthetic-guest',256)),expires_at=DATE_SUB(UTC_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=922106");
        message(922201,922101,1,no(922301),false); message(922202,922102,1,no(922302),false);
        message(922207,922107,1,no(922307),false); message(922208,922107,2,null,false);
        jdbc.update("UPDATE ai_chat_message SET status='STREAMING' WHERE id=922208");
        message(922209,922108,1,null,true);
        trace(922301,922101,922201,"KNOWLEDGE",1,null);
        trace(922302,922102,922202,"ORDER",0,"MCP_TIMEOUT");
        trace(922307,922107,922207,"KNOWLEDGE",1,null);
        for (long[] f : List.of(new long[]{922401,922201,1},new long[]{922402,922202,-1},new long[]{922407,922207,-1})) {
            jdbc.update("INSERT INTO ai_message_feedback(id,message_id,user_id,rating,comment) VALUES (?,?,922003,?,'synthetic-private-feedback')",f[0],f[1],f[2]);
        }
        jdbc.update("""
                INSERT INTO ai_mcp_call(id,trace_pk,tool_id,tool_version_id,args_hash,status,result_code)
                SELECT 922501,922301,v.tool_id,v.id,UNHEX(SHA2('synthetic',256)),'SUCCESS','OK'
                FROM ai_mcp_tool_version v ORDER BY v.id LIMIT 1
                """);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_mcp_call WHERE id=922501", Integer.class)).isEqualTo(1);
    }
    void message(long id,long session,int sequence,String trace,boolean deleted) {
        jdbc.update("""
                INSERT INTO ai_chat_message(id,message_no,session_id,sequence_no,sender_type,content,content_hash,trace_id,deleted_at)
                VALUES (?,?,?,?,'ASSISTANT','synthetic-private-content',UNHEX(SHA2('synthetic',256)),?,?)
                """,id,no(id),session,sequence,trace,deleted?java.sql.Timestamp.valueOf("2026-10-20 11:00:00"):null);
    }
    void trace(long id,long session,long message,String route,int count,String error) {
        jdbc.update("INSERT INTO ai_trace(id,trace_id,session_id,assistant_message_id,route,status,query_hash,evidence_count,error_code) VALUES (?,?,?,?,?,'COMPLETED',UNHEX(SHA2('synthetic',256)),?,?)",
                id,no(id),session,message,route,count,error);
    }
    String login(int number) throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login"))
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","support_queue_"+number,"password",PASSWORD)))).build();
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case","login","status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);
        return data(response).path("accessToken").asText();
    }
    void total(String name,String query,String token,int count) throws Exception {
        assertThat(data(call(name,PATH+query,token,200)).path("total").asInt()).as(name).isEqualTo(count);
    }
    HttpResponse<String> call(String name,String path,String token,int status) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name).isEqualTo(status);
        return response;
    }
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    String no(long id) { return String.format(Locale.ROOT,"%026d",id); }
}
