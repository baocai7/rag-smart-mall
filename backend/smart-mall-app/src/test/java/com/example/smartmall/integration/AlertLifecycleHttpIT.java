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
class AlertLifecycleHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("alert_lifecycle_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired AccessTokenIssuer issuer;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(120)
    void realActionsAreAtomicAuditedAndReflectedInDashboard() throws Exception {
        fixtures();
        String admin=login(1), customer=login(2), operator=login(3);
        request("anonymous-list",null,"GET",alerts(),401);
        request("anonymous-ack",null,"POST",action(948101,"acknowledgement"),401);
        request("customer-list",customer,"GET",alerts(),403);
        request("customer-ack",customer,"POST",action(948101,"acknowledgement"),403);
        request("operator-close",operator,"POST",action(948101,"closure"),403);
        String forged=issuer.issue(948002,"synthetic-alert-forged",List.of("PLATFORM_ADMIN")).value();
        request("signed-role-cannot-expand-db-authority",forged,"POST",action(948101,"acknowledgement"),403);
        var initial=data(request("initial-list",admin,"GET",alerts(),200));
        assertThat(initial.size()).isEqualTo(3);
        request("invalid-filter",admin,"GET",alerts()+"?status=UNSUPPORTED",400);
        counts(admin,3,"initial-dashboard-count");
        request("open-cannot-close",admin,"POST",action(948101,"closure"),409);
        request("missing-alert",admin,"POST",action(948199,"acknowledgement"),404);
        request("zero-id",admin,"POST",action(0,"acknowledgement"),400);
        assertThat(auditCount(948101)).isZero();

        var ack=request("acknowledge-open",admin,"POST",action(948101,"acknowledgement"),200);
        assertThat(data(ack).path("status").asText()).isEqualTo("ACKNOWLEDGED");
        assertThat(data(ack).path("acknowledgedBy").asText()).isEqualTo("948001");
        assertThat(data(ack).path("acknowledgedAt").asText()).isNotBlank();
        assertAudit(948101,"ALERT_ACKNOWLEDGED","ACKNOWLEDGED",ack);
        var acknowledgedAt=jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948101",java.time.LocalDateTime.class);
        request("repeat-ack-conflicts",admin,"POST",action(948101,"acknowledgement"),409);
        assertThat(auditCount(948101)).isEqualTo(1);
        counts(admin,3,"acknowledgement-still-counts-as-pending");
        var close=request("close-acknowledged",admin,"POST",action(948101,"closure"),200);
        assertThat(data(close).path("status").asText()).isEqualTo("CLOSED");
        assertThat(data(close).path("closedAt").asText()).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948101",java.time.LocalDateTime.class)).isEqualTo(acknowledgedAt);
        assertAudit(948101,"ALERT_CLOSED","CLOSED",close);
        request("repeat-close-conflicts",admin,"POST",action(948101,"closure"),409);
        request("closed-cannot-ack",admin,"POST",action(948101,"acknowledgement"),409);
        assertThat(auditCount(948101)).isEqualTo(2);
        counts(admin,2,"closure-decreases-dashboard-count");
        taskIds(admin,Set.of("948102","948103"),"closed-absent-from-dashboard-tasks");

        var first=http.sendAsync(build(admin,"POST",action(948102,"acknowledgement")),HttpResponse.BodyHandlers.ofString());
        var second=http.sendAsync(build(admin,"POST",action(948102,"acknowledgement")),HttpResponse.BodyHandlers.ofString());
        var one=first.get(10,java.util.concurrent.TimeUnit.SECONDS);
        var two=second.get(10,java.util.concurrent.TimeUnit.SECONDS);
        observations.add(Map.of("case","concurrent-ack-one","status",one.statusCode()));
        observations.add(Map.of("case","concurrent-ack-two","status",two.statusCode()));
        assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);
        assertThat(status(948102)).isEqualTo("ACKNOWLEDGED");
        assertThat(auditCount(948102)).isEqualTo(1);
        assertAudit(948102,"ALERT_ACKNOWLEDGED","ACKNOWLEDGED",one.statusCode()==200?one:two);

        jdbc.update("UPDATE synthetic_alert_fault SET phase=1 WHERE id=1");
        var failedAck=request("audit-insert-rejected-after-state-update",admin,"POST",action(948103,"acknowledgement"),500);
        assertThat(JSON.readTree(failedAck.body()).path("code").asText()).isEqualTo("ERR-017");
        assertThat(status(948103)).isEqualTo("OPEN");
        assertThat(auditCount(948103)).isZero();
        assertThat(jdbc.queryForObject("SELECT acknowledged_by FROM ops_alert_event WHERE id=948103",Long.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class)).isNull();
        jdbc.update("UPDATE synthetic_alert_fault SET phase=0 WHERE id=1");
        var recoveredAck=request("ack-after-fault-recovery",admin,"POST",action(948103,"acknowledgement"),200);
        assertAudit(948103,"ALERT_ACKNOWLEDGED","ACKNOWLEDGED",recoveredAck);
        var beforeFailedClose=jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class);
        jdbc.update("UPDATE synthetic_alert_fault SET phase=2 WHERE id=1");
        request("close-audit-failure-rolls-back",admin,"POST",action(948103,"closure"),500);
        assertThat(status(948103)).isEqualTo("ACKNOWLEDGED");
        assertThat(auditCount(948103)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT closed_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT acknowledged_at FROM ops_alert_event WHERE id=948103",java.time.LocalDateTime.class)).isEqualTo(beforeFailedClose);
        jdbc.update("UPDATE synthetic_alert_fault SET phase=0 WHERE id=1");
        var recoveredClose=request("close-after-fault-recovery",admin,"POST",action(948103,"closure"),200);
        assertAudit(948103,"ALERT_CLOSED","CLOSED",recoveredClose);
        assertThat(auditCount(948103)).isEqualTo(2);
        counts(admin,1,"rollback-and-recovery-counts-agree");
        taskIds(admin,Set.of("948102"),"only-concurrent-alert-remains");

        try(var heldOne=pool.getConnection();var heldTwo=pool.getConnection()) {
            request("warm-auth-business-db-unavailable",admin,"POST",action(948102,"closure"),503);
        }
        assertThat(status(948102)).isEqualTo("ACKNOWLEDGED");
        assertThat(auditCount(948102)).isEqualTo(1);
        var recoveredDb=request("db-recovery-close",admin,"POST",action(948102,"closure"),200);
        assertAudit(948102,"ALERT_CLOSED","CLOSED",recoveredDb);
        counts(admin,0,"all-alerts-closed-count-zero");
        taskIds(admin,Set.of(),"all-closed-no-tasks");
        assertThat(data(request("closed-filter",admin,"GET",alerts()+"?status=CLOSED&severity=CRITICAL&component=MYSQL&limit=3",200)).size()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT'",Integer.class)).isEqualTo(6);
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).as(table).isZero();
    }

    void fixtures() {
        for(int n=1;n<=3;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic alert lifecycle','ACTIVE')",948000+n,"alert_lifecycle_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",948000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR").get(n-1));
        }
        for(int n=1;n<=3;n++) jdbc.update("INSERT INTO ops_alert_event(id,alert_code,severity,component,summary) VALUES (?,'SYNTHETIC_LIFECYCLE','CRITICAL','MYSQL','Synthetic operational alert')",948100+n);
        jdbc.execute("CREATE TABLE synthetic_alert_fault (id INT PRIMARY KEY,phase INT NOT NULL)");
        jdbc.update("INSERT INTO synthetic_alert_fault(id,phase) VALUES (1,0)");
        jdbc.execute("""
                CREATE TRIGGER reject_synthetic_alert_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW
                BEGIN
                  IF NEW.target_type='ALERT_EVENT' AND NEW.target_id='948103' AND
                     ((NEW.action_code='ALERT_ACKNOWLEDGED' AND (SELECT phase FROM synthetic_alert_fault WHERE id=1)=1)
                     OR (NEW.action_code='ALERT_CLOSED' AND (SELECT phase FROM synthetic_alert_fault WHERE id=1)=2)) THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic alert audit failure';
                  END IF;
                END
                """);
    }
    @AfterEach void archiveRequests() throws Exception {
        Path out=Path.of(System.getProperty("smartmall.gate.alert-lifecycle-output","target/gates/alert-lifecycle.json"));
        Files.createDirectories(out.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "scope","Real local HTTP login/JWT/database roles, MySQL alert and audit transactions, Redis authorization cache, dashboard count/tasks projections",
                "limitations","Synthetic alert/control fixtures, no automatic alert detection, process death, DB disconnection, formal provider, frontend or full system acceptance"));
    }
    String alerts(){return "/api/v1/admin/platform/alerts";}
    String action(long id,String action){return alerts()+"/"+id+"/"+action;}
    String status(long id){return jdbc.queryForObject("SELECT status FROM ops_alert_event WHERE id=?",String.class,id);}
    int auditCount(long id){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=?",Integer.class,Long.toString(id));}
    void assertAudit(long id,String action,String expected,HttpResponse<String> response) {
        var rows=jdbc.queryForList("SELECT trace_id,actor_user_id,actor_role_code,result_code,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.status')) AS resulting_status FROM sys_audit_log WHERE target_type='ALERT_EVENT' AND target_id=? AND action_code=?",Long.toString(id),action);
        assertThat(rows).hasSize(1);
        assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(948001L);
        assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("result_code","SUCCESS").containsEntry("resulting_status",expected)
                .containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    void counts(String token,long expected,String name)throws Exception {
        var value=data(request(name,token,"GET","/api/v1/admin/dashboard",200));
        var metrics=value.path("metrics");boolean found=false;
        for(var metric:metrics)if(metric.path("code").asText().equals("PLATFORM_ALERTS")){assertThat(metric.path("count").asLong()).isEqualTo(expected);found=true;}
        assertThat(found).isTrue();
    }
    void taskIds(String token,Set<String> expected,String name)throws Exception {
        var value=data(request(name,token,"GET","/api/v1/admin/dashboard?view=tasks&metric=PLATFORM_ALERTS",200));
        assertThat(value.path("total").asLong()).isEqualTo(expected.size());
        Set<String> actual=new HashSet<>();for(var item:value.path("items"))actual.add(item.path("id").asText());
        assertThat(actual).isEqualTo(expected);
    }
    String login(int n)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","alert_lifecycle_"+n,"password",PASSWORD)))).build();
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpRequest build(String token,String method,String path) {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
        if(token!=null)builder.header("Authorization","Bearer "+token);
        return builder.method(method,HttpRequest.BodyPublishers.noBody()).build();
    }
    HttpResponse<String> request(String name,String token,String method,String path,int status)throws Exception {
        var response=http.send(build(token,method,path),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        assertThat(response.body()).doesNotContain("synthetic alert audit failure","SQLSTATE","INSERT INTO","jdbc:","password_hash");
        if(status>=400)assertThat(JSON.readTree(response.body()).path("code").asText()).startsWith("ERR-");
        if(path.startsWith("/api/v1/admin/dashboard")&&status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        return response;
    }
}

