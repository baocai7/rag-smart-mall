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
        "smart-mall.deployment.elasticsearch-index-prefix=answer-citation-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=5s","smart-mall.rag.stream.timeout=10s",
        "smart-mall.embedding.request-timeout=2s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class AnswerCitationSettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();static final String ORIGIN="http://localhost:5173";
    static final AtomicInteger EMBEDDING=new AtomicInteger(),CHAT=new AtomicInteger();
    static final AtomicBoolean HOLD=new AtomicBoolean();
    static final List<Integer> PROMPT_COUNTS=new CopyOnWriteArrayList<>();
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("answer_citation_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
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
    static final String KEY="rag.answer-citation-limit",PASSWORD="SyntheticAnswerCitationFence123!",SETTINGS="/admin/platform/answer-citation-settings";
    boolean completed;
    @AfterAll static void closeModel(){release.countDown();MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    @Test @Timeout(180)
    void publishedCeilingsControlRealPromptsCitationsHistoryAndWholeGuideAnswers()throws Exception {
        fixtures();String admin=login(1),customer=login(2),operator=login(3),secondAdmin=login(4);
        call("anonymous-read","GET",SETTINGS,null,null,401);call("customer-read","GET",SETTINGS,customer,null,403);
        call("operator-publish","POST",SETTINGS,operator,body(0,1),403);
        String forged=issuer.issue(998002,"synthetic-high-claim",List.of("PLATFORM_ADMIN")).value();call("signed-high-claim-denied","POST",SETTINGS,forged,body(0,1),403);
        var initial=data(call("deployment-default","GET",SETTINGS,admin,null,200));assertThat(initial.path("effective").path("limits").path("maxCitations").asInt()).isEqualTo(5);
        assertThat(initial.path("effective").path("version").asInt()).isZero();
        var session=session(customer);var five=answer("default-five",session,customer,5);assertThat(PROMPT_COUNTS.getLast()).isEqualTo(5);
        publish(admin,0,1);var one=answer("published-one",session,customer,1);assertThat(PROMPT_COUNTS.getLast()).isEqualTo(1);
        publish(admin,1,10);HOLD.set(true);entered=new CountDownLatch(1);release=new CountDownLatch(1);
        var inFlight=http.sendAsync(build("POST","/assistant/chat/stream",customer,chat(session)),HttpResponse.BodyHandlers.ofString());
        assertThat(entered.await(8,TimeUnit.SECONDS)).isTrue();assertThat(PROMPT_COUNTS.getLast()).isEqualTo(10);
        try {publish(admin,2,1);}finally{HOLD.set(false);release.countDown();}
        var ten=inFlight.get(10,TimeUnit.SECONDS);requests.add(Map.of("case","inflight-snapshot-retains-ten-after-publication","status",ten.statusCode()));assertThat(ten.statusCode()).isEqualTo(200);assertAnswer(ten,10);
        answer("next-request-observes-one",session,customer,1);assertThat(PROMPT_COUNTS.getLast()).isEqualTo(1);
        publish(admin,3,10);answer("raised-ceiling-retrieves-ten-again",session,customer,10);assertThat(PROMPT_COUNTS).containsExactly(5,1,10,1,10);
        String tenMessage=event(ten,"accepted").path("messageId").asText();
        var beforeHistory=history("history-before-limits-change",session,customer);var old=message(beforeHistory,tenMessage).deepCopy();assertThat(old.path("citations").size()).isEqualTo(10);
        int chatBefore=CHAT.get(),embeddingBefore=EMBEDDING.get();
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('maxCitations',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        call("corrupt-active-settings-withheld","GET",SETTINGS,admin,null,503);
        var failed=call("corrupt-settings-stop-before-retrieval","POST","/assistant/chat/stream",customer,chat(session),200);
        assertThat(failed.body()).contains("RAG_DEPENDENCY_UNAVAILABLE");assertThat(events(failed,"citation")).isEmpty();assertThat(events(failed,"done")).isEmpty();
        assertThat(CHAT.get()).isEqualTo(chatBefore);assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('maxCitations',10) WHERE config_key=? AND status='ACTIVE'",KEY);
        call("restored-settings","GET",SETTINGS,admin,null,200);
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id BETWEEN 998201 AND 998212");
        publish(admin,4,1);var guideSession=session(customer);preferences(guideSession,customer);
        var guideOne=guide(guideSession,customer,1);var planOne=event(guideOne,"done").path("guide");assertThat(planOne.path("products").size()).isEqualTo(3);
        for(int n=1;n<3;n++)assertThat(planOne.path("products").get(n).path("recommendation").path("reason").asText()).isEqualTo("CITATION_LIMIT_REACHED");
        assertThat(guideOne.body()).contains("本次引用已达上限");String guideMessage=event(guideOne,"accepted").path("messageId").asText();
        var guideHistory=message(history("guide-one-history",guideSession,customer),guideMessage).deepCopy();assertThat(guideHistory.path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(guideHistory.path("citations").size()).isEqualTo(1);
        publish(admin,5,3);guide(guideSession,customer,3);
        assertThat(message(history("old-ten-history-after-source-disable",session,customer),tenMessage)).isEqualTo(old);
        assertThat(message(history("old-guide-cap-one-history-after-cap-three",guideSession,customer),guideMessage)).isEqualTo(guideHistory);
        int models=CHAT.get()+EMBEDDING.get();String trace=jdbc.queryForObject("SELECT trace_id FROM ai_chat_message WHERE message_no=?",String.class,guideMessage);
        var replay=call("old-guide-replay-retains-original-cap","GET","/assistant/chat/stream/"+trace+"/replay",customer,null,200);assertThat(replay.body()).isEqualTo(guideOne.body());assertThat(CHAT.get()+EMBEDDING.get()).isEqualTo(models);
        call("unknown-query","GET",SETTINGS+"?key=other",admin,null,400);
        for(Object invalid:List.of(Map.of(),Map.of("confirmed",false,"expectedVersion",6,"maxCitations",3),Map.of("confirmed","true","expectedVersion",6,"maxCitations",3),body(6,0),body(6,11),Map.of("confirmed",true,"expectedVersion",6,"maxCitations",1.0),Map.of("confirmed",true,"expectedVersion",6,"maxCitations",3,"key","other")))call("strict-body-"+requests.size(),"POST",SETTINGS,admin,invalid,400);
        raw("duplicate-json",admin,"{\"confirmed\":true,\"expectedVersion\":6,\"maxCitations\":1,\"maxCitations\":2}",400);
        raw("trailing-json",admin,"{\"confirmed\":true,\"expectedVersion\":6,\"maxCitations\":1} {}",400);
        call("stale-version","POST",SETTINGS,admin,body(5,3),409);
        var a=http.sendAsync(build("POST",SETTINGS,admin,body(6,4)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build("POST",SETTINGS,secondAdmin,body(6,5)),HttpResponse.BodyHandlers.ofString());
        var ra=a.get(8,TimeUnit.SECONDS);var rb=b.get(8,TimeUnit.SECONDS);assertThat(List.of(ra.statusCode(),rb.statusCode())).containsExactlyInAnyOrder(200,409);requests.add(Map.of("case","concurrent-publication-a","status",ra.statusCode()));requests.add(Map.of("case","concurrent-publication-b","status",rb.statusCode()));
        var before=sqlSnapshot();jdbc.update("UPDATE synthetic_citation_fault SET enabled=1 WHERE id=1");call("audit-rejection-full-rollback","POST",SETTINGS,admin,body(7,6),503);assertThat(sqlSnapshot()).usingRecursiveComparison().isEqualTo(before);jdbc.update("UPDATE synthetic_citation_fault SET enabled=0 WHERE id=1");
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 998001)).isEqualTo(1);
        try {call("same-jwt-actor-role-revoked-read","GET",SETTINGS,admin,null,403);call("same-jwt-actor-role-revoked-publish","POST",SETTINGS,admin,body(7,6),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 998001);}
        for(int expected=7;expected<24;expected++)publish(admin,expected,1+expected%10);
        var last=data(call("bounded-history-final","GET",SETTINGS,admin,null,200));assertThat(last.path("history").size()).isEqualTo(20);assertThat(last.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(last.path("history").get(19).path("version").asInt()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY)).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='ANSWER_CITATION_SETTINGS'",Integer.class)).isEqualTo(24);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(31);
        facts.put("normalPromptEvidenceCounts",List.copyOf(PROMPT_COUNTS));facts.put("guideAnswerCitationCounts",List.of(1,3));facts.put("inflightPublicationRetainsCapturedLimit",true);facts.put("historicalAnswersRetainOriginalCitations",true);facts.put("badConfigurationAddsModelRequests",0);facts.put("persistedCitations",31);facts.put("versions",24);facts.put("auditRows",24);facts.put("chatHttp",CHAT.get());facts.put("embeddingHttp",EMBEDDING.get());completed=true;
    }
    Map<String,Object> body(int version,int limit){return Map.of("confirmed",true,"expectedVersion",version,"maxCitations",limit);}
    void publish(String admin,int version,int limit)throws Exception {var response=call("publish-v"+(version+1),"POST",SETTINGS,admin,body(version,limit),200);assertThat(data(response).path("version").asInt()).isEqualTo(version+1);var audit=jdbc.queryForMap("SELECT actor_user_id,trace_id FROM sys_audit_log WHERE target_type='ANSWER_CITATION_SETTINGS' ORDER BY created_at DESC,id DESC LIMIT 1");assertThat(audit.get("actor_user_id").toString()).isEqualTo("998001");assertThat(audit.get("trace_id")).isEqualTo(JSON.readTree(response.body()).path("traceId").asText());}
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
    Object sqlSnapshot(){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",KEY),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type='ANSWER_CITATION_SETTINGS' ORDER BY id"));}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpRequest build(String method,String path,String token,Object body)throws Exception {var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20)).header("Origin",ORIGIN);if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int expected)throws Exception {var response=http.send(build(method,path,token,body),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(expected);if(path.startsWith("/admin/")&&expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(!path.equals("/auth/login"))assertThat(response.body()).doesNotContain(PASSWORD,"jdbc:","SQLSTATE","value_cipher","value_json","synthetic citation audit rejected");return response;}
    void raw(String name,String token,String body,int expected)throws Exception {var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+SETTINGS)).header("Authorization","Bearer "+token).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();var response=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(expected);}
    @AfterEach void archive()throws Exception {var out=Path.of("target/gates/answer-citation-settings-actor-final-authority-http.json");Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Real HTTP/current RBAC/settings/MySQL/Redis/ES/IK/RAG/guide with production local synthetic Chat and Embedding clients; manually seeded knowledge/catalog and index fixture, no business mocks","limitations","No upload/parser/publisher worker coverage in this scenario, no real provider or semantic quality/capacity/UI acceptance; replay/history and configuration snapshots checked separately."));}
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
        jdbc.execute("CREATE TABLE synthetic_citation_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_citation_fault VALUES (1,0)");jdbc.execute("CREATE TRIGGER synthetic_citation_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='ANSWER_CITATION_SETTINGS' AND (SELECT enabled FROM synthetic_citation_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic citation audit rejected'; END IF; END");
    }
    static HttpServer model(){try {var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var input=JSON.readTree(e.getRequestBody()).path("input");EMBEDDING.incrementAndGet();var data=new ArrayList<Map<String,Object>>();for(int i=0;i<input.size();i++)data.add(Map.of("index",i,"embedding",List.of(1.0,0.0)));byte[] out=JSON.writeValueAsBytes(Map.of("data",data));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,out.length);e.getResponseBody().write(out);}});
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHAT.incrementAndGet();int count=0;for(var message:request.path("messages"))count+=message.path("content").asText().lines().filter(l->l.startsWith("- source=")).count();PROMPT_COUNTS.add(count);if(HOLD.get()){entered.countDown();try {release.await(8,TimeUnit.SECONDS);}catch(InterruptedException failure){Thread.currentThread().interrupt();}}String frame="data: "+JSON.writeValueAsString(Map.of("choices",List.of(Map.of("delta",Map.of("content","Synthetic cited answer.")))))+"\n\ndata: [DONE]\n\n";e.getResponseHeaders().set("Content-Type","text/event-stream");e.sendResponseHeaders(200,0);e.getResponseBody().write(frame.getBytes(StandardCharsets.UTF_8));}});server.start();return server;
    }catch(Exception failure){throw new ExceptionInInitializerError(failure);}}
}
