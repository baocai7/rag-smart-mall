package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static com.example.smartmall.test.GuidePlanHistoryFixtures.*;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.example.smartmall.test.*;
import com.fasterxml.jackson.databind.*;
import com.zaxxer.hikari.HikariDataSource;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** History read contract: real HTTP/JWT/MySQL/Redis, seeded synthetic snapshots, no model/search or business mocks. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1","spring.datasource.hikari.connection-timeout=1000","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.base-url=http://127.0.0.1:9/v1","smart-mall.chat.model-name=synthetic-unused",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.base-url=http://127.0.0.1:9/v1","smart-mall.embedding.model-name=synthetic-unused",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class GuidePlanHistoryHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final long USER=934010,OTHER=934011,ADMIN=934012;
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("smart_mall_guide_history_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired StringRedisTemplate redis;@Autowired HikariDataSource pool;
    @Autowired ApplicationContext context;@Autowired RagConversationService conversations;@Autowired TraceIdGenerator ids;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();final List<Map<String,Object>> observations=new ArrayList<>();

    @Test @Timeout(120)
    void projectsOnlyBoundedOwnedHistoryAfterReplayExpiryWithoutRestoringState()throws Exception{
        for(long id:List.of(USER,OTHER,ADMIN)){
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?, 'unused','Synthetic history','ACTIVE')",id,"history-"+id);
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,id==ADMIN?"PLATFORM_ADMIN":"CUSTOMER");
        }
        String user=TestAccessTokens.bearerWithoutRoleClaims(context,USER),other=TestAccessTokens.bearerWithoutRoleClaims(context,OTHER),admin=TestAccessTokens.bearerWithoutRoleClaims(context,ADMIN);
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (934001,'HISTORY-C','History headphones')");
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by) VALUES (934101,'HISTORY-P',934001,'Synthetic historical headphones','ON_SALE',?,?)",USER,USER);
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (9341012,934101,'HISTORY-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),100,'ENABLED')");
        var created=call("create-guest","POST","/assistant/sessions",null,null,Map.of(),201);
        String session=JSON.readTree(created.body()).path("data").path("sessionId").asText();String cookie=created.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0];
        var owner=new ConversationOwner(null,MessageDigest.getInstance("SHA-256").digest(cookie.substring(cookie.indexOf('=')+1).getBytes(StandardCharsets.UTF_8)));
        var ordinary=append(session,owner,ChatSenderType.USER,ChatMessageStatus.COMPLETED,null);
        var candidate=append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(candidates(),1));
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(clarify(),2));
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(fallback(),3));
        var bad=candidates();bad.put("authorization","synthetic-hidden-marker");append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(bad,1));
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(candidates(),2));
        var huge=append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,null);var oversized=candidates();oversized.put("padding","synthetic-hidden-marker".repeat(1000));
        jdbc.update("UPDATE ai_chat_message SET metadata_json=CAST(? AS JSON) WHERE id=?",envelope(oversized,1),huge.id());
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.FAILED,envelope(candidates(),1));
        append(session,owner,ChatSenderType.USER,ChatMessageStatus.COMPLETED,envelope(candidates(),1));
        var plain=append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,"{\"prompt\":\"synthetic-hidden-marker\"}");
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.PENDING,envelope(candidates(),1));
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.STREAMING,envelope(candidates(),1));
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,"{\"guidePlan\":null,\"guideRound\":1}");
        jdbc.update("INSERT INTO ai_message_citation(id,message_id,product_id,ordinal,source_title_snapshot,source_version_snapshot,page_no,quote_snapshot) VALUES (934201,?,934101,1,'Synthetic source',1,1,'Synthetic quote'),(934202,?,934101,2,'Synthetic second',1,2,'Synthetic second quote')",plain.id(),plain.id());

        var missing=call("missing-owner","GET",path(session),null,null,null,401);assertThat(missing.headers().firstValue("Set-Cookie")).isEmpty();
        for(String token:List.of(other,admin))empty(call("foreign-or-admin-cannot-read-guest","GET",path(session),token,null,null,200));
        var page=call("guest-bounded-page","GET",path(session)+"?limit=2",null,cookie,null,200);var first=items(page);
        assertThat(first.size()).isEqualTo(2);assertThat(JSON.readTree(page.body()).path("data").path("hasMore").asBoolean()).isTrue();
        assertThat(first.get(0).path("messageId").asText()).isEqualTo(ordinary.messageNo());assertThat(first.get(0).path("guidePlanState").asText()).isEqualTo("NONE");
        assertThat(first.get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(first.get(1).path("guidePlanHistorical").asBoolean()).isTrue();
        assertThat(page.body()).contains("\"matchingPrice\":100.00");
        var all=call("full-owned-history-with-bad-records","GET",path(session)+"?limit=100",null,cookie,null,200);
        assertThat(items(all).size()).isEqualTo(13);assertThat(all.body().length()).isLessThan(20000);
        assertThat(all.body()).doesNotContain("synthetic-hidden-marker","guideSlots","metadata_json","authorization","prompt");
        for(int i:List.of(1,2,3))assertThat(items(all).get(i).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        for(int i:List.of(4,5,6,12)){assertThat(items(all).get(i).path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(items(all).get(i).path("guidePlan").isMissingNode()).isTrue();}
        for(int i:List.of(0,7,8,9,10,11))assertThat(items(all).get(i).path("guidePlanState").asText()).isEqualTo("NONE");
        assertThat(items(all).get(9).path("citations").size()).isEqualTo(2);
        call("limit-rejected","GET",path(session)+"?limit=101",null,cookie,null,400);

        String event=ids.next(),key="smart-mall:rag:sse:v1:"+candidate.traceId();
        redis.opsForList().rightPush(key,JSON.writeValueAsString(new RagSseEvent(event,RagSseEventType.ACCEPTED,0,candidate.traceId(),Map.of("sessionId",session,"messageId",candidate.messageNo()))));
        redis.expire(key,Duration.ofMillis(100));Thread.sleep(200);
        var expired=HttpRequest.newBuilder(uri("/assistant/chat/stream/"+candidate.traceId()+"/replay")).header("Cookie",cookie).header("Last-Event-ID",event).GET().build();
        var noReplay=http.send(expired,HttpResponse.BodyHandlers.ofString());assertThat(noReplay.statusCode()).isEqualTo(409);observations.add(Map.of("case","expired-replay","status",409));
        assertThat(items(call("history-survives-replay-expiry","GET",path(session),null,cookie,null,200)).get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        jdbc.update("UPDATE mall_product SET status='OFF_SALE' WHERE id=934101");jdbc.update("UPDATE mall_sku SET sale_price=999 WHERE id=9341012");
        var historical=items(call("current-catalog-does-not-rewrite-snapshot","GET",path(session),null,cookie,null,200)).get(1);
        assertThat(historical.path("guidePlan").path("products").get(0).path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        assertThat(historical.path("guidePlanHistorical").asBoolean()).isTrue();
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try{assertThat(items(call("guest-history-works-with-redis-paused","GET",path(session),null,cookie,null,200)).get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");}
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        try(var a=pool.getConnection();var b=pool.getConnection()){call("database-failure-not-empty-success","GET",path(session),null,cookie,null,503);}
        call("database-recovered-history","GET",path(session),null,cookie,null,200);
        call("claim-session","POST","/assistant/sessions/"+session+"/claim",user,cookie,Map.of(),200);
        empty(call("old-guest-after-claim","GET",path(session),null,cookie,null,200));
        assertThat(items(call("claim-owner-inherits-history-only","GET",path(session),user,null,null,200)).get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        empty(call("other-user-denied","GET",path(session),other,null,null,200));empty(call("admin-owner-boundary","GET",path(session),admin,null,null,200));
        var state=call("history-does-not-initialize-guide-state","GET","/assistant/sessions/"+session+"/guide-state",user,null,null,200);
        assertThat(JSON.readTree(state.body()).path("data").path("initialized").asBoolean()).isFalse();assertThat(redis.keys("smart-mall:rag:guide:v1:*")).isEmpty();
        jdbc.update("UPDATE ai_chat_session SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE session_no=?",session);empty(call("expired-session-hidden","GET",path(session),user,null,null,200));
        jdbc.update("UPDATE ai_chat_session SET expires_at=NULL,status='CLOSED' WHERE session_no=?",session);empty(call("closed-session-hidden","GET",path(session),user,null,null,200));
        jdbc.update("UPDATE ai_chat_session SET status='ACTIVE',deleted_at=UTC_TIMESTAMP(3) WHERE session_no=?",session);empty(call("deleted-session-hidden","GET",path(session),user,null,null,200));
        Path output=Path.of("target/gates/guide-plan-history-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Real owner HTTP/JWT/MySQL projection, synthetic stored plans, Redis expiry/pause and SQL pool fault; no model/search calls",
                "limitations","Read projection fixture, not generation or frontend/retention/performance acceptance; historical cards do not authorize current purchase; first-page limit retained",
                "requests",observations,"facts",Map.of("messages",13,"available",3,"unavailable",4,"none",6,"citationsRetained",2,"guideStateKeys",0)));
    }
    ChatMessage append(String session,ConversationOwner owner,ChatSenderType sender,ChatMessageStatus status,String metadata){return conversations.appendMessage(session,owner,sender,"Synthetic historical message",status,ids.next(),0,metadata);}
    String envelope(Object plan,int round)throws Exception{return JSON.writeValueAsString(Map.of("guidePlan",plan,"guideRound",round,"guideSlots",Map.of("scenario","synthetic-hidden-marker"),"prompt","synthetic-hidden-marker"));}
    String path(String session){return "/assistant/sessions/"+session+"/messages";}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    JsonNode items(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data").path("items");}
    void empty(HttpResponse<String> response)throws Exception{assertThat(items(response).size()).isZero();assertThat(JSON.readTree(response.body()).path("data").path("hasMore").asBoolean()).isFalse();}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int expected)throws Exception{
        var b=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10));if(token!=null)b.header("Authorization",token);if(cookie!=null)b.header("Cookie",cookie);if(body!=null)b.header("Content-Type","application/json");
        var r=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(expected);
        if(path.contains("/messages") && expected==200)assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return r;
    }
}
