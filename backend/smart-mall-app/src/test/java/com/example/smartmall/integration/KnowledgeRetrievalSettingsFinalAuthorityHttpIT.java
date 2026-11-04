package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.*;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** No business mocks: HTTP owner/slots/SQL messages, real ES/IK and production local synthetic Chat/Embedding clients. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=knowledge-retrieval-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=5s","smart-mall.rag.stream.timeout=10s",
        "smart-mall.embedding.request-timeout=2s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class KnowledgeRetrievalSettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();static final String ORIGIN="http://localhost:5173";
    static final AtomicInteger EMBEDDING=new AtomicInteger(),CHAT=new AtomicInteger();
    static final AtomicBoolean HOLD=new AtomicBoolean();
    static final AtomicReference<List<Double>> VECTOR=new AtomicReference<>(List.of(1.0,0.0));
    static final List<Integer> PROMPT_COUNTS=new CopyOnWriteArrayList<>();
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("knowledge_retrieval_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(name->false)
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ElasticsearchClient es;
    @Autowired ProductSearchIndexProvisioner products;
    @Autowired KnowledgeSearchIndexProvisioner knowledge;
    @Autowired PasswordEncoder passwords;
    @Autowired AccessTokenIssuer issuer;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    final List<Map<String,Object>> routeFacts=Collections.synchronizedList(new ArrayList<>());
    final AtomicBoolean changeGroupDuringRead=new AtomicBoolean(),changeCitationDuringRead=new AtomicBoolean(),changeGroupDuringGuide=new AtomicBoolean();
    String adminToken;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ElasticsearchKnowledgeSearchStore searchStore;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean com.example.smartmall.admin.infrastructure.JdbcKnowledgeRetrievalSettingsRepository policyRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean com.example.smartmall.admin.infrastructure.JdbcAnswerCitationSettingsRepository citationRepository;
    static final String KEY="rag.knowledge-retrieval-policy",PASSWORD="SyntheticKnowledgeRetrievalFence123!",SETTINGS="/admin/platform/knowledge-retrieval-settings";
    boolean completed;
    @AfterAll static void closeModel(){release.countDown();MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    @Test @Timeout(180)
    void publishedPolicyControlsRealRoutesCosineGateAndWholeAnswerSnapshots()throws Exception {
        fixtures();adminToken=login(1);String admin=adminToken,customer=login(2),operator=login(3),secondAdmin=login(4);
        installObservers();
        call("anonymous-read","GET",SETTINGS,null,null,401);call("customer-read","GET",SETTINGS,customer,null,403);call("operator-publish","POST",SETTINGS,operator,body(0,"0.5",2,7),403);
        var initial=data(call("legacy-reference-baseline","GET",SETTINGS,admin,null,200));assertThat(initial.path("effective").path("source").asText()).isEqualTo("LEGACY_ACTIVE_KEY_SET");assertThat(initial.path("effective").path("version").asInt()).isZero();
        var session=session(customer);answer("legacy-default-five",session,customer,5);citation(admin,0,10);
        VECTOR.set(List.of(.6,.8));refused("cosine-point-six-below-default-point-seven-two",session,customer);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('value',0.5) WHERE config_key='rag.similarity_threshold' AND status='ACTIVE'");
        answer("legacy-keys-consumed-before-group-publication",session,customer,10);
        int beforeModel=CHAT.get()+EMBEDDING.get(),beforeRoutes=routeFacts.size();jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('value',0) WHERE config_key='rag.knn_top_k' AND status='ACTIVE'");
        call("partial-invalid-legacy-withheld","GET",SETTINGS,admin,null,503);dependency("bad-legacy-stops-before-model",session,customer);assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('value',10) WHERE config_key='rag.knn_top_k' AND status='ACTIVE'");
        publish(admin,0,"0.5",2,7);answer("independent-route-limits-seven-semantic-evidence",session,customer,7);checkRoutes(2,7);
        publish(admin,1,"0.7",2,7);refused("raised-cosine-threshold-withholds-chat",session,customer);checkRoutes(2,7);
        publish(admin,2,"0.5",9,1);answer("one-semantic-hit-despite-nine-keyword-hits",session,customer,1);checkRoutes(9,1);
        publish(admin,3,"0.5",10,10);HOLD.set(true);entered=new CountDownLatch(1);release=new CountDownLatch(1);
        var inFlight=http.sendAsync(build("POST","/assistant/chat/stream",customer,chat(session)),HttpResponse.BodyHandlers.ofString());assertThat(entered.await(8,TimeUnit.SECONDS)).isTrue();assertThat(PROMPT_COUNTS.getLast()).isEqualTo(10);
        try{publish(admin,4,"0.7",1,1);}finally{HOLD.set(false);release.countDown();}
        var ten=inFlight.get(10,TimeUnit.SECONDS);requests.add(Map.of("case","inflight-answer-retains-policy-and-ten-citations","status",ten.statusCode()));assertThat(ten.statusCode()).isEqualTo(200);assertAnswer(ten,10);
        String tenMessage=event(ten,"accepted").path("messageId").asText();var oldTen=message(history("ten-history-before-source-disable",session,customer),tenMessage).deepCopy();
        refused("next-answer-adopts-raised-threshold",session,customer);checkRoutes(1,1);
        beforeModel=CHAT.get()+EMBEDDING.get();beforeRoutes=routeFacts.size();changeGroupDuringRead.set(true);dependency("group-change-during-snapshot-withheld",session,customer);assertThat(changeGroupDuringRead).isFalse();assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        changeCitationDuringRead.set(true);dependency("citation-change-during-snapshot-withheld",session,customer);assertThat(changeCitationDuringRead).isFalse();assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        answer("next-answer-uses-coherent-new-policy-and-citation-one",session,customer,1);citation(admin,2,3);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('similarityThreshold',1.1,'bm25TopK',2,'knnTopK',7) WHERE config_key=? AND status='ACTIVE'",KEY);
        beforeModel=CHAT.get()+EMBEDDING.get();beforeRoutes=routeFacts.size();call("bad-group-withheld","GET",SETTINGS,admin,null,503);dependency("bad-group-stops-before-model",session,customer);assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(beforeModel);assertThat(routeFacts).hasSize(beforeRoutes);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('similarityThreshold',0.5,'bm25TopK',2,'knnTopK',7) WHERE config_key=? AND status='ACTIVE'",KEY);
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id BETWEEN 998201 AND 998212");
        var guideSession=session(customer);preferences(guideSession,customer);changeGroupDuringGuide.set(true);
        var guideLow=guide(guideSession,customer,3);assertThat(changeGroupDuringGuide).isFalse();String guideMessage=event(guideLow,"accepted").path("messageId").asText();var originalGuide=message(history("guide-low-policy-history",guideSession,customer),guideMessage).deepCopy();
        guide(guideSession,customer,0);assertThat(message(history("guide-old-history-after-raised-policy",guideSession,customer),guideMessage)).isEqualTo(originalGuide);assertThat(message(history("normal-old-ten-history-after-source-disable",session,customer),tenMessage)).isEqualTo(oldTen);
        int models=CHAT.get()+EMBEDDING.get();String trace=jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?",String.class,guideMessage);assertThat(call("old-guide-replay-retains-policy","GET","/assistant/chat/stream/"+trace+"/replay",customer,null,200).body()).isEqualTo(guideLow.body());assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(models);
        call("unknown-query","GET",SETTINGS+"?key=other",admin,null,400);
        for(Object invalid:List.of(Map.of(),Map.of("confirmed",false,"expectedVersion",7,"similarityThreshold",.5,"bm25TopK",2,"knnTopK",7),body(7,"-0.1",2,7),body(7,"1.1",2,7),body(7,"0.1234567",2,7),body(7,"0.5",0,7),body(7,"0.5",2,11),Map.of("confirmed",true,"expectedVersion",7,"similarityThreshold",.5,"bm25TopK",2.0,"knnTopK",7)))call("strict-body-"+requests.size(),"POST",SETTINGS,admin,invalid,400);
        raw("decimal-not-rounded-to-six-places",admin,"{\"confirmed\":true,\"expectedVersion\":7,\"similarityThreshold\":0.72000000000000001,\"bm25TopK\":2,\"knnTopK\":7}",400);
        raw("duplicate-json",admin,"{\"confirmed\":true,\"expectedVersion\":7,\"similarityThreshold\":0.5,\"bm25TopK\":2,\"knnTopK\":7,\"knnTopK\":3}",400);raw("trailing-json",admin,JSON.writeValueAsString(body(7,"0.5",2,7))+" {}",400);
        call("stale-version","POST",SETTINGS,admin,body(6,"0.5",2,7),409);
        var a=http.sendAsync(build("POST",SETTINGS,admin,body(7,"0.5",3,7)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build("POST",SETTINGS,secondAdmin,body(7,"0.6",2,5)),HttpResponse.BodyHandlers.ofString());var ra=a.get(8,TimeUnit.SECONDS);var rb=b.get(8,TimeUnit.SECONDS);assertThat(List.of(ra.statusCode(),rb.statusCode())).containsExactlyInAnyOrder(200,409);requests.add(Map.of("case","concurrent-policy-publication-a","status",ra.statusCode()));requests.add(Map.of("case","concurrent-policy-publication-b","status",rb.statusCode()));
        var before=sqlSnapshot();jdbc.update("UPDATE synthetic_citation_fault SET enabled=1 WHERE id=1");call("audit-rejection-full-rollback","POST",SETTINGS,admin,body(8,"0.5",2,7),503);assertThat(sqlSnapshot()).usingRecursiveComparison().isEqualTo(before);jdbc.update("UPDATE synthetic_citation_fault SET enabled=0 WHERE id=1");
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 998001)).isEqualTo(1);try{call("same-jwt-actor-role-revoked-read","GET",SETTINGS,admin,null,403);call("same-jwt-actor-role-revoked-publish","POST",SETTINGS,admin,body(8,"0.5",2,7),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 998001);}
        for(int expected=8;expected<24;expected++)publish(admin,expected,"0.5",1+expected%10,1+(expected+3)%10);
        var last=data(call("bounded-history-final","GET",SETTINGS,admin,null,200));assertThat(last.path("history").size()).isEqualTo(20);assertThat(last.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY)).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='KNOWLEDGE_RETRIEVAL_SETTINGS'",Integer.class)).isEqualTo(24);
        assertThat(PROMPT_COUNTS).containsExactly(5,10,7,1,10,1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(37);
        facts.put("normalPromptEvidenceCounts",List.copyOf(PROMPT_COUNTS));facts.put("guideCitationCounts",List.of(3,0));facts.put("cosineFixture",.6);facts.put("elasticRawScoreFixture",.8);facts.put("combinedConfigurationRacesWithheld",2);facts.put("configurationFailuresAddModelCalls",0);facts.put("historyAndReplayPreserved",true);facts.put("inflightNormalAndGuideSnapshotsPreserved",true);facts.put("persistedCitations",37);facts.put("versions",24);facts.put("auditRows",24);facts.put("chatHttp",CHAT.get());facts.put("embeddingHttp",EMBEDDING.get());completed=true;
    }
    void installObservers(){
        org.mockito.Mockito.doAnswer(inv->{Object page=inv.callRealMethod();var q=(com.example.smartmall.search.domain.KnowledgeSearchQuery)inv.getArgument(1);var p=(com.example.smartmall.search.domain.KnowledgeSearchPage)page;routeFacts.add(Map.of("route",q.retriever().name(),"limit",q.limit(),"hits",p.items().size()));if(q.productId()!=null && q.vectorQuery() && changeGroupDuringGuide.compareAndSet(true,false))CompletableFuture.runAsync(()->{try{publish(adminToken,6,"0.7",2,7);}catch(Exception e){throw new CompletionException(e);}}).get(8,TimeUnit.SECONDS);return page;}).when(searchStore).search(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.doAnswer(inv->{Object value=inv.callRealMethod();if(changeGroupDuringRead.compareAndSet(true,false))CompletableFuture.runAsync(()->{try{publish(adminToken,5,"0.5",2,7);}catch(Exception e){throw new CompletionException(e);}}).get(8,TimeUnit.SECONDS);return value;}).when(policyRepository).active();
        org.mockito.Mockito.doAnswer(inv->{Object value=inv.callRealMethod();if(changeCitationDuringRead.compareAndSet(true,false))CompletableFuture.runAsync(()->{try{citation(adminToken,1,1);}catch(Exception e){throw new CompletionException(e);}}).get(8,TimeUnit.SECONDS);return value;}).when(citationRepository).active();
    }
    void checkRoutes(int bm25,int knn){assertThat(routeFacts.subList(routeFacts.size()-2,routeFacts.size())).containsExactlyInAnyOrder(Map.of("route","BM25","limit",bm25,"hits",bm25),Map.of("route","KNN","limit",knn,"hits",knn));}
    void citation(String admin,int version,int count)throws Exception{call("publish-citation-v"+(version+1),"POST","/admin/platform/answer-citation-settings",admin,Map.of("confirmed",true,"expectedVersion",version,"maxCitations",count),200);}
    void refused(String name,String session,String token)throws Exception{int before=CHAT.get();var r=call(name,"POST","/assistant/chat/stream",token,chat(session),200);assertThat(r.body()).contains("RAG_NO_EVIDENCE");assertThat(events(r,"citation")).isEmpty();assertThat(events(r,"done")).isEmpty();assertThat(CHAT.get()).isEqualTo(before);}
    void dependency(String name,String session,String token)throws Exception{var r=call(name,"POST","/assistant/chat/stream",token,chat(session),200);assertThat(r.body()).contains("RAG_DEPENDENCY_UNAVAILABLE");assertThat(events(r,"citation")).isEmpty();assertThat(events(r,"done")).isEmpty();}
    Map<String,Object> body(int version,String score,int bm25,int knn){return Map.of("confirmed",true,"expectedVersion",version,"similarityThreshold",new BigDecimal(score),"bm25TopK",bm25,"knnTopK",knn);}
    void publish(String admin,int version,String score,int bm25,int knn)throws Exception{var r=call("publish-policy-v"+(version+1),"POST",SETTINGS,admin,body(version,score,bm25,knn),200);assertThat(data(r).path("version").asInt()).isEqualTo(version+1);var audit=jdbc.queryForMap("SELECT actor_user_id,trace_id FROM sys_audit_log WHERE target_type='KNOWLEDGE_RETRIEVAL_SETTINGS' ORDER BY created_at DESC,id DESC LIMIT 1");assertThat(audit.get("actor_user_id").toString()).isEqualTo("998001");assertThat(audit.get("trace_id")).isEqualTo(JSON.readTree(r.body()).path("traceId").asText());}
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,Map.of("account","citation_settings_"+n,"password",PASSWORD),200)).path("accessToken").asText();}
    String session(String token)throws Exception{return data(call("create-session","POST","/assistant/sessions",token,Map.of(),201)).path("sessionId").asText();}
    Map<String,Object> chat(String session){return Map.of("sessionId",session,"message","退货政策");}
    HttpResponse<String> answer(String name,String session,String token,int expected)throws Exception {var r=call(name,"POST","/assistant/chat/stream",token,chat(session),200);assertAnswer(r,expected);return r;}
    void assertAnswer(HttpResponse<String> response,int expected)throws Exception {
        assertThat(events(response,"error")).isEmpty();assertThat(events(response,"done")).hasSize(1);assertThat(events(response,"citation")).hasSize(expected);
        String message=event(response,"accepted").path("messageId").asText();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation c JOIN ai_chat_message m ON m.id=c.message_id WHERE m.message_no=?",Integer.class,message)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("SELECT t.evidence_count FROM ai_trace t JOIN ai_chat_message m ON m.id=t.assistant_message_id WHERE m.message_no=?",Integer.class,message)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_retrieval_hit h JOIN ai_trace t ON t.id=h.trace_pk JOIN ai_chat_message m ON m.id=t.assistant_message_id WHERE m.message_no=?",Integer.class,message)).isEqualTo(expected);
    }
    void preferences(String session,String token)throws Exception {var state=data(call("guide-state","GET","/assistant/sessions/"+session+"/guide-state",token,null,200));var body=new LinkedHashMap<String,Object>();body.put("guideSlots",Map.of("categoryId","998101","budgetMin",80,"budgetMax",120,"scenario","commute","onlyInStock",true));if(state.hasNonNull("revision"))body.put("expectedRevision",state.path("revision").asText());call("confirm-guide-preferences","PUT","/assistant/sessions/"+session+"/guide-state",token,body,200);}
    HttpResponse<String> guide(String session,String token,int limit)throws Exception {var state=data(call("guide-state-before-turn","GET","/assistant/sessions/"+session+"/guide-state",token,null,200));var input=Map.of("sessionId",session,"message","推荐耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state.path("revision").asText()));var response=call("guide-answer-cap-"+limit,"POST","/assistant/chat/stream",token,input,200);assertAnswer(response,limit);assertThat(event(response,"done").path("guide").path("outcome").asText()).isEqualTo("CANDIDATES");return response;}
    JsonNode history(String name,String session,String token)throws Exception{return data(call(name,"GET","/assistant/sessions/"+session+"/messages?limit=100",token,null,200)).path("items");}
    JsonNode message(JsonNode history,String id){for(JsonNode value:history)if(value.path("messageId").asText().equals(id))return value;throw new AssertionError("Expected historical message missing.");}
    List<JsonNode> events(HttpResponse<String> response,String type)throws Exception {var values=new ArrayList<JsonNode>();String name="";for(String line:response.body().lines().toList()){if(line.startsWith("event:"))name=line.substring(6).strip();else if(line.startsWith("data:")&&name.equals(type))values.add(JSON.readTree(line.substring(5).strip()));}return values;}
    JsonNode event(HttpResponse<String> response,String type)throws Exception{return events(response,type).getFirst();}
    Object sqlSnapshot(){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",KEY),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type='KNOWLEDGE_RETRIEVAL_SETTINGS' ORDER BY id"));}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpRequest build(String method,String path,String token,Object body)throws Exception {var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20)).header("Origin",ORIGIN);if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int expected)throws Exception {var response=http.send(build(method,path,token,body),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(expected);if(path.startsWith("/admin/")&&expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(!path.equals("/auth/login"))assertThat(response.body()).doesNotContain(PASSWORD,"jdbc:","SQLSTATE","value_cipher","value_json","synthetic citation audit rejected");return response;}
    void raw(String name,String token,String body,int expected)throws Exception {var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+SETTINGS)).header("Authorization","Bearer "+token).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();var response=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(expected);}
    @AfterEach void archive()throws Exception {var out=Path.of("target/gates/knowledge-retrieval-settings-actor-final-authority-http.json");Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"routeObservations",routeFacts,"scope","Real HTTP/current RBAC/settings/MySQL/Redis/ES/IK/RAG/guide with production local synthetic Chat and Embedding clients; manual knowledge/catalog/index fixtures; store/repository spies delegate real SQL and ES, only adding observation/publication barriers","limitations","No upload/parser/publisher worker coverage in this scenario, no real provider or semantic quality/capacity/UI acceptance; replay/history and configuration snapshots checked separately."));}
    void fixtures()throws Exception {
        for(int n=1;n<=4;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic citations','ACTIVE')",998000+n,"citation_settings_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",998000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));}
        // Use the migrated ACTIVE SHOPPING_RAG template unchanged.
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (998101,'CITATION-CATEGORY','Headphones')");jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (998102,'CITATION-BRAND','Synthetic')");jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (998103,'CITATION-WAREHOUSE','Synthetic','ENABLED')");
        var productContract=products.provision();var productStore=new ElasticsearchProductIndexStore(es);
        for(int n=1;n<=3;n++){long id=998110+n,sku=id*10;jdbc.update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,created_by,updated_by) VALUES (?,?,998101,998102,'Synthetic headphones','ON_SALE',998001,998001)",id,"CITATION-P-"+n);jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT(),UNHEX(SHA2('{}',256)),100,'ENABLED')",sku,id,"CITATION-S-"+n);jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (?,998103,?,5,0)",sku+1,sku);
            productStore.upsert(productContract,new ProductIndexDocument(""+id,"CITATION-P-"+n,"Synthetic headphones","",List.of(),"Synthetic","998102","Synthetic","998101",List.of("998101"),List.of(),List.of(new ProductIndexDocument.SkuSummary(""+sku,"default",new BigDecimal("100"),Map.of())),new BigDecimal("100"),new BigDecimal("100"),true,"ON_SALE",0,LocalDateTime.of(2026,10,30,0,0),List.of(1.0,0.0)));}
        products.switchReadAlias(null);
        var contract=knowledge.provision();var store=new ElasticsearchKnowledgeIndexStore(es);var documents=new ArrayList<KnowledgeIndexDocument>();
        for(int n=1;n<=15;n++){long source=998200+n,version=998300+n,chunk=998400+n;Long product=n<=12?null:998110L+n-12;String content=n<=12?"退货政策 Synthetic policy "+n:"Synthetic headphones 适合commute，采用柔软头梁。";
            jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,product_id,source_type,title,status,created_by) VALUES (?,?,?,'PRODUCT_SPEC','Synthetic citation source','ENABLED',998001)",source,"CITATION-K-"+n,product);jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",version,source,content,content);jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (?,?,?,1,?,1,1,UNHEX(SHA2(?,256)),'INDEXED')",chunk,source,version,version+":1",content);
            documents.add(new KnowledgeIndexDocument(""+source,""+version,product==null?null:product.toString(),1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0)));}
        for(var document:documents){var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);}knowledge.ensureReadAlias(contract.physicalIndexName());
        jdbc.execute("CREATE TABLE synthetic_citation_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_citation_fault VALUES (1,0)");jdbc.execute("CREATE TRIGGER synthetic_citation_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='KNOWLEDGE_RETRIEVAL_SETTINGS' AND (SELECT enabled FROM synthetic_citation_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic citation audit rejected'; END IF; END");
    }
    static HttpServer model(){try {var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var input=JSON.readTree(e.getRequestBody()).path("input");EMBEDDING.incrementAndGet();var data=new ArrayList<Map<String,Object>>();for(int i=0;i<input.size();i++)data.add(Map.of("index",i,"embedding",VECTOR.get()));byte[] out=JSON.writeValueAsBytes(Map.of("data",data));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,out.length);e.getResponseBody().write(out);}});
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHAT.incrementAndGet();int count=0;for(var message:request.path("messages"))count+=message.path("content").asText().lines().filter(l->l.startsWith("- source=")).count();PROMPT_COUNTS.add(count);if(HOLD.get()){entered.countDown();try {release.await(8,TimeUnit.SECONDS);}catch(InterruptedException failure){Thread.currentThread().interrupt();}}String frame="data: "+JSON.writeValueAsString(Map.of("choices",List.of(Map.of("delta",Map.of("content","Synthetic cited answer.")))))+"\n\ndata: [DONE]\n\n";e.getResponseHeaders().set("Content-Type","text/event-stream");e.sendResponseHeaders(200,0);e.getResponseBody().write(frame.getBytes(StandardCharsets.UTF_8));}});server.start();return server;
    }catch(Exception failure){throw new ExceptionInInitializerError(failure);}}
}
