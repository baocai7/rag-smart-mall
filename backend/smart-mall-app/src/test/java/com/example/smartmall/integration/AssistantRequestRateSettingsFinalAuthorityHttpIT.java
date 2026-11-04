package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
import com.example.smartmall.shared.error.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
class AssistantRequestRateSettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticAssistantRateFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("assistant_request_rate_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    static final String KEY="assistant.hourly-request-limits";
    final List<Map<String,Object>> internal=new ArrayList<>();

    @Autowired AssistantRequestFingerprintService fingerprints;
    @MockitoBean RagChatStreamService streams;
    @MockitoBean GuideChatStreamService guides;
    @MockitoBean GuideProposalService proposals;
    @MockitoBean GuideProposalTransactionService confirmations;
    final java.util.concurrent.atomic.AtomicInteger normalOpened=new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger guideOpened=new java.util.concurrent.atomic.AtomicInteger();
    static final String SESSION="01ARZ3NDEKTSV4RRFFQ69G5FAV";
    static final String STREAM="/api/v1/assistant/chat/stream";
    static final String PREVIEW="/api/v1/assistant/sessions/"+SESSION+"/guide-proposals";
    boolean completed;

    @Test @Timeout(180)
    void hourlyQuotaUsesLivePublishedSettingsAndGatesBothModelCapableHttpRoutes()throws Exception {
        fixtures();
        when(streams.open(any(),any(),any())).thenAnswer(i->{normalOpened.incrementAndGet();if(i.<com.example.smartmall.rag.api.ChatStreamRequest>getArgument(0).message().equals("synthetic reject"))throw new ApiException(ErrorCode.STATE_CONFLICT,"Synthetic downstream rejection.");return emitter();});
        when(guides.open(any(),any(),any())).thenAnswer(i->{guideOpened.incrementAndGet();return emitter();});
        when(streams.replay(anyString(),any(),any())).thenAnswer(i->emitter());
        String admin=login(1),customer=login(2),operator=login(3),otherAdmin=login(4);
        long remaining=3600-Instant.now().getEpochSecond()%3600;if(remaining<45)Thread.sleep((remaining+1)*1000);
        String guestKey=key(fingerprints.forGuestPeer("127.0.0.1")),userKey=key(fingerprints.forUser(949002)),otherKey=key(fingerprints.forUser(949003));
        request("anonymous-read",null,"GET",path(),null,401);
        request("customer-read",customer,"GET",path(),null,403);
        request("operator-publish",operator,"POST",path(),body(0,2,3),403);
        var forged=issuer.issue(949002,"synthetic-hourly-forged",List.of("PLATFORM_ADMIN")).value();
        request("signed-high-claim-denied",forged,"POST",path(),body(0,2,3),403);
        var initial=data(request("deployment-defaults",admin,"GET",path(),null,200));
        assertThat(initial.path("effective").path("source").asText()).isEqualTo("DEPLOYMENT_DEFAULT");
        assertThat(initial.path("effective").path("limits").path("guestRequestsPerHour").asInt()).isEqualTo(20);
        assertThat(initial.path("effective").path("limits").path("userRequestsPerHour").asInt()).isEqualTo(100);
        assistant("guest-default-first",null,STREAM,chat(),200,Map.of());assistant("guest-default-second",null,STREAM,chat(),200,Map.of());
        assertCount(guestKey,2);var before=redis.opsForHash().entries(guestKey);Long ttl=redis.getExpire(guestKey);
        var published=request("publish-lower-retains-used",admin,"POST",path(),body(0,2,3),200);assertAudit(1,published);
        assertThat(redis.opsForHash().entries(guestKey)).isEqualTo(before);assertThat(redis.getExpire(guestKey)).isBetween(Math.max(0,ttl-5),ttl);
        assistant("lowered-guest-cap-blocks-next-request",null,STREAM,chat(),429,Map.of());
        assistant("new-guest-cookie-and-forwarded-header-cannot-bypass-peer",null,STREAM,chat(),429,Map.of("Cookie","rag_guest_key="+guestCookie((byte)1),"X-Forwarded-For","198.51.100.9","Forwarded","for=198.51.100.10"));
        assertCount(guestKey,2);assertThat(normalOpened).hasValue(2);
        request("raise-guest-cap",admin,"POST",path(),body(1,3,4),200);
        assistant("guest-preview-shares-stream-ledger",null,PREVIEW,"{\"message\":\"synthetic\"}",200,Map.of("Cookie","rag_guest_key="+guestCookie((byte)2)));
        assertCount(guestKey,3);assistant("shared-cap-exhausted",null,STREAM,guide(),429,Map.of());assertThat(guideOpened).hasValue(0);
        assistant("invalid-body-does-not-charge",null,STREAM,"{}",400,Map.of());assertCount(guestKey,3);
        assistant("user-first-account-request",customer,STREAM,chat(),200,Map.of());assistant("user-second-account-request",customer,STREAM,chat(),200,Map.of("X-Forwarded-For","198.51.100.7"));
        assistant("user-preview-shares-account-ledger",customer,PREVIEW,"{\"message\":\"synthetic\"}",200,Map.of());assistant("user-guide-stream-shares-account-ledger",customer,STREAM,guide(),200,Map.of());
        assistant("user-fifth-blocked",customer,STREAM,chat(),429,Map.of());assertCount(userKey,4);assertCount(guestKey,3);
        assistant("other-user-on-same-peer-has-independent-quota",operator,STREAM,chat(),200,Map.of());assertCount(otherKey,1);
        assistant("later-business-rejection-does-not-refund",operator,STREAM,chat().replace("synthetic message","synthetic reject"),409,Map.of());assertCount(otherKey,2);
        request("history-available-at-quota",customer,"GET","/api/v1/assistant/sessions",null,200);
        assistant("confirmation-not-charged",customer,PREVIEW+"/confirm","{\"proposalToken\":\"synthetic\",\"expectedRevision\":\"synthetic\",\"confirmed\":true}",200,Map.of());
        var replay=http.send(build(customer,"GET",STREAM+"/synthetic/replay",null),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","replay-not-charged","status",replay.statusCode()));assertThat(replay.statusCode()).isEqualTo(200);assertCount(userKey,4);
        verify(proposals,times(2)).preview(anyString(),any(),any(),anyString(),any());verify(confirmations).confirm(anyString(),any(),anyString(),anyString(),eq(true));assertThat(normalOpened).hasValue(6);assertThat(guideOpened).hasValue(1);
        request("unknown-query",admin,"GET",path()+"?userId=949001",null,400);
        request("publish-query-denied",admin,"POST",path()+"?configKey=other",body(2,3,4),400);
        for(String invalid:List.of("{}","null",body(2,3,4)+" {}",body(2,3,4).replace("true","false"),body(2,3,4).replace("true","\"true\""),body(2,3,4).replace("\"guestRequestsPerHour\":3","\"guestRequestsPerHour\":3.0"),body(2,0,4),body(2,10001,10002),body(2,3,3),body(2,3,100001),body(2,3,4).replace("{","{\"confirmed\":true,"),body(2,3,4).replace("{","{\"configKey\":\"other\",")))request("strict-body-"+observations.size(),admin,"POST",path(),invalid,400);
        request("stale-version",admin,"POST",path(),body(1,3,4),409);
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=1 WHERE id=1");
        request("audit-rejection-rolls-back-retirement-insert-and-audit",admin,"POST",path(),body(2,4,5),503);
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT version_no FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(2);
        jdbc.update("UPDATE synthetic_budget_fault SET enabled=0 WHERE id=1");
        var a=http.sendAsync(build(admin,"POST",path(),body(2,5,6)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build(otherAdmin,"POST",path(),body(2,7,8)),HttpResponse.BodyHandlers.ofString());
        var first=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var second=b.get(10,java.util.concurrent.TimeUnit.SECONDS);observations.add(Map.of("case","concurrent-publication-a","status",first.statusCode()));observations.add(Map.of("case","concurrent-publication-b","status",second.statusCode()));assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
        assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);assertCount(guestKey,3);assertCount(userKey,4);
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 949001)).isEqualTo(1);
        try {request("same-jwt-actor-role-revoked-read",admin,"GET",path(),null,403);request("same-jwt-actor-role-revoked-publish",admin,"POST",path(),body(3,4,5),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 949001);}
        String valid=jdbc.queryForObject("SELECT value_json FROM sys_config WHERE config_key=? AND status='ACTIVE'",String.class,KEY);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('guestRequestsPerHour',0,'userRequestsPerHour',100) WHERE config_key=? AND status='ACTIVE'",KEY);
        request("corrupt-active-document-withheld",admin,"GET",path(),null,503);assistant("corrupt-active-document-blocks-before-ledger",customer,STREAM,chat(),503,Map.of());assertCount(userKey,4);
        jdbc.update("UPDATE sys_config SET value_json=CAST(? AS JSON) WHERE config_key=? AND status='ACTIVE'",valid,KEY);
        try(var one=pool.getConnection();var two=pool.getConnection()){assistant("database-pool-outage-blocks-admission",customer,STREAM,chat(),503,Map.of());}assertCount(userKey,4);
        REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
        try {assistant("redis-paused-fails-closed",customer,STREAM,chat(),503,Map.of());}finally{REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // The timed-out Lua command was already queued: unpause commits the attempt, without opening a stream.
        assertCount(userKey,5);assertThat(normalOpened).hasValue(6);assertThat(guideOpened).hasValue(1);
        internal.add(Map.of("case","redis-timeout-acknowledgement-uncertain","httpStatus",503,"usedBefore",4,"usedAfterRecovery",5,"businessServiceInvocationsAdded",0));
        for(int expected=3;expected<24;expected++)request("bounded-history-publication-"+(expected+1),admin,"POST",path(),body(expected,expected+10,expected+20),200);
        var finalRead=data(request("bounded-history-final",admin,"GET",path(),null,200));assertThat(finalRead.path("history").size()).isEqualTo(20);assertThat(finalRead.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(finalRead.path("history").get(19).path("version").asInt()).isEqualTo(5);assertThat(versions()).isEqualTo(24);assertThat(audits()).isEqualTo(24);
        assertCount(guestKey,3);assertCount(userKey,5);assertCount(otherKey,2);
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
        internal.add(Map.of("case","http-admission-summary","guestUsed",3,"userUsed",5,"otherUserUsed",2,"normalServiceInvocationsIncludingOneDownstreamRejection",6,"guideServiceInvocations",1,"proposalServiceInvocations",2,"providerCalls",0));completed=true;
    }
    SseEmitter emitter()throws java.io.IOException {var value=new SseEmitter(1000L);value.send(SseEmitter.event().name("end").data(Map.of("synthetic",true)));value.complete();return value;}
    String key(String fingerprint){return "smart-mall:assistant:hourly:v1:"+fingerprint;}
    String guestCookie(byte value){byte[] bytes=new byte[32];Arrays.fill(bytes,value);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    String chat(){return "{\"sessionId\":\""+SESSION+"\",\"message\":\"synthetic message\"}";}
    String guide()throws Exception {var value=(com.fasterxml.jackson.databind.node.ObjectNode)JSON.readTree(chat());value.putObject("guideTurn").put("requestId",UUID.randomUUID().toString()).put("expectedRevision",UUID.randomUUID().toString());return value.toString();}
    void assertCount(String key,int count){assertThat(redis.opsForHash().get(key,"c")).isEqualTo(Integer.toString(count));}
    HttpResponse<String> assistant(String name,String token,String path,String body,int status,Map<String,String> extra)throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(15)).header("Content-Type","application/json").header("Origin","http://localhost:5173");if(token!=null)builder.header("Authorization","Bearer "+token);extra.forEach(builder::header);
        var response=http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(status);
        if(status==429){assertThat(Long.parseLong(response.headers().firstValue("Retry-After").orElseThrow())).isBetween(1L,3600L);assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-008");assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");}
        if(status==503){assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");}
        assertThat(response.body()).doesNotContain("value_cipher","value_json","jdbc:","HikariPool","synthetic model settings audit rejection");return response;
    }
    String path(){return "/api/v1/admin/platform/assistant-request-rate-settings";}
    String body(int expected,int chat,int embedding){return "{\"confirmed\":true,\"expectedVersion\":"+expected+",\"guestRequestsPerHour\":"+chat+",\"userRequestsPerHour\":"+embedding+"}";}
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
                  IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='ASSISTANT_REQUEST_RATE_SETTINGS'
                    AND NEW.actor_user_id IN (949001,949004) AND (SELECT enabled FROM synthetic_budget_fault WHERE id=1)=1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic model settings audit rejection';
                  END IF;
                END
                """);
    }
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}
    int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='SYS_CONFIG_UPDATE' AND target_type='ASSISTANT_REQUEST_RATE_SETTINGS'",Integer.class);}
    void assertAudit(int version,HttpResponse<String> response) {
        var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code,a.result_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='ASSISTANT_REQUEST_RATE_SETTINGS' AND c.config_key=? AND c.version_no=?",KEY,version);
        assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(949001L);
        assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("result_code","SUCCESS")
                .containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());
    }
    @AfterEach void archive()throws Exception {
        Path out=Path.of(System.getProperty("smartmall.gate.assistant-request-rate-settings-actor-final-authority-output","target/gates/assistant-request-rate-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"generatedAt",Instant.now().toString(),"requests",observations,"internalChecks",internal,
                "scope","Isolated MySQL/Redis, real HTTP login/current authority/settings/audit/Redis rate admission, mocked stream/proposal/confirmation application services; wire is synthetic, no provider traffic",
                "limitations","No real RAG/guide business persistence or provider calls in this scenario; downstream services mocked explicitly; settings snapshot and counter are not a distributed transaction; separate real journey regressions required"));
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
        if(status==200 && path.startsWith("/api/v1/admin/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        if(status==503)assertThat(JSON.readTree(response.body()).path("code").asText()).isEqualTo("ERR-009");return response;
    }
}

