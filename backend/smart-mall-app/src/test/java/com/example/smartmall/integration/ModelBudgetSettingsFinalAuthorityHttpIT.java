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
        "smart-mall.model.daily-budget.chat-calls=2", "smart-mall.model.daily-budget.embedding-calls=3", "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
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
class ModelBudgetSettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticModelBudgetFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("model_budget_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired com.example.smartmall.bootstrap.model.RedisModelCallBudget budget;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    static final String KEY="model.daily-call-budget";
    static final String CHAT="smart-mall:model:{daily-budget}:CHAT";
    static final String EMBEDDING="smart-mall:model:{daily-budget}:EMBEDDING";
    final List<Map<String,Object>> internal=new ArrayList<>();

    @Test @Timeout(180)
    void publishesVersionedLimitsWithLiveAdmissionAndAtomicAudit()throws Exception {
        fixtures();String admin=login(1),customer=login(2),operator=login(3),otherAdmin=login(4);
        request("anonymous-read",null,"GET",path(),null,401);
        request("customer-read",customer,"GET",path(),null,403);
        request("operator-publish",operator,"POST",path(),body(0,1,1),403);
        var forged=issuer.issue(949002,"synthetic-budget-forged",List.of("PLATFORM_ADMIN")).value();
        request("signed-high-claim-denied",forged,"POST",path(),body(0,1,1),403);
        var initial=data(request("initial-effective",admin,"GET",path(),null,200));
        assertThat(initial.path("effective").path("version").asInt()).isZero();
        assertThat(initial.path("effective").path("source").asText()).isEqualTo("DEPLOYMENT_DEFAULT");
        assertThat(initial.path("history").size()).isZero();
        assertThat(initial.path("effective").path("limits").path("chatCalls").asInt()).isEqualTo(2);
        assertThat(initial.toString()).doesNotContain("synthetic.other","never-return-this");
        budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT);
        budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
        internal.add(Map.of("case","production-internal-budget-admissions","chat",1,"embedding",1));
        var before=data(request("used-before-publication",admin,"GET","/api/v1/admin/platform/model-budget",null,200));
        assertUsed(before,1,1);assertThat(before.path("chatLimit").asInt()).isEqualTo(2);
        String day=Objects.toString(redis.opsForHash().get(CHAT,"day"));
        Long ttl=redis.getExpire(CHAT);
        var published=request("publish-zero-chat",admin,"POST",path(),body(0,0,2),200);
        assertThat(data(published).path("version").asInt()).isEqualTo(1);
        assertAudit(1,published);
        assertThat(redis.opsForHash().get(CHAT,"used")).isEqualTo("1");
        assertThat(redis.opsForHash().get(CHAT,"day")).isEqualTo(day);
        assertThat(redis.getExpire(CHAT)).isBetween(Math.max(0,ttl-10),ttl);
        var after=data(request("new-limits-old-used",admin,"GET","/api/v1/admin/platform/model-budget",null,200));
        assertThat(after.path("chatLimit").asInt()).isZero();assertThat(after.path("embeddingLimit").asInt()).isEqualTo(2);
        assertUsed(after,1,1);assertThat(after.path("resetsAt").asText()).isEqualTo(before.path("resetsAt").asText());
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        internal.add(Map.of("case","published-caps-gate-production-admission","chatBlocked",true,"embeddingSecondAllowedThirdBlocked",true));
        request("unknown-query",admin,"GET",path()+"?userId=949001",null,400);
        request("publish-query-denied",admin,"POST",path()+"?configKey=other",body(1,1,1),400);
        for(String invalid:List.of("{}","null",body(1,1,1)+" {}",body(1,1,1).replace("true","false"),
                body(1,1,1).replace("true","\"true\""),body(1,1,1).replace("\"chatCalls\":1","\"chatCalls\":1.0"),
                body(1,-1,1),body(1,1000001,1),body(1,1,1).replace("{","{\"creatorId\":949001,"),
                body(1,1,1).replace("{","{\"confirmed\":true,")))
            request("strict-body-"+observations.size(),admin,"POST",path(),invalid,400);
        request("stale-version",admin,"POST",path(),body(0,1,1),409);
        assertThat(versions()).isEqualTo(1);assertThat(audits()).isEqualTo(1);

        var a=http.sendAsync(build(admin,"POST",path(),body(1,5,6)),HttpResponse.BodyHandlers.ofString());
        var b=http.sendAsync(build(otherAdmin,"POST",path(),body(1,7,8)),HttpResponse.BodyHandlers.ofString());
        var first=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var second=b.get(10,java.util.concurrent.TimeUnit.SECONDS);
        observations.add(Map.of("case","concurrent-publication-a","status",first.statusCode()));
        observations.add(Map.of("case","concurrent-publication-b","status",second.statusCode()));
        assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(1);
        assertUsed(data(request("concurrent-publish-preserves-used",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);

        jdbc.update("UPDATE synthetic_budget_fault SET enabled=1 WHERE id=1");
        request("audit-rejection-rolls-back-retirement-and-insert",admin,"POST",path(),body(2,3,0),503);
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT version_no FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(2);
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=0 WHERE id=1");
        var restored=request("publish-after-audit-recovery",admin,"POST",path(),body(2,3,0),200);assertAudit(3,restored);
        assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        assertUsed(data(request("zero-embedding-keeps-used",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);

        // Warm cached method permission is insufficient: the service queries current database authority.
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 949001)).isEqualTo(1);
        try {
            request("same-jwt-actor-role-revoked-read",admin,"GET",path(),null,403);
            request("same-jwt-actor-role-revoked-publish",admin,"POST",path(),body(3,3,4),403);
        } finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 949001);}
        request("actor-role-restored",admin,"GET",path(),null,200);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('chatCalls',-1,'embeddingCalls',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        request("corrupt-active-settings-read",admin,"GET",path(),null,503);
        request("corrupt-active-settings-budget",admin,"GET","/api/v1/admin/platform/model-budget",null,503);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT))
                .isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('chatCalls',3,'embeddingCalls',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        request("settings-repair",admin,"GET",path(),null,200);
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            request("database-pool-unavailable",admin,"POST",path(),body(3,3,4),503);
        }
        assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        request("database-recovery",admin,"GET",path(),null,200);
        REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(()->budget.snapshot()).isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
            request("redis-outage-budget",admin,"GET","/api/v1/admin/platform/model-budget",null,503);
        } finally {REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();}
        assertUsed(data(request("redis-recovery",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);
        internal.add(Map.of("case","redis-pause-production-budget-fails-closed","recoveredChatUsed",1,"recoveredEmbeddingUsed",2));

        for(int expected=3;expected<24;expected++) {
            request("version-history-publication-"+(expected+1),admin,"POST",path(),body(expected,expected+10,expected+20),200);
        }
        var finalRead=data(request("bounded-history",admin,"GET",path(),null,200));
        assertThat(finalRead.path("effective").path("version").asInt()).isEqualTo(24);
        assertThat(finalRead.path("history").size()).isEqualTo(20);
        assertThat(finalRead.path("history").get(0).path("version").asInt()).isEqualTo(24);
        assertThat(finalRead.path("history").get(19).path("version").asInt()).isEqualTo(5);
        assertThat(versions()).isEqualTo(24);assertThat(audits()).isEqualTo(24);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='RETIRED'",Integer.class,KEY)).isEqualTo(23);
        assertUsed(data(request("final-used-preserved",admin,"GET","/api/v1/admin/platform/model-budget",null,200)),1,2);
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
    }
    String path(){return "/api/v1/admin/platform/model-call-budget-settings";}
    String body(int expected,int chat,int embedding){return "{\"confirmed\":true,\"expectedVersion\":"+expected+",\"chatCalls\":"+chat+",\"embeddingCalls\":"+embedding+"}";}
    void fixtures() {
        for(int n=1;n<=4;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic model settings','ACTIVE')",949000+n,"model_settings_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",949000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));
        }
        jdbc.update("INSERT INTO sys_config(id,config_key,version_no,value_json,is_sensitive,status,effective_at,created_by) VALUES (949101,'synthetic.other',1,JSON_OBJECT('marker','never-return-this'),0,'ACTIVE',UTC_TIMESTAMP(3),949001)");
        jdbc.execute("CREATE TABLE synthetic_budget_fault (id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_budget_fault VALUES (1,0)");
        jdbc.execute("""
                CREATE TRIGGER reject_synthetic_budget_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW
                BEGIN
                  IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='MODEL_CALL_BUDGET_SETTINGS'
                    AND NEW.actor_user_id IN (949001,949004) AND (SELECT enabled FROM synthetic_budget_fault WHERE id=1)=1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic model settings audit rejection';
                  END IF;
                END
                """);
    }
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}
    int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='SYS_CONFIG_UPDATE' AND target_type='MODEL_CALL_BUDGET_SETTINGS'",Integer.class);}
    void assertUsed(JsonNode n,int chat,int embedding){assertThat(n.path("chatUsed").asInt()).isEqualTo(chat);assertThat(n.path("embeddingUsed").asInt()).isEqualTo(embedding);}
    void assertAudit(int version,HttpResponse<String> response) {
        var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code,a.result_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='MODEL_CALL_BUDGET_SETTINGS' AND c.config_key=? AND c.version_no=?",KEY,version);
        assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(949001L);
        assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("result_code","SUCCESS")
                .containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    @AfterEach void archive()throws Exception {
        Path out=Path.of(System.getProperty("smartmall.gate.model-budget-settings-actor-final-authority-output","target/gates/model-budget-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"internalChecks",internal,
                "scope","New isolated MySQL/Redis, real HTTP login and settings publication/current budget endpoint; internal production budget.consume/snapshot calls without provider traffic",
                "limitations","No fees, arbitrary configuration, real provider or current database writes; no frontend/full-system acceptance; counters and cap read are not a distributed transaction"));
    }
    String login(int n)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","model_settings_"+n,"password",PASSWORD)))).build();
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpRequest build(String token,String method,String path,String body) {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
        if(token!=null)builder.header("Authorization","Bearer "+token);if(body!=null)builder.header("Content-Type","application/json");
        return builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build();
    }
    HttpResponse<String> request(String name,String token,String method,String path,String body,int status)throws Exception {
        var response=http.send(build(token,method,path,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        assertThat(response.body()).doesNotContain("never-return-this","value_cipher","value_json","created_by","synthetic model settings audit rejection","SQLSTATE","jdbc:","password_hash");
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        if(status==503)assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");return response;
    }
}

