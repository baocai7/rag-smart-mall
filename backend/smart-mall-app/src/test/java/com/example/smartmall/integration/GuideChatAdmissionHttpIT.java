package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.test.TestAccessTokens;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real HTTP/JWT/owner/MySQL/Redis/Chat transport. Retrieval is an explicitly synthetic registered evidence fixture. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false","smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.rag.stream.timeout=8s","smart-mall.rag.stream.pool-size=2","smart-mall.rag.stream.queue-capacity=4",
        "smart-mall.chat.model-name=synthetic-model","smart-mall.chat.api-key=synthetic-placeholder",
        "smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=6s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class GuideChatAdmissionHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String ORIGIN="http://localhost:5173",CONTENT="Synthetic guide warranty evidence.";
    static final long USER=932001;
    static final AtomicInteger CALLS=new AtomicInteger();
    static final AtomicReference<String> MODE=new AtomicReference<>("SUCCESS");
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();
    static final HttpServer MODEL=model();
    static final List<Map<String,Object>> OBSERVATIONS=new ArrayList<>();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("smart_mall_guide_chat_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationContext context;
    @Autowired GuideTurnTransactionService transactions;
    @Autowired RagStreamRecoveryService recovery;
    @MockitoBean RagKnowledgeRetrievalPort retrieval;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    String user;

    @BeforeEach void fixtures(){
        release.countDown();entered=new CountDownLatch(1);release=new CountDownLatch(1);MODE.set("SUCCESS");CALLS.set(0);
        jdbc.update("INSERT IGNORE INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,'guide_chat_owner','unused','Synthetic owner','ACTIVE')",USER);
        jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER'",USER);
        user=TestAccessTokens.bearerWithoutRoleClaims(context,USER);
        jdbc.update("INSERT IGNORE INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (932003,'guide-chat-fixture','FAQ','Synthetic guide manual',?)",USER);
        jdbc.update("INSERT IGNORE INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (932004,932003,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",CONTENT,CONTENT);
        jdbc.update("INSERT IGNORE INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,content_hash,status) VALUES (932005,932003,932004,1,'932004:1',UNHEX(SHA2(?,256)),'INDEXED')",CONTENT);
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) SELECT 932006,'SHOPPING_RAG','Synthetic guide prompt','Admission test',? WHERE NOT EXISTS(SELECT 1 FROM ai_prompt_template WHERE template_code='SHOPPING_RAG')",USER);
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) SELECT 932007,t.id,999,'Answer from {{context}}.',UNHEX(SHA2('fixture',256)),JSON_OBJECT(),'ACTIVE',? FROM ai_prompt_template t WHERE t.template_code='SHOPPING_RAG' AND NOT EXISTS(SELECT 1 FROM ai_prompt_version v WHERE v.template_id=t.id AND v.status='ACTIVE')",USER);
        String hash=jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=932005",String.class);
        when(retrieval.retrieve(any(),any())).thenReturn(new RetrievalResult(1,1,new Decision(DecisionType.ALLOW,List.of(
                new Candidate("932003","932004","932005",1,1,hash,CONTENT,0.9,true,null,CONTENT,"Synthetic guide manual",1)),"synthetic")));
    }
    @AfterEach void unblock(){release.countDown();}
    @AfterAll static void finish()throws Exception{
        MODEL.stop(0);MODEL_THREADS.shutdownNow();
        Path output=Path.of("target/gates/guide-chat-admission-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Real HTTP/JWT/MySQL ownership and durable generation claim, Redis state/replay and local synthetic Chat; registered synthetic retrieval fixture",
                "limitations","No actual ES candidate retrieval, guide prompt slots, questions/Top-3/reasons, browser, live provider, real process crash, multi-instance or exactly-once provider request guarantee",
                "requests",OBSERVATIONS));
    }

    @Test @Timeout(120)
    void guestAdmissionReplaysExactEventsBindsAllInputAndEnforcesRoundLimit()throws Exception{
        var s=session(null);var foreign=session(null);String revision=initialize(s);String id=UUID.randomUUID().toString();var body=body(s,id,revision);
        send("guide-missing-owner",s,null,null,body,null,401);
        send("guide-guest-origin-required",s,null,s.cookie(),body,null,403);
        send("guide-foreign-owner",s,null,foreign.cookie(),body,ORIGIN,404);
        var malformed=new LinkedHashMap<String,Object>(body);malformed.put("guideTurn",Map.of("requestId",id,"expectedRevision",revision,"guideRound",99));
        send("guide-client-round-rejected",s,null,s.cookie(),malformed,ORIGIN,400);
        var first=send("guide-first-completion",s,null,s.cookie(),body,ORIGIN,200);
        assertThat(eventTypes(first)).containsExactly("accepted","status","retrieval","status","token","citation","done");
        String message=header(first,"X-Assistant-Message-Id");assertThat(status(message)).isEqualTo("COMPLETED");
        var replay=send("guide-idempotent-replay",s,null,s.cookie(),body,ORIGIN,200);
        assertThat(replay.body()).isEqualTo(first.body());assertThat(CALLS.get()).isEqualTo(1);assertThat(count(s)).isEqualTo(2);
        assertSnapshot(message,1,id);
        for(String field:List.of("message","constraints","productId")){
            var changed=new LinkedHashMap<String,Object>(body);changed.put(field,field.equals("productId")?"1":"Changed synthetic input");
            send("guide-same-id-different-"+field,s,null,s.cookie(),changed,ORIGIN,409);
        }
        var current=state(s);reset(s,current.path("revision").asText());
        send("guide-historical-replay-after-reset",s,null,s.cookie(),body,ORIGIN,200);
        assertThat(state(s).path("guideRound").asInt()).isZero();assertThat(CALLS.get()).isEqualTo(1);
        initialize(s); // Explicitly re-enter preferences; replay after reset must not restore them.
        for(int round=1;round<=5;round++){
            String token=state(s).path("revision").asText();String turn=UUID.randomUUID().toString();
            var answer=send("guide-round-"+round,s,null,s.cookie(),body(s,turn,token),ORIGIN,200);assertSnapshot(header(answer,"X-Assistant-Message-Id"),round,turn);
        }
        send("guide-sixth-turn-conflict",s,null,s.cookie(),body(s,UUID.randomUUID().toString(),state(s).path("revision").asText()),ORIGIN,409);
        assertThat(CALLS.get()).isEqualTo(6);assertThat(count(s)).isEqualTo(12);
    }

    @Test @Timeout(60)
    void duplicateInflightRequestOnlyReplaysAndConcurrentNewIdsAdmitOne()throws Exception{
        var s=session(user);String revision=initialize(s);var body=body(s,UUID.randomUUID().toString(),revision);
        MODE.set("STALL");var executor=Executors.newFixedThreadPool(2);
        try{
            var original=executor.submit(()->send("guide-inflight-original",s,user,null,body,null,200));
            assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
            var replay=send("guide-inflight-replay",s,user,null,body,null,200);
            assertThat(eventTypes(replay)).contains("accepted").doesNotContain("done");assertThat(CALLS.get()).isEqualTo(1);
            release.countDown();assertThat(eventTypes(original.get())).contains("done");
            assertThat(count(s)).isEqualTo(2);
            var race=session(user);String base=initialize(race);
            var one=executor.submit(()->send("guide-race-one",race,user,null,body(race,UUID.randomUUID().toString(),base),null,-1));
            var two=executor.submit(()->send("guide-race-two",race,user,null,body(race,UUID.randomUUID().toString(),base),null,-1));
            assertThat(List.of(one.get().statusCode(),two.get().statusCode())).containsExactlyInAnyOrder(200,409);
            assertThat(count(race)).isEqualTo(2);assertThat(CALLS.get()).isEqualTo(2);
        }finally{release.countDown();executor.shutdownNow();}
    }

    @Test @Timeout(90)
    void retriesPendingProjectionButNeverReclaimsAnAmbiguousGenerationStart()throws Exception{
        var s=session(user);String revision=initialize(s),id=UUID.randomUUID().toString();var body=body(s,id,revision);
        var owner=new ConversationOwner(USER,null);
        asOwner();transactions.prepareChat(s.no(),owner,id,revision,"保修是什么",null,null);
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try{send("guide-redis-outage-after-sql-admission",s,user,null,body,null,503);}
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        send("guide-exact-retry-after-redis-recovery",s,user,null,body,null,200);
        assertThat(CALLS.get()).isEqualTo(1);assertThat(count(s)).isEqualTo(2);
        var lost=session(user);String base=initialize(lost),request=UUID.randomUUID().toString();
        asOwner();transactions.prepareChat(lost.no(),owner,request,base,"保修是什么",null,null);transactions.project(lost.no(),owner,request);
        var claimed=transactions.claimGeneration(lost.no(),owner,request);assertThat(claimed.claimed()).isTrue();
        var ambiguous=send("guide-claimed-before-stream-no-automatic-regeneration",lost,user,null,body(lost,request,base),null,409);
        assertThat(header(ambiguous,"X-Assistant-Message-Id")).isEqualTo(claimed.assistant().messageNo());
        assertThat(CALLS.get()).isEqualTo(1);assertThat(count(lost)).isEqualTo(2);
        jdbc.update("UPDATE ai_chat_message SET created_at=UTC_TIMESTAMP(3)-INTERVAL 1 HOUR WHERE message_no=?",claimed.assistant().messageNo());
        assertThat(recovery.recoverBatch()).isEqualTo(1);assertThat(status(claimed.assistant().messageNo())).isEqualTo("FAILED");
        send("guide-failed-claim-with-no-replay-stays-conflict",lost,user,null,body(lost,request,base),null,409);assertThat(CALLS.get()).isEqualTo(1);
        var superseded=session(user);String old=initialize(superseded),pendingId=UUID.randomUUID().toString();
        asOwner();transactions.prepareChat(superseded.no(),owner,pendingId,old,"保修是什么",null,null);
        reset(superseded,state(superseded).path("revision").asText());
        send("guide-pending-generation-fenced-by-reset",superseded,user,null,body(superseded,pendingId,old),null,409);
        assertThat(CALLS.get()).isEqualTo(1);
    }

    @Test @Timeout(90)
    void resetAndGuestClaimDuringProviderCallPreventAnswerFactsAndNeverRestart()throws Exception{
        for(boolean claim:List.of(false,true)){
            var s=session(null);String revision=initialize(s),id=UUID.randomUUID().toString();var body=body(s,id,revision);
            MODE.set("STALL");entered=new CountDownLatch(1);release=new CountDownLatch(1);
            var executor=Executors.newSingleThreadExecutor();
            try{
                var answer=executor.submit(()->send(claim?"guide-claimed-during-provider":"guide-reset-during-provider",s,null,s.cookie(),body,ORIGIN,200));
                assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
                String message=jdbc.queryForObject("SELECT assistant_message_no FROM ai_guide_turn_commit WHERE request_id=?",String.class,id);
                if(claim) callJson("guide-claim-while-generating","POST","/assistant/sessions/"+s.no()+"/claim",user,s.cookie(),Map.of(),null,200);
                else reset(s,state(s).path("revision").asText());
                release.countDown();assertThat(eventTypes(answer.get())).doesNotContain("done","citation");
                assertThat(status(message)).isEqualTo("CANCELLED");assertSnapshot(message,1,id);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE message_id=(SELECT id FROM ai_chat_message WHERE message_no=?)",Integer.class,message)).isZero();
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE assistant_message_id=(SELECT id FROM ai_chat_message WHERE message_no=?)",Integer.class,message)).isZero();
                send(claim?"guide-old-owner-after-claim":"guide-reset-cancelled-replay",s,null,s.cookie(),body,ORIGIN,claim?404:200);
                if(claim){
                    var now=new Session(s.no(),null,user);
                    assertThat(state(now).path("initialized").asBoolean()).isFalse();
                    send("guide-new-owner-cannot-import-guest-turn",now,user,null,body,null,409);
                }
            }finally{release.countDown();executor.shutdownNow();}
        }
        assertThat(CALLS.get()).isEqualTo(2);
    }

    private void asOwner(){
        String raw=user.startsWith("Bearer ")?user.substring(7):user;
        var jwt=context.getBean(org.springframework.security.oauth2.jwt.JwtDecoder.class).decode(raw);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,java.util.List.of()));
    }
    private Session session(String token)throws Exception{
        var response=callJson("guide-create-session","POST","/assistant/sessions",token,null,Map.of(),null,201);
        String no=JSON.readTree(response.body()).path("data").path("sessionId").asText();
        return new Session(no,response.headers().firstValue("Set-Cookie").map(v->v.split(";",2)[0]).orElse(null),token);
    }
    private String initialize(Session s)throws Exception{
        var current=state(s);var input=new LinkedHashMap<String,Object>();
        if (!current.path("revision").isNull() && !current.path("revision").isMissingNode()) input.put("expectedRevision",current.path("revision").asText());
        input.put("guideSlots",Map.of("categoryId","7","scenario","commute"));
        var response=callJson("guide-initialize-state","PUT","/assistant/sessions/"+s.no()+"/guide-state",s.token(),s.cookie(),input,s.cookie()==null?null:ORIGIN,200);
        return JSON.readTree(response.body()).path("data").path("revision").asText();
    }
    private JsonNode state(Session s)throws Exception{return JSON.readTree(callJson("guide-current-state","GET","/assistant/sessions/"+s.no()+"/guide-state",s.token(),s.cookie(),null,null,200).body()).path("data");}
    private void reset(Session s,String revision)throws Exception{callJson("guide-reset","POST","/assistant/sessions/"+s.no()+"/guide-state/reset",s.token(),s.cookie(),Map.of("expectedRevision",revision),s.cookie()==null?null:ORIGIN,200);}
    private Map<String,Object> body(Session s,String id,String revision){return Map.of("sessionId",s.no(),"message","保修是什么","guideTurn",Map.of("requestId",id,"expectedRevision",revision));}
    private HttpResponse<String> send(String name,Session s,String token,String cookie,Object body,String origin,int status)throws Exception{return callJson(name,"POST","/assistant/chat/stream",token,cookie,body,origin,status);}
    private HttpResponse<String> callJson(String name,String method,String path,String token,String cookie,Object body,String origin,int status)throws Exception{
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(12));
        if(token!=null)request.header("Authorization",token);if(cookie!=null)request.header("Cookie",cookie);if(origin!=null)request.header("Origin",origin);
        if(body!=null)request.header("Content-Type","application/json");
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        synchronized(OBSERVATIONS){OBSERVATIONS.add(Map.of("case",name,"status",response.statusCode(),"events",eventTypes(response)));}
        if(status!=-1)assertThat(response.statusCode()).as(name).isEqualTo(status);
        if(response.statusCode()>=400)assertThat(JSON.readTree(response.body()).path("code").asText()).startsWith("ERR-");return response;
    }
    private List<String> eventTypes(HttpResponse<String> response){return response.body().lines().filter(l->l.startsWith("event:")).map(l->l.substring(6).strip()).toList();}
    private String header(HttpResponse<?> response,String name){return response.headers().firstValue(name).orElseThrow();}
    private int count(Session s){return jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=?",Integer.class,s.no());}
    private String status(String message){return jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?",String.class,message);}
    private void assertSnapshot(String message,int round,String id)throws Exception{
        var data=JSON.readTree(jdbc.queryForObject("SELECT metadata_json FROM ai_chat_message WHERE message_no=?",String.class,message));
        assertThat(data.path("guideTurnId").asText()).isEqualTo(id);assertThat(data.path("guideRound").asInt()).isEqualTo(round);
        assertThat(data.path("guideSlots").path("scenario").asText()).isEqualTo("commute");
    }
    private static HttpServer model(){try{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        server.createContext("/v1/chat/completions",exchange->{try(exchange){exchange.getRequestBody().readAllBytes();CALLS.incrementAndGet();
            if(MODE.get().equals("STALL")){entered.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
            byte[] data="data: {\"choices\":[{\"delta\":{\"content\":\"Synthetic guide answer\"}}]}\n\ndata: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","text/event-stream");exchange.sendResponseHeaders(200,data.length);exchange.getResponseBody().write(data);}});
        server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    record Session(String no,String cookie,String token){}
}
