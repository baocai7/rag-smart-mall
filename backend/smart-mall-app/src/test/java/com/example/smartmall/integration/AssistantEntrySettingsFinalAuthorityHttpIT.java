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
        "smart-mall.model.daily-budget.chat-calls=100", "smart-mall.model.daily-budget.embedding-calls=1000", "smart-mall.chat.request-timeout=6s", "smart-mall.chat.max-retries=0", "smart-mall.rag.stream.timeout=20s", "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class AssistantEntrySettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticAssistantEntryFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("assistant_entry_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.chat.base-url",AssistantEntrySettingsFinalAuthorityHttpIT::providerUrl);
        r.add("smart-mall.chat.api-key",()->"synthetic-entry-placeholder");
        r.add("smart-mall.chat.model-name",()->"synthetic-entry-model");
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
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.example.smartmall.rag.application.RagKnowledgeRetrievalPort retrieval;
    static final String KEY="assistant.entry-flags";
    static final String CONTENT="Synthetic entry gate warranty evidence.";
    static final String ORIGIN="http://localhost:5173";
    static com.sun.net.httpserver.HttpServer provider;
    static java.util.concurrent.ExecutorService threads;
    static final java.util.concurrent.atomic.AtomicInteger CALLS=new java.util.concurrent.atomic.AtomicInteger();
    static final java.util.concurrent.atomic.AtomicBoolean HOLD=new java.util.concurrent.atomic.AtomicBoolean(false);
    static final java.util.concurrent.CountDownLatch ENTERED=new java.util.concurrent.CountDownLatch(1), RELEASE=new java.util.concurrent.CountDownLatch(1);
    final List<Map<String,Object>> facts=new ArrayList<>();
    static synchronized String providerUrl(){if(provider==null)try{
        provider=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        threads=java.util.concurrent.Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"synthetic-entry-provider");t.setDaemon(true);return t;});provider.setExecutor(threads);
        provider.createContext("/v1/chat/completions",exchange->{CALLS.incrementAndGet();try{
            exchange.getRequestBody().readAllBytes();exchange.getResponseHeaders().set("Content-Type","text/event-stream");exchange.sendResponseHeaders(200,0);
            var out=exchange.getResponseBody();out.write(": ready\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
            if(HOLD.get()){ENTERED.countDown();if(!RELEASE.await(12,java.util.concurrent.TimeUnit.SECONDS))throw new java.io.IOException("Synthetic release timeout");}
            out.write("data: {\"choices\":[{\"delta\":{\"content\":\"Synthetic entry answer\"}}]}\n\ndata: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
        }catch(InterruptedException e){Thread.currentThread().interrupt();}catch(java.io.IOException e){/* Cancellation closes only this synthetic exchange. */}finally{exchange.close();}});
        provider.start();
    }catch(java.io.IOException e){throw new IllegalStateException("Synthetic provider failed",e);}return "http://127.0.0.1:"+provider.getAddress().getPort()+"/v1";}
    @AfterAll static void closeProvider(){RELEASE.countDown();if(provider!=null)provider.stop(0);if(threads!=null)threads.shutdownNow();}
    @Test @Timeout(180)
    void entrySwitchesGateNewPostsWhileAcceptedStreamsAndOwnedReadsSurvive()throws Exception{
        fixtures();String admin=login(1),user=login(2),operator=login(3),otherAdmin=login(4),otherUser=login(5);
        assertCapabilities(null,null,true,true,true,"public-compatible-default");
        request("anonymous-management",null,null,"GET",settings(),null,401);
        request("operator-management-denied",operator,null,"POST",settings(),body(0,false,false,false),403);
        String forged=issuer.issue(951003,"synthetic-entry-forged",List.of("PLATFORM_ADMIN")).value();request("high-claim-denied",forged,null,"GET",settings(),null,403);
        var userSession=data(request("create-user-session",user,null,"POST","/api/v1/assistant/sessions","{}",201)).path("sessionId").asText();
        var guestResponse=request("create-guest-session",null,null,"POST","/api/v1/assistant/sessions","{}",201);
        String guestSession=data(guestResponse).path("sessionId").asText(), cookie=guestResponse.headers().allValues("Set-Cookie").stream().filter(s->s.startsWith("rag_guest_key=")).findFirst().orElseThrow().split(";",2)[0];
        var guestCompleted=request("default-guest-chat",null,cookie,"POST",stream(),chat(guestSession),200);assertCompleted(guestCompleted);
        String guestTrace=traceOf(guestCompleted);
        var put=JSON.createObjectNode();put.putNull("expectedRevision");put.putObject("guideSlots").put("budgetMax",100);
        var seededState=data(request("explicit-initial-guide-preference",user,null,"PUT",state(userSession),put.toString(),200));String revision=seededState.path("revision").asText();
        HOLD.set(true);var running=http.sendAsync(build(user,null,"POST",stream(),chat(userSession)),HttpResponse.BodyHandlers.ofString());
        assertThat(ENTERED.await(5,java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        var v1=request("disable-only-chat-while-stream-held",admin,null,"POST",settings(),body(0,false,true,true),200);assertAudit(1,v1);
        HOLD.set(false);RELEASE.countDown();var completed=running.get(12,java.util.concurrent.TimeUnit.SECONDS);observations.add(Map.of("case","accepted-stream-finishes-after-switch","status",completed.statusCode()));assertThat(completed.statusCode()).isEqualTo(200);assertCompleted(completed);String userTrace=traceOf(completed);
        assertThat(CALLS.get()).isEqualTo(2);
        var stable=generationFacts();
        request("new-user-chat-disabled",user,null,"POST",stream(),chat(userSession),503);
        var guestBlocked=request("new-guest-chat-disabled",null,cookie,"POST",stream(),chat(guestSession),503);assertThat(guestBlocked.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(generationFacts()).isEqualTo(stable);facts.add(Map.of("case","disabled-chat-no-generation-side-effects","snapshot",stable));
        var previewBody=JSON.createObjectNode().put("expectedRevision",revision).put("message","清空预算").put("updateMode","MERGE");
        var preview=data(request("guide-independent-of-chat-toggle",user,null,"POST",proposals(userSession),previewBody.toString(),200));
        assertThat(preview.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(preview.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");
        String confirm=JSON.writeValueAsString(Map.of("proposalToken",preview.path("proposalToken").asText(),"expectedRevision",preview.path("expectedRevision").asText(),"confirmed",true));
        var confirmed=data(request("guide-confirmation-while-chat-disabled",user,null,"POST",proposals(userSession)+"/confirm",confirm,200));String confirmedRevision=confirmed.path("revision").asText();
        assertThat(confirmed.path("guideRound").asInt()).isZero();assertThat(CALLS.get()).isEqualTo(2);
        var v2=request("chat-on-guide-and-guest-off",admin,null,"POST",settings(),body(1,true,false,false),200);assertAudit(2,v2);
        assertCapabilities(null,null,true,false,false,"public-independent-switches");
        var second=request("authenticated-chat-remains-enabled",user,null,"POST",stream(),chat(userSession),200);assertCompleted(second);assertThat(CALLS.get()).isEqualTo(3);
        stable=generationFacts();var currentState=data(request("read-state-before-blocked-guide",user,null,"GET",state(userSession),null,200));
        request("guest-flag-blocks-standard-chat",null,cookie,"POST",stream(),chat(guestSession),503);
        var guide=JSON.readTree(chat(userSession));((com.fasterxml.jackson.databind.node.ObjectNode)guide).putObject("guideTurn").put("requestId",UUID.randomUUID().toString()).put("expectedRevision",confirmedRevision);
        request("guide-chat-blocked-before-admission",user,null,"POST",stream(),guide.toString(),503);
        request("guide-preview-blocked",user,null,"POST",proposals(userSession),previewBody.toString(),503);
        request("confirmation-post-retry-also-blocked",user,null,"POST",proposals(userSession)+"/confirm",confirm,503);
        request("guest-guide-preview-blocked",null,cookie,"POST",proposals(guestSession),JSON.createObjectNode().put("message","清空预算").put("updateMode","MERGE").putNull("expectedRevision").toString(),503);
        request("customer-cannot-publish-switches",user,null,"POST",settings(),body(2,false,false,false),403);
        assertThat(generationFacts()).isEqualTo(stable);assertThat(data(request("blocked-guide-state-unchanged",user,null,"GET",state(userSession),null,200))).isEqualTo(currentState);
        var v3=request("disable-all-new-entries",admin,null,"POST",settings(),body(2,false,false,false),200);assertAudit(3,v3);
        assertCapabilities(null,null,false,false,false,"public-all-disabled");
        request("all-disabled-user-chat",user,null,"POST",stream(),chat(userSession),503);
        request("all-disabled-guide-post",user,null,"POST",stream(),guide.toString(),503);
        var userHistory=data(request("owned-history-survives",user,null,"GET","/api/v1/assistant/sessions/"+userSession+"/messages",null,200));assertThat(userHistory.path("items").size()).isEqualTo(4);
        var guestHistory=data(request("owned-guest-history-survives",null,cookie,"GET","/api/v1/assistant/sessions/"+guestSession+"/messages",null,200));assertThat(guestHistory.path("items").size()).isEqualTo(2);
        assertCompleted(request("owned-user-replay-survives",user,null,"GET",replay(userTrace),null,200));
        assertCompleted(request("owned-guest-replay-survives",null,cookie,"GET",replay(guestTrace),null,200));
        request("replay-still-rejects-other-user",otherUser,null,"GET",replay(userTrace),null,404);
        String foreignCookie="rag_guest_key="+Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);
        request("replay-still-rejects-other-guest",null,foreignCookie,"GET",replay(guestTrace),null,404);
        var reset=data(request("state-reset-allowed-while-disabled",user,null,"POST",state(userSession)+"/reset",JSON.writeValueAsString(Map.of("expectedRevision",confirmedRevision)),200));assertThat(reset.path("revision").asText()).isNotEqualTo(confirmedRevision);assertThat(reset.path("guideRound").asInt()).isZero();
        assertThat(generationFacts()).isEqualTo(stable);facts.add(Map.of("case","old-streams-history-replay-survive-entry-disable","snapshot",stable));
        request("public-query-rejected",null,null,"GET",caps()+"?configKey=other",null,400);
        request("admin-query-rejected",admin,null,"GET",settings()+"?role=PLATFORM_ADMIN",null,400);
        for(String invalid:List.of("{}","null",body(3,true,true,true)+" {}",body(3,true,true,true).replace("\"confirmed\":true","\"confirmed\":false"),body(3,true,true,true).replace("\"aiChat\":true","\"aiChat\":\"true\""),body(3,true,true,true).replace("{","{\"confirmed\":true,"),body(3,true,true,true).replace("{","{\"key\":\"other\",")))request("strict-body-"+observations.size(),admin,null,"POST",settings(),invalid,400);
        jdbc.update("UPDATE synthetic_entry_fault SET enabled=1 WHERE id=1");request("audit-failure-rolls-back-version",admin,null,"POST",settings(),body(3,true,true,true),503);assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);jdbc.update("UPDATE synthetic_entry_fault SET enabled=0 WHERE id=1");
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 951001)).isEqualTo(1);
        try{request("same-jwt-actor-role-revoked-read",admin,null,"GET",settings(),null,403);request("same-jwt-actor-role-revoked-publish",admin,null,"POST",settings(),body(3,true,true,true),403);assertCapabilities(null,null,false,false,false,"public-projection-does-not-need-config-permission");}
        finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 951001);}
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('aiChat','false','aiGuide',false,'guestAiChat',false) WHERE config_key=? AND status='ACTIVE'",KEY);
        request("corrupt-public-settings-fail-closed",null,null,"GET",caps(),null,503);request("corrupt-entry-fails-before-generation",user,null,"POST",stream(),chat(userSession),503);assertThat(generationFacts()).isEqualTo(stable);
        jdbc.update("UPDATE sys_config SET value_json=CAST(? AS JSON) WHERE config_key=? AND status='ACTIVE'",flags(false,false,false),KEY);
        try(var one=pool.getConnection();var two=pool.getConnection()){request("database-unavailable-is-not-default-on",admin,null,"GET",settings(),null,503);}
        request("database-recovery",admin,null,"GET",settings(),null,200);
        var a=http.sendAsync(build(admin,null,"POST",settings(),body(3,true,false,false)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build(otherAdmin,null,"POST",settings(),body(3,false,true,false)),HttpResponse.BodyHandlers.ofString());
        var one=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var two=b.get(10,java.util.concurrent.TimeUnit.SECONDS);observations.add(Map.of("case","concurrent-publication-a","status",one.statusCode()));observations.add(Map.of("case","concurrent-publication-b","status",two.statusCode()));assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);
        assertThat(versions()).isEqualTo(4);assertThat(audits()).isEqualTo(4);var winner=data(one.statusCode()==200?one:two).path("flags");assertThat(data(request("public-flags-match-published-winner",null,null,"GET",caps(),null,200))).isEqualTo(winner);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(1);
        assertThat(generationFacts()).isEqualTo(stable);assertThat(budget.snapshot().chatUsed()).isEqualTo(3);assertThat(budget.snapshot().embeddingUsed()).isZero();
    }
    void fixtures(){
        for(int n=1;n<=5;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic entry settings','ACTIVE')",951000+n,"assistant_entry_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",951000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN","CUSTOMER").get(n-1));}
        jdbc.update("INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type) VALUES (95200002,'synthetic-entry','entry.txt','entry.txt','text/plain',100,UNHEX(SHA2('entry-fixture',256)),'KNOWLEDGE')");
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (95200003,'synthetic-entry','MANUAL','Synthetic gate evidence',951001)");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status) VALUES (95200004,95200003,1,95200002,UNHEX(SHA2('entry-fixture',256)),'ACTIVE')");
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,content_hash,status) VALUES (95200005,95200003,95200004,1,'95200004:1',UNHEX(SHA2(?,256)),'INDEXED')",CONTENT);
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) SELECT 95200006,'SHOPPING_RAG','Synthetic entry prompt','Entry test',951001 WHERE NOT EXISTS (SELECT 1 FROM ai_prompt_template WHERE template_code='SHOPPING_RAG')");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) SELECT 95200007,t.id,999,'Answer from {{context}}.',UNHEX(SHA2('Answer from {{context}}.',256)),JSON_OBJECT(),'ACTIVE',951001 FROM ai_prompt_template t WHERE t.template_code='SHOPPING_RAG' AND NOT EXISTS (SELECT 1 FROM ai_prompt_version v WHERE v.template_id=t.id AND v.status='ACTIVE')");
        String hash=jdbc.queryForObject("SELECT LOWER(HEX(content_hash)) FROM ai_knowledge_chunk WHERE id=95200005",String.class);
        var candidate=new com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.Candidate("95200003","95200004","95200005",1,1,hash,CONTENT,0.9,true,null,CONTENT,"Synthetic gate evidence",1);
        org.mockito.Mockito.when(retrieval.retrieve(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any())).thenReturn(new com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.RetrievalResult(1,2,new com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.Decision(com.example.smartmall.rag.application.RagKnowledgeRetrievalPort.DecisionType.ALLOW,List.of(candidate),"synthetic")));
        jdbc.execute("CREATE TABLE synthetic_entry_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_entry_fault VALUES(1,0)");
        jdbc.execute("CREATE TRIGGER reject_synthetic_entry_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='ASSISTANT_ENTRY_FLAGS' AND NEW.actor_user_id IN (951001,951004) AND (SELECT enabled FROM synthetic_entry_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic entry audit refusal'; END IF; END");
    }
    String settings(){return "/api/v1/admin/platform/assistant-entry-settings";}String caps(){return "/api/v1/assistant/capabilities";}String stream(){return "/api/v1/assistant/chat/stream";}String state(String s){return "/api/v1/assistant/sessions/"+s+"/guide-state";}String proposals(String s){return "/api/v1/assistant/sessions/"+s+"/guide-proposals";}String replay(String trace){return stream()+"/"+trace+"/replay";}
    String flags(boolean a,boolean b,boolean c){return "{\"aiChat\":"+a+",\"aiGuide\":"+b+",\"guestAiChat\":"+c+"}";}String body(int v,boolean a,boolean b,boolean c){return "{\"confirmed\":true,\"expectedVersion\":"+v+",\"aiChat\":"+a+",\"aiGuide\":"+b+",\"guestAiChat\":"+c+"}";}
    String chat(String s)throws Exception{return JSON.writeValueAsString(Map.of("sessionId",s,"message","保修政策是什么"));}
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ASSISTANT_ENTRY_FLAGS'",Integer.class);}
    Map<String,Integer> generationFacts(){Map<String,Integer> m=new LinkedHashMap<>();for(String table:List.of("ai_chat_message","ai_trace","ai_message_citation","ai_guide_turn_commit"))m.put(table,jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class));m.put("providerHttp",CALLS.get());m.put("chatUsed",budget.snapshot().chatUsed());return Map.copyOf(m);}
    void assertCapabilities(String token,String cookie,boolean a,boolean b,boolean c,String name)throws Exception{var n=data(request(name,token,cookie,"GET",caps(),null,200));Set<String> fields=new HashSet<>();n.fieldNames().forEachRemaining(fields::add);assertThat(fields).containsExactlyInAnyOrder("aiChat","aiGuide","guestAiChat");assertThat(n.path("aiChat").isBoolean()).isTrue();assertThat(n.path("aiChat").booleanValue()).isEqualTo(a);assertThat(n.path("aiGuide").booleanValue()).isEqualTo(b);assertThat(n.path("guestAiChat").booleanValue()).isEqualTo(c);}
    List<JsonNode> eventData(String raw,String kind)throws Exception{List<JsonNode> result=new ArrayList<>();String current="";for(String line:raw.split("\\R")){if(line.startsWith("event:"))current=line.substring(6).trim();else if(line.startsWith("data:")&&current.equals(kind))result.add(JSON.readTree(line.substring(5).trim()));}return result;}
    void assertCompleted(HttpResponse<String> r)throws Exception{assertThat(eventData(r.body(),"token")).isNotEmpty();assertThat(eventData(r.body(),"citation")).hasSize(1);assertThat(eventData(r.body(),"done")).hasSize(1);assertThat(eventData(r.body(),"error")).isEmpty();}
    String traceOf(HttpResponse<String> r)throws Exception{String message=eventData(r.body(),"accepted").getFirst().path("messageId").asText();return jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?",String.class,message);}
    void assertAudit(int v,HttpResponse<String> r){var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='ASSISTANT_ENTRY_FLAGS' AND c.config_key=? AND c.version_no=?",KEY,v);assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(951001);assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("trace_id",r.headers().firstValue("X-Trace-Id").orElseThrow());}
    @AfterEach void archive()throws Exception{RELEASE.countDown();Path out=Path.of(System.getProperty("smartmall.gate.assistant-entry-settings-actor-final-authority-output","target/gates/assistant-entry-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"facts",facts,"syntheticChatHttp",CALLS.get(),"scope","Actual app HTTP/settings/SSE/admission/history/SQL/Redis; synthetic retrieval fixture and loopback Chat provider; no ES recall/quality or formal provider acceptance"));}
    String login(int n)throws Exception{var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","assistant_entry_"+n,"password",PASSWORD)))).build();var r=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",r.statusCode()));assertThat(r.statusCode()).isEqualTo(200);return data(r).path("accessToken").asText();}
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    HttpRequest build(String token,String cookie,String method,String path,String body){var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(15));if(token!=null)b.header("Authorization","Bearer "+token);if(cookie!=null)b.header("Cookie",cookie);if(!method.equals("GET"))b.header("Origin",ORIGIN);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build();}
    HttpResponse<String> request(String name,String token,String cookie,String method,String path,String body,int status)throws Exception{var r=http.send(build(token,cookie,method,path,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name+" "+r.body()).isEqualTo(status);assertThat(r.body()).doesNotContain("value_cipher","value_json","created_by","synthetic entry audit refusal","SQLSTATE","jdbc:","apiKey","baseUrl");if(status==503)assertThat(JSON.readTree(r.body()).path("code").asText()).isEqualTo("ERR-009");return r;}
}
