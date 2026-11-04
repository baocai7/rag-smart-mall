package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobExecutor;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobWorkerService;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.*;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Actual FAQ HTTP, indexing executor, ES/IK retrieval and RAG SSE; synthetic model HTTP only. */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "springdoc.api-docs.enabled=true", "spring.main.banner-mode=off", "logging.level.root=WARN", "smart-mall.rag.recovery.enabled=false",
        "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.knowledge.index-worker.enabled=true", "smart-mall.knowledge.index-worker.initial-delay-ms=3600000",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic-access",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=kb-journey-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2", "smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2", "smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.max-retries=0",
        "smart-mall.embedding.request-timeout=2s", "smart-mall.chat.model-name=synthetic-chat",
        "smart-mall.chat.api-key=synthetic-placeholder", "smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=3s", "spring.elasticsearch.socket-timeout=1s",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class KnowledgePublicationJourneyHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String QUERY = "保修期限是多少？";
    static final String ANSWER = "合成商品的保修期限为七天。请保留购买凭证，发生故障时联系客服按售后规则申请处理。";
    static final String PASSWORD = "SyntheticKnowledge123!";
    static final AtomicInteger EMBEDDINGS = new AtomicInteger(), CHATS = new AtomicInteger();
    static final Queue<String> PROMPTS = new ConcurrentLinkedQueue<>();
    static final ExecutorService THREADS = Executors.newCachedThreadPool();
    static final HttpServer MODEL = model();
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("knowledge_publication_journey_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @Container static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired KnowledgeIndexJobWorkerService leases;
    @Autowired KnowledgeIndexJobExecutor worker;
    @Autowired KnowledgeSearchIndexProvisioner indexes;
    @Autowired ElasticsearchClient es;
    @Autowired RagKnowledgeSourceMetadataPort metadata;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionLifecycleRepository lifecycle;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.example.smartmall.search.application.KnowledgeVersionIndexVerificationAdapter verification;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService publication;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository actionReceipts;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations = new ArrayList<>();
    String operator;
    final KnowledgeHistoricalCitationHttpScenario historicalCitations = new KnowledgeHistoricalCitationHttpScenario(this);
    @AfterAll static void closeModel() { MODEL.stop(0); THREADS.shutdownNow(); }

    @Test @Timeout(210)
    void reviewedFaqIsInvisibleUntilVerifiedPublicationAndDisableRevokesStaleEsEvidence() throws Exception {
        seedUsers();
        String author=login(0), reviewer=login(1), customer=login(3); operator=login(2);
        var created=json("create-faq","POST","/admin/cs/faqs",author,
                Map.of("title","Synthetic warranty","question",QUERY,"answer",ANSWER),201);
        String faq=created.path("faq").path("id").asText(), version=created.path("versions").get(0).path("id").asText();
        String path="/admin/cs/faqs/"+faq+"/versions/"+version;
        json("submit-faq","POST",path+"/submit",author,Map.of("expectedFaqVersion",0),200);
        json("self-review-denied","POST",path+"/approve",author,Map.of("expectedFaqVersion",1),409);
        json("approve-faq","POST",path+"/approve",reviewer,Map.of("expectedFaqVersion",1),202);
        long kb=jdbc.queryForObject("SELECT knowledge_version_id FROM ai_faq_version WHERE id=?",Long.class,version);
        long source=jdbc.queryForObject("SELECT source_id FROM ai_knowledge_version WHERE id=?",Long.class,kb);
        assertThat(state(kb)).isEqualTo("UPLOADED");
        assertNoEvidence("before-indexing");
        var claims=leases.claim("knowledge-journey-worker",10);
        assertThat(claims).hasSize(1); assertThat(claims.getFirst().versionId()).isEqualTo(kb);
        worker.execute(claims.getFirst(),"knowledge-journey-worker");
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,claims.getFirst().id())).isEqualTo("SUCCEEDED");
        assertThat(state(kb)).isEqualTo("INDEXING");
        assertThat(jdbc.queryForObject("SELECT chunk_count FROM ai_knowledge_version WHERE id=?",Integer.class,kb)).isEqualTo(1);
        String physical=indexes.configuredContract().physicalIndexName();
        assertThat(es.count(r->r.index(physical)).count()).isEqualTo(1);
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isTrue();
        assertThat(metadata.findActiveChunksByDocumentIds(List.of(kb+":1"))).isEmpty();
        assertNoEvidence("indexed-but-not-published");
        action("anonymous-publish-denied",kb,"publish",0,null,401);
        action("customer-publish-denied",kb,"publish",0,customer,403);
        action("faq-reviewer-without-publish-authority",kb,"publish",0,reviewer,403);
        var docker=DockerClientFactory.instance().client();
        docker.pauseContainerCmd(ES.getContainerId()).exec();
        try {
            action("verification-unavailable",kb,"publish",0,operator,503);
            assertThat(state(kb)).isEqualTo("INDEXING");
            assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source)).isZero();
        } finally { docker.unpauseContainerCmd(ES.getContainerId()).exec(); }
        var published=action("publish-verified",kb,"publish",0,operator,200);
        assertThat(published.path("sourceVersion").asInt()).isEqualTo(1);
        assertThat(state(kb)).isEqualTo("ACTIVE");
        long registeredChunk=jdbc.queryForObject("SELECT id FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Long.class,kb);
        assertThat(metadata.findActiveChunksByDocumentIds(List.of(kb+":1")).get(kb+":1").chunkId()).isEqualTo(registeredChunk);
        action("stale-publication-denied",kb,"publish",0,operator,409);
        assertAnswer("published-answer",kb);
        action("disable",kb,"disable",1,operator,200);
        assertThat(state(kb)).isEqualTo("DISABLED");
        assertThat(metadata.findActiveChunksByDocumentIds(List.of(kb+":1"))).isEmpty();
        assertThat(es.count(r->r.index(physical)).count()).isEqualTo(1);
        assertNoEvidence("disabled-with-stale-es-document");
        historicalCitations.verify("published-answer", "original-version-disabled");
        action("stale-rollback-denied",kb,"rollback",1,operator,409);
        action("rollback-verified",kb,"rollback",2,operator,200);
        assertAnswer("rollback-answer",kb);
        historicalCitations.verify("published-answer", "original-version-reactivated");
        assertThat(CHATS.get()).isEqualTo(2);
        assertThat(EMBEDDINGS.get()).isGreaterThanOrEqualTo(3);
        assertThat(PROMPTS).hasSize(2).allSatisfy(prompt->assertThat(prompt).contains(ANSWER));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=?",Integer.class,Long.toString(kb))).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source)).isEqualTo(3);
        Path output=Path.of(System.getProperty("smartmall.gate.knowledge-output","target/gates/knowledge-publication-journey.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Actual FAQ review HTTP, production indexing executor/leases, MySQL, Redis, ES/IK, local synthetic embedding/chat HTTP and actual RAG SSE with real retrieval",
                "limitations","Synthetic two-dimensional vectors and model answer; explicit executor invocation, not scheduler timing or formal provider/data/quality acceptance; no MinIO file upload path",
                "requests",observations,"facts",Map.of("knowledgeChunks",1,"physicalEsDocuments",1,"sourceVersion",3,
                        "knowledgeAudits",3,"persistedCitations",2,"chatHttpCalls",CHATS.get(),"embeddingHttpCalls",EMBEDDINGS.get())));
        new KnowledgePublicationAuthorityHttpScenario(this).run(kb,source,reviewer);
        new KnowledgePublicationConsentHttpScenario(this).run(kb,source,faq,author,reviewer);
        historicalCitations.verifyBoth("replacement-version-active");
        new KnowledgeActionResultHttpScenario(this).run(source,reviewer);
        historicalCitations.finish(kb, source, customer);
    }

    void assertNoEvidence(String name) throws Exception {
        int before=CHATS.get(); String body=stream(name);
        assertThat(body).contains("RAG_NO_EVIDENCE");
        assertThat(eventTypes(body)).doesNotContain("token","citation");
        assertThat(CHATS.get()).isEqualTo(before);
    }
    void assertAnswer(String name,long kb) throws Exception {
        String body=stream(name);
        assertThat(body).contains(ANSWER);
        assertThat(eventTypes(body)).contains("token","citation","done").doesNotContain("error");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE status='COMPLETED'",Integer.class)).isEqualTo(CHATS.get());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(CHATS.get());
        historicalCitations.capture(name, kb);
    }
    String stream(String name) throws Exception {
        var session=call(name+"-session","POST","/assistant/sessions",null,Map.of(),201,null);
        String cookie=session.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0];
        String id=data(session).path("sessionId").asText();
        String body = call(name,"POST","/assistant/chat/stream",null,Map.of("sessionId",id,"message",QUERY),200,cookie).body();
        historicalCitations.remember(name, id, cookie, body);
        return body;
    }
    JsonNode action(String name,long kb,String action,int version,String token,int status) throws Exception {
        return json(name,"POST","/admin/knowledge/versions/"+kb+"/"+action,token,com.example.smartmall.test.KnowledgeActionPayloads.body(kb,action,version),status);
    }
    String state(long kb) { return jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,kb); }
    List<String> eventTypes(String body) { return body.lines().filter(line->line.startsWith("event:")).map(line->line.substring(6).strip()).toList(); }
    void seedUsers() {
        String[] roles={"CUSTOMER_SERVICE","CUSTOMER_SERVICE","PRODUCT_OPERATOR","CUSTOMER"};
        for(int i=0;i<roles.length;i++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic knowledge','ACTIVE')",924001+i,"knowledge_journey_"+i,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",924001+i,roles[i]);
        }
    }
    String login(int i) throws Exception { return json("login-"+i,"POST","/auth/login",null,Map.of("account","knowledge_journey_"+i,"password",PASSWORD),200).path("accessToken").asText(); }
    JsonNode json(String name,String method,String path,String token,Object body,int status) throws Exception { return data(call(name,method,path,token,body,status,null)); }
    JsonNode data(HttpResponse<String> response) throws Exception { return JSON.readTree(response.body()).path("data"); }
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int status,String cookie) throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));
        if(token!=null)req.header("Authorization","Bearer "+token);
        if(cookie!=null)req.header("Cookie",cookie);
        if(body!=null)req.header("Content-Type","application/json");
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name).isEqualTo(status); return response;
    }
    static HttpServer model() {
        try {
            var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0); server.setExecutor(THREADS);
            server.createContext("/v1/embeddings",exchange->{try(exchange){
                EMBEDDINGS.incrementAndGet(); var input=JSON.readTree(exchange.getRequestBody()).path("input");
                var entries=new ArrayList<Map<String,Object>>();
                for(int i=0;i<input.size();i++)entries.add(Map.of("index",i,"embedding",List.of(0.9,0.1)));
                byte[] bytes=JSON.writeValueAsBytes(Map.of("data",entries)); exchange.getResponseHeaders().set("Content-Type","application/json");
                exchange.sendResponseHeaders(200,bytes.length); exchange.getResponseBody().write(bytes);
            }});
            server.createContext("/v1/chat/completions",exchange->{try(exchange){
                CHATS.incrementAndGet(); PROMPTS.add(JSON.readTree(exchange.getRequestBody()).path("messages").toString());
                String frame="data: "+JSON.writeValueAsString(Map.of("choices",List.of(Map.of("delta",Map.of("content",ANSWER)))))+"\n\ndata: [DONE]\n\n";
                byte[] bytes=frame.getBytes(StandardCharsets.UTF_8); exchange.getResponseHeaders().set("Content-Type","text/event-stream");
                exchange.sendResponseHeaders(200,0); exchange.getResponseBody().write(bytes);
            }});
            server.start();return server;
        } catch(Exception ex) { throw new ExceptionInInitializerError(ex); }
    }
}
