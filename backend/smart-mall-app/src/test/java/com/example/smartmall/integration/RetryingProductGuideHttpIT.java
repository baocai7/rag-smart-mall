package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.containers.*;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Only identities/reference category/prompts are seeded; product/media/SKU/knowledge/chunks/citations use production flows. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=true","smart-mall.knowledge.index-worker.initial-delay-ms=0",
        "smart-mall.knowledge.index-worker.scan-interval-ms=1000","smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000","smart-mall.knowledge.index-worker.max-run-time=30s",
        "smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initial-delay-ms=0",
        "smart-mall.search.product-worker.scan-interval-ms=1000","smart-mall.search.product-worker.heartbeat-interval-ms=1000","smart-mall.search.product-worker.max-run-time=30s","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.connect-timeout=2s","smart-mall.infrastructure.minio.read-timeout=3s","smart-mall.infrastructure.minio.write-timeout=3s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=retrying-guide-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class RetryingProductGuideHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    static final String ACCESS="synthetic-retrying-guide",SECRET="synthetic-retrying-guide-secret",BUCKET="synthetic-retrying-guide";
    static final String PRODUCT_MARKER="ProductRetryPayloadXYZ",KNOWLEDGE_MARKER="KnowledgeRetryPayloadXYZ",UPSTREAM_MARKER="SYNTHETIC_PROVIDER_FAILURE_DO_NOT_PERSIST";
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。"+KNOWLEDGE_MARKER;
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    static volatile FaultPlan fault;
    static final AtomicInteger FAILURE_RESPONSES=new AtomicInteger();
    static class FaultPlan {
        final String marker;final AtomicInteger attempts=new AtomicInteger();
        final CountDownLatch firstEntered=new CountDownLatch(1),firstRelease=new CountDownLatch(1),retryEntered=new CountDownLatch(1),retryRelease=new CountDownLatch(1);
        volatile long retryRequestMillis;volatile boolean failureReleased,retryReleased;
        FaultPlan(String marker){this.marker=marker;}
        void close(){firstRelease.countDown();retryRelease.countDown();}
    }
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("retrying_product_guide_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z").withImagePullPolicy(n->false)
            .withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false)
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@Autowired io.minio.MinioClient minio;
    @Autowired ProductSearchIndexProvisioner productIndexes;
    @Autowired ProductOutboxWorkerProperties productProperties;@Autowired KnowledgeIndexWorkerProperties knowledgeProperties;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    @Autowired ElasticsearchClient es;@Autowired ModelCallBudgetStatusPort budget;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();final List<Map<String,Object>> requests=new ArrayList<>(),work=new ArrayList<>();
    @AfterAll static void close(){if(fault!=null)fault.close();MODEL.stop(0);THREADS.shutdownNow();}
    record Guest(String id,String cookie) { }
    Map<String,Object> lastTurn;

    @Test @Timeout(210)
    void scheduledRetriesHonorRealBackoffAndRecoverWithoutPartialPublication()throws Exception{
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).hasSize(1);
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","RETRY-GUIDE-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        String sku=json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","RETRY-GUIDE-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);
        await("review-auto-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        var guest=guest();confirmPreferences(guest);var productFault=new FaultPlan(PRODUCT_MARKER);fault=productFault;
        String firstProductOwner;long productJob;
        try{
            json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);
            assertThat(productFault.firstEntered.await(10,TimeUnit.SECONDS)).isTrue();
            firstProductOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product);assertThat(firstProductOwner).startsWith("product-");
            productJob=jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product);
        }finally{productFault.firstRelease.countDown();}
        await("product-retry-wait",()->"RETRY_WAIT".equals(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product)));
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,productJob)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,productJob)).isEqualTo("EMBEDDING_UNAVAILABLE");
        assertReleased(productJob);long productDue=retryDeadline(productJob);
        var hidden=plan(turn(guest));assertThat(hidden.path("candidateCount").asInt()).isZero();assertThat(hidden.path("outcome").asText()).isEqualTo("CLARIFY");
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
        try{
            assertThat(productFault.retryEntered.await(45,TimeUnit.SECONDS)).as("Product retry must be scheduled after its actual 30s deadline").isTrue();
            assertThat(productFault.retryRequestMillis).isGreaterThanOrEqualTo(productDue);
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product);assertThat(owner).startsWith("product-").isNotEqualTo(firstProductOwner);
            assertThat(jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product)).isEqualTo(productJob);
            work.add(Map.of("stage","product-new-owner-retry","sameJob",true,"newOwner",true,"attempts",productFault.attempts.get(),"retryAfterStoredDeadline",true));
        }finally{productFault.retryRelease.countDown();}
        await("product-recovered",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==4);
        assertThat(productFault.attempts.get()).isEqualTo(2);assertThat(productFault.failureReleased).isTrue();assertThat(productFault.retryReleased).isTrue();
        String cover="/api/v1/files/"+file+"/content";assertCandidate(plan(turn(guest)),product,sku,cover,false);
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","RETRY_GUIDE_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        var knowledgeFault=new FaultPlan(KNOWLEDGE_MARKER);fault=knowledgeFault;String version,job,firstKnowledgeOwner;
        try{
            var reception=upload("upload-real-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);version=reception.path("versionId").asText();job=reception.path("jobId").asText();
            assertThat(knowledgeFault.firstEntered.await(10,TimeUnit.SECONDS)).isTrue();firstKnowledgeOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job);assertThat(firstKnowledgeOwner).startsWith("knowledge-");
        }finally{knowledgeFault.firstRelease.countDown();}
        final String knowledgeJob=job;
        await("knowledge-retry-wait",()->"RETRY_WAIT".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);assertReleased(Long.parseLong(job));long knowledgeDue=retryDeadline(Long.parseLong(job));
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("EMBEDDING_UNAVAILABLE");
        assertThat(Optional.ofNullable(jdbc.queryForObject("SELECT error_message FROM ops_index_job WHERE id=?",String.class,job)).orElse("")).doesNotContain(UPSTREAM_MARKER);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
        action("failed-index-not-publishable",version,"publish",0,operator,409);assertCandidate(plan(turn(guest)),product,sku,cover,false);
        try{
            assertThat(knowledgeFault.retryEntered.await(45,TimeUnit.SECONDS)).as("Knowledge retry must be scheduled after its actual 30s deadline").isTrue();
            assertThat(knowledgeFault.retryRequestMillis).isGreaterThanOrEqualTo(knowledgeDue);
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job);assertThat(owner).startsWith("knowledge-").isNotEqualTo(firstKnowledgeOwner);
            work.add(Map.of("stage","knowledge-new-owner-retry","sameJob",true,"newOwner",true,"attempts",knowledgeFault.attempts.get(),"retryAfterStoredDeadline",true));
        }finally{knowledgeFault.retryRelease.countDown();}
        await("knowledge-recovered",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));
        assertThat(knowledgeFault.attempts.get()).isEqualTo(2);assertThat(knowledgeFault.failureReleased).isTrue();assertThat(knowledgeFault.retryReleased).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isEqualTo(1);
        assertThat(es.count(r->r.index(knowledgeIndexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("INDEXING");assertCandidate(plan(turn(guest)),product,sku,cover,false);
        action("publish-recovered-knowledge",version,"publish",0,operator,200);var response=turn(guest);var published=plan(response);assertCandidate(published,product,sku,cover,true);
        assertThat(published.path("guideRound").asInt()).isEqualTo(5);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        int beforeEmbedding=EMBEDDINGS.get(),beforeChat=CHATS.get();assertThat(rawTurn(guest,lastTurn,200).body()).isEqualTo(response.body());
        var history=json("retry-recovered-history","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(history.get(9).path("guidePlan")).isEqualTo(published);
        assertThat(EMBEDDINGS.get()).isEqualTo(beforeEmbedding);assertThat(CHATS.get()).isEqualTo(beforeChat);
        json("off-sale-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",4),200);await("off-sale-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE status='PUBLISHED'",Integer.class)).isEqualTo(3);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT SUM(retry_count) FROM ops_index_job",Integer.class)).isEqualTo(2);assertThat(FAILURE_RESPONSES.get()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,productJob)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,productJob)).isNull();assertThat(jdbc.queryForObject("SELECT error_code FROM ops_index_job WHERE id=?",String.class,job)).isNull();
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();
        Path output=Path.of("target/gates/retrying-product-guide-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                "facts",Map.of("injectedProvider503",2,"productWorkerAttempts",2,"knowledgeWorkerAttempts",2,"jobRetries",2,"succeededIndexJobs",4,"persistedCitations",1,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0,"backoffSecondsPerJob",30),
                "scope","Automatic real-backoff retries of product and knowledge jobs after local provider HTTP 503; API-created data and actual guide/citation/history",
                "limitations","One transient failure per job, one JVM, 1s scan, real unchanged 30s backoff and explicit initial product alias; not retry exhaustion, crash/lease stealing, multi-instance, real provider, UI or capacity acceptance"));
    }
    void assertReleased(long job){assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",java.sql.Timestamp.class,job)).isNull();}
    long retryDeadline(long job){
        var updated=jdbc.queryForObject("SELECT updated_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);var due=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);
        assertThat(Duration.between(updated,due).toMillis()).isEqualTo(30000);work.add(Map.of("stage","stored-backoff","seconds",30));return due.toInstant(ZoneOffset.UTC).toEpochMilli();
    }
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting retry state: "+phase);}
    void bootstrap(){
        for(int n=0;n<2;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic published guide','ACTIVE')",944001+n,"published_guide_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",944001+n,n==0?"PRODUCT_OPERATOR":"CUSTOMER");}
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (944101,'PUBLISHED-GUIDE-C','实时耳机')");
        for(int n=0;n<2;n++){String prompt=n==0?SLOT_PROMPT:QUESTION_PROMPT;long template=944201+n*2; jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (?,?,?,'Synthetic guide workflow',944001)",template,n==0?"GUIDE_SLOT_EXTRACTION":"GUIDE_FOLLOW_UP","Synthetic guide");jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',944001)",template+1,template,prompt,prompt);}
    }
    String login(int n)throws Exception{return json("login-"+n,"POST","/auth/login",null,null,Map.of("account","published_guide_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    Guest guest()throws Exception{var response=call("create-guest","POST","/assistant/sessions",null,null,Map.of(),201);return new Guest(data(response).path("sessionId").asText(),response.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    JsonNode state(Guest guest)throws Exception{return json("guide-state","GET","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),null,200);}
    void confirmPreferences(Guest guest)throws Exception{var preview=json("model-preference-preview","POST","/assistant/sessions/"+guest.id()+"/guide-proposals",null,guest.cookie(),Map.of("message",MESSAGE,"updateMode","MERGE"),200);assertThat(preview.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");var state=json("confirm-preferences","POST","/assistant/sessions/"+guest.id()+"/guide-proposals/confirm",null,guest.cookie(),Map.of("proposalToken",preview.path("proposalToken").asText(),"expectedRevision",preview.path("expectedRevision").asText(),"confirmed",true),200);assertThat(state.path("guideRound").asInt()).isZero();assertThat(state.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();}
    Map<String,Object> body(Guest guest)throws Exception{return Map.of("sessionId",guest.id(),"message","推荐CreatedGuide耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state(guest).path("revision").asText()));}
    HttpResponse<String> turn(Guest guest)throws Exception{lastTurn=body(guest);return rawTurn(guest,lastTurn,200);}
    HttpResponse<String> rawTurn(Guest guest,Map<String,Object> body,int status)throws Exception{return call("guide-turn","POST","/assistant/chat/stream",null,guest.cookie(),body,status);}
    JsonNode plan(HttpResponse<String> response)throws Exception{assertThat(response.body()).as(response.body()).contains("event:done").doesNotContain("event:error");for(String block:response.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))return JSON.readTree(line.substring(5)).path("guide");throw new AssertionError("Missing guide plan");}
    void assertCandidate(JsonNode plan,String product,String sku,String cover,boolean evidence){assertThat(plan.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(plan.path("candidateCount").asInt()).isEqualTo(1);var p=plan.path("products").get(0);assertThat(p.path("product").path("id").asText()).isEqualTo(product);assertThat(p.path("product").path("defaultSkuId").asText()).isEqualTo(sku);assertThat(p.path("product").path("cover").asText()).isEqualTo(cover);assertThat(p.path("matchingPrice").decimalValue()).isEqualByComparingTo("99");assertThat(p.path("recommendation").path("state").asText()).isEqualTo(evidence?"AVAILABLE":"UNAVAILABLE");if(evidence)assertThat(p.path("recommendation").path("quote").asText()).contains("本商品适合通勤");}
    void action(String name,String version,String action,int sourceVersion,String token,int status)throws Exception{json(name,"POST","/admin/knowledge/versions/"+version+"/"+action,token,null,com.example.smartmall.test.KnowledgeActionPayloads.body(version,action,sourceVersion),status);}
    JsonNode upload(String name,String path,String token,String filename,String mime,byte[] bytes,int status)throws Exception{String boundary="PublishedGuideMultipart";var b=new java.io.ByteArrayOutputStream();b.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));b.write(bytes);b.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(b.toByteArray()));var response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return data(response);}
    void verifyImage(String cover,byte[] image)throws Exception{var response=call("public-created-cover","GET",cover.substring("/api/v1".length()),null,null,null,307);URI signed=URI.create(response.headers().firstValue("Location").orElseThrow());assertThat(signed.getHost()).isEqualTo(MINIO.getHost());assertThat(signed.getPort()).isEqualTo(MINIO.getMappedPort(9000));var bytes=http.send(HttpRequest.newBuilder(signed).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());assertThat(bytes.statusCode()).isEqualTo(200);assertThat(bytes.body()).isEqualTo(image);requests.add(Map.of("case","signed-created-cover-bytes","status",200,"scope","local synthetic storage GET; URL omitted"));}
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return response;}
    void record(String name,HttpResponse<String> response,int status){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey","password_hash",UPSTREAM_MARKER);}
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            var active=fault;boolean matched=false;for(var input:request.path("input"))if(active!=null && input.asText().contains(active.marker))matched=true;
            if(matched){
                int attempt=active.attempts.incrementAndGet();
                if(attempt==1){active.firstEntered.countDown();awaitGate(active.firstRelease);active.failureReleased=true;reply(e,503,Map.of("error",Map.of("message",UPSTREAM_MARKER,"type","service_unavailable")));FAILURE_RESPONSES.incrementAndGet();return;}
                if(attempt!=2)throw new java.io.IOException("Unexpected extra worker attempt");active.retryRequestMillis=System.currentTimeMillis();active.retryEntered.countDown();awaitGate(active.retryRelease);active.retryReleased=true;
            }
            int count=request.path("input").isArray()?request.path("input").size():1;var vectors=new ArrayList<Map<String,Object>>();for(int n=0;n<count;n++)vectors.add(Map.of("index",n,"embedding",List.of(1.0,0.0)));send(e,Map.of("data",vectors));}});
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHATS.incrementAndGet();var messages=request.path("messages");var user=JSON.readTree(messages.get(1).path("content").asText());String content;
            if(messages.get(0).path("content").asText().endsWith("Approved template:\n"+SLOT_PROMPT)){
                if(user.size()!=1 || !MESSAGE.equals(user.path("message").asText()))MODEL_REQUESTS_VALID.set(false);
                var output=new LinkedHashMap<String,Object>();output.put("category",Map.of("value","实时耳机","quote","实时耳机"));output.put("budget",Map.of("min",80,"max",120,"quote","预算80到120元"));output.put("scenario",Map.of("value","通勤","quote","场景通勤"));output.put("specs",List.of());output.put("excludeBrands",List.of());content=JSON.writeValueAsString(output);
            }else{var topics=new ArrayList<String>();for(var topic:user.path("allowedTopics")){if(topics.size()==2)break;topics.add(topic.asText());}if(topics.isEmpty())MODEL_REQUESTS_VALID.set(false);content=JSON.writeValueAsString(Map.of("topics",topics));}
            send(e,Map.of("choices",List.of(Map.of("message",Map.of("role","assistant","content",content),"finish_reason","stop"))));}});server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    static void awaitGate(CountDownLatch gate)throws java.io.IOException{try{if(!gate.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic retry gate timed out");}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic retry gate interrupted",ex);}}
    static void reply(com.sun.net.httpserver.HttpExchange e,int status,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);}
    static void send(com.sun.net.httpserver.HttpExchange e,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}
}
