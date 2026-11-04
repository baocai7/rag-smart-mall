package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.application.GuideStateService;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false","smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class GuideStateHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PASSWORD="SyntheticGuide123!",ORIGIN="http://localhost:5173";
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_state_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired PasswordEncoder passwords;
    @Autowired GuideStateService service;
    @Autowired HikariDataSource pool;
    @Autowired org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=Collections.synchronizedList(new ArrayList<>());

    @Test @Timeout(120)
    void ownerScopedHttpStateResetsFenceOldWorkAndRedisLossNeverRestoresHistory()throws Exception{
        for(int n=1;n<=3;n++){
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic guide','ACTIVE')",927000+n,"guide_state_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",927000+n,n==3?"PLATFORM_ADMIN":"CUSTOMER");
        }
        String a=login(1),b=login(2),admin=login(3);
        var guest=guest("guest-one");var other=guest("guest-two");String id=guest.get(0),cookie=guest.get(1);
        call("missing-owner","GET",path(id),null,null,null,null,401);
        empty(call("guest-initial","GET",path(id),null,cookie,null,null,200));
        call("guest-horizontal-denial","GET",path(id),null,other.get(1),null,null,404);
        call("guest-origin-required","PUT",path(id),null,cookie,replace(null),null,403);
        call("guest-untrusted-origin","PUT",path(id),null,cookie,replace(null),"https://untrusted.invalid",403);
        var initial=call("guest-explicit-slots","PUT",path(id),null,cookie,replace(null),ORIGIN,200);String first=rev(initial);
        assertThat(data(initial).path("guideRound").asInt()).isZero();
        var forged=new LinkedHashMap<String,Object>(replace(first));forged.put("guideRound",999);
        call("client-cannot-set-round","PUT",path(id),null,cookie,forged,ORIGIN,400);
        var unchangedRound=call("round-unchanged-after-forgery","GET",path(id),null,cookie,null,null,200);String current=rev(unchangedRound);
        assertThat(current).isEqualTo(first);
        assertThat(data(unchangedRound).path("guideRound").asInt()).isZero();
        call("schema-budget-rejected","PUT",path(id),null,cookie,Map.of("expectedRevision",current,"guideSlots",Map.of("budgetMin",100,"budgetMax",10)),ORIGIN,400);
        var executor=Executors.newFixedThreadPool(2);
        try{
            var one=executor.submit(()->call("concurrent-one","PUT",path(id),null,cookie,replace(current),ORIGIN,-1));
            var two=executor.submit(()->call("concurrent-two","PUT",path(id),null,cookie,replace(current),ORIGIN,-1));
            assertThat(List.of(one.get().statusCode(),two.get().statusCode())).containsExactlyInAnyOrder(200,409);
        }finally{executor.shutdownNow();}
        var after=call("current-after-concurrent","GET",path(id),null,cookie,null,null,200);String beforeReset=rev(after);
        call("stale-reset-rejected","POST",path(id)+"/reset",null,cookie,Map.of("expectedRevision",current),ORIGIN,409);
        var reset=call("reset-empty-fence","POST",path(id)+"/reset",null,cookie,Map.of("expectedRevision",beforeReset),ORIGIN,200);
        assertThat(rev(reset)).isNotEqualTo(beforeReset);emptySlots(reset);
        call("old-revision-cannot-resurrect-after-reset","PUT",path(id),null,cookie,replace(beforeReset),ORIGIN,409);
        String own=create("user-session-a",a),second=create("user-session-b",a);
        call("other-user-denied","GET",path(own),b,null,null,null,404);
        call("admin-not-session-owner","GET",path(own),admin,null,null,null,403);
        var userState=call("user-slots","PUT",path(own),a,null,replace(null),null,200);
        empty(call("same-user-other-session-isolated","GET",path(second),a,null,null,null,200));
        String revision=rev(userState);var owner=new ConversationOwner(927001L,null);String atLimit;
        asUser(a);
        try {
            for(int round=1;round<=5;round++){
                var next=service.advance(own,owner,revision,new GuideSlots("7",null,null,"commute",Map.of(),List.of(),false));
                assertThat(next.guideRound()).isEqualTo(round);revision=next.revision();
            }
            atLimit=revision;
            assertThatThrownBy(()->service.advance(own,owner,atLimit,GuideSlots.empty())).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        var held=call("slot-edit-cannot-reset-round-limit","PUT",path(own),a,null,replace(atLimit),null,200);
        assertThat(data(held).path("guideRound").asInt()).isEqualTo(5);
        var userReset=call("user-reset-round-zero","POST",path(own)+"/reset",a,null,Map.of("expectedRevision",rev(held)),null,200);emptySlots(userReset);
        String old=rev(userReset),key=key(own);
        assertThat(redis.getExpire(key,TimeUnit.MILLISECONDS)).isBetween(1L,1800000L);
        redis.expire(key,Duration.ofMillis(150));Thread.sleep(300);
        empty(call("expired-short-state-no-history-fallback","GET",path(own),a,null,null,null,200));
        call("old-revision-after-expiry-rejected","PUT",path(own),a,null,replace(old),null,409);
        var fresh=call("fresh-after-expiry","PUT",path(own),a,null,replace(null),null,200);assertThat(rev(fresh)).isNotEqualTo(old);
        var beforeClaim=call("nonempty-guest-slots-before-claim","PUT",path(id),null,cookie,replace(rev(reset)),ORIGIN,200);
        assertThat(data(beforeClaim).path("guideSlots").path("categoryId").asText()).isEqualTo("7");
        call("claim-guest-to-user","POST","/assistant/sessions/"+id+"/claim",a,cookie,Map.of(),null,200);
        call("old-guest-owner-denied-after-claim","GET",path(id),null,cookie,null,null,404);
        empty(call("new-owner-no-implicit-guest-preferences","GET",path(id),a,null,null,null,200));
        jdbc.update("UPDATE ai_chat_session SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE session_no=?",second);
        call("expired-session-denied","GET",path(second),a,null,null,null,404);
        jdbc.update("UPDATE ai_chat_session SET expires_at=NULL,deleted_at=UTC_TIMESTAMP(3) WHERE session_no=?",second);
        call("deleted-session-denied","GET",path(second),a,null,null,null,404);
        jdbc.update("UPDATE ai_chat_session SET status='CLOSED' WHERE session_no=?",other.get(0));
        call("closed-session-denied","GET",path(other.get(0)),null,other.get(1),null,null,404);
        var fault=guest("fault-guest");String fid=fault.get(0),fcookie=fault.get(1);
        call("fault-state-seeded","PUT",path(fid),null,fcookie,replace(null),ORIGIN,200);
        String fkey=key(fid),raw=redis.opsForValue().get(fkey);
        redis.opsForValue().set(fkey,"{corrupt",Duration.ofMinutes(1));
        call("corrupt-cache-not-empty-success","GET",path(fid),null,fcookie,null,null,503);
        redis.opsForValue().set(fkey,raw,Duration.ofMinutes(30));
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try{call("redis-outage-not-empty-success","GET",path(fid),null,fcookie,null,null,503);}
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        call("redis-recovered","GET",path(fid),null,fcookie,null,null,200);
        try(var one=pool.getConnection();var two=pool.getConnection()){
            call("ownership-database-unavailable","GET",path(fid),null,fcookie,null,null,503);
        }
        call("ownership-database-recovered","GET",path(fid),null,fcookie,null,null,200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.guide-state-output","target/gates/guide-state-http.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Real HTTP/login/JWT/guest cookies/MySQL ownership locks/Redis Lua CAS and TTL; synthetic isolated fixtures",
                "requests",observations,"facts",Map.of("serverRoundLimit",5,"concurrentSuccess",1,"concurrentConflict",1,"messageRows",0,"resetFencesOldWork",true,"claimDoesNotImportGuestState",true),
                "limitations","Explicit state endpoints only; server advance tested as application calls. No extraction, generated questions, candidate/RAG chat integration, metadata snapshots, provider or UI acceptance"));
    }
    Map<String,Object> replace(String revision){var body=new LinkedHashMap<String,Object>();body.put("expectedRevision",revision);body.put("guideSlots",Map.of("categoryId","7","budgetMin",80,"budgetMax",120,"scenario","commute","specs",Map.of("color","black"),"excludeBrands",List.of("Excluded"),"onlyInStock",true));return body;}
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,null,Map.of("account","guide_state_"+n,"password",PASSWORD),null,200)).path("accessToken").asText();}
    List<String> guest(String name)throws Exception{var r=call(name,"POST","/assistant/sessions",null,null,Map.of(),null,201);return List.of(data(r).path("sessionId").asText(),r.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    String create(String name,String token)throws Exception{return data(call(name,"POST","/assistant/sessions",token,null,Map.of(),null,201)).path("sessionId").asText();}
    void asUser(String token){
        var jwt=jwtDecoder.decode(token);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt, java.util.List.of()));
    }
    String path(String id){return "/assistant/sessions/"+id+"/guide-state";}
    String key(String no){long id=jdbc.queryForObject("SELECT id FROM ai_chat_session WHERE session_no=?",Long.class,no);var keys=redis.keys("smart-mall:rag:guide:v1:"+id+":*");assertThat(keys).hasSize(1);return keys.iterator().next();}
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    String rev(HttpResponse<String> r)throws Exception{return data(r).path("revision").asText();}
    void empty(HttpResponse<String> r)throws Exception{assertThat(data(r).path("initialized").asBoolean()).isFalse();assertThat(data(r).has("revision")).isFalse();emptySlots(r);}
    void emptySlots(HttpResponse<String> r)throws Exception{var d=data(r);assertThat(d.path("guideRound").asInt()).isZero();assertThat(d.path("guideSlots").path("specs").size()).isZero();assertThat(d.path("guideSlots").has("categoryId")).isFalse();}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,String origin,int status)throws Exception{
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));
        if(token!=null)req.header("Authorization","Bearer "+token);if(cookie!=null)req.header("Cookie",cookie);if(origin!=null)req.header("Origin",origin);
        if(body!=null)req.header("Content-Type","application/json");
        var r=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",r.statusCode()));
        if(status>=0)assertThat(r.statusCode()).as(name).isEqualTo(status);
        if(r.statusCode()==200 && path.contains("guide-state"))assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(r.body()).doesNotContain("jdbc:","synthetic-test","rag_guest_key","Hikari");return r;
    }
}
