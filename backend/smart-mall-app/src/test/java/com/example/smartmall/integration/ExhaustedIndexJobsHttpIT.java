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
        "smart-mall.deployment.elasticsearch-index-prefix=exhausted-index-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class ExhaustedIndexJobsHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    static final String ACCESS="synthetic-exhausted-index",SECRET="synthetic-exhausted-index-secret",BUCKET="synthetic-exhausted-index";
    static final String PRODUCT_MARKER="ProductRetryPayloadXYZ",KNOWLEDGE_MARKER="KnowledgeRetryPayloadXYZ",UPSTREAM_MARKER="SYNTHETIC_PROVIDER_FAILURE_DO_NOT_PERSIST";
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。"+KNOWLEDGE_MARKER;
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    static final AtomicBoolean PROVIDER_HEALTHY=new AtomicBoolean(false);
    static final AtomicInteger FAILURE_RESPONSES=new AtomicInteger();
    record Attempt(int number,long arrivalMillis,CountDownLatch release) { }
    static class FailurePlan {
        final String marker;final AtomicInteger requests=new AtomicInteger(),failures=new AtomicInteger();
        final BlockingQueue<Attempt> entered=new LinkedBlockingQueue<>();
        final List<Attempt> all=new CopyOnWriteArrayList<>();
        FailurePlan(String marker){this.marker=marker;}
        void close(){all.forEach(a->a.release().countDown());}
    }
    static final FailurePlan PRODUCT_FAULT=new FailurePlan(PRODUCT_MARKER),KNOWLEDGE_FAULT=new FailurePlan(KNOWLEDGE_MARKER);
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("exhausted_index_jobs_it").withUsername("test").withPassword("synthetic-test");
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
    @AfterAll static void close(){PRODUCT_FAULT.close();KNOWLEDGE_FAULT.close();MODEL.stop(0);THREADS.shutdownNow();}
    record Guest(String id,String cookie) { }
    Map<String,Object> lastTurn;

    @Test @Timeout(330)
    void repeatedProviderFailuresExhaustRealBudgetsAndStayTerminalAfterRecovery()throws Exception{
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).hasSize(1);
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","EXHAUST-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","EXHAUST-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201);
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);
        await("review-auto-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        var guest=guest();confirmPreferences(guest);
        json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","EXHAUST_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        var reception=upload("upload-first-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);
        String version=reception.path("versionId").asText(),knowledgeJob=reception.path("jobId").asText();long productJob=0;long productDue=0,knowledgeDue=0;
        Set<String> productOwners=new HashSet<>(),knowledgeOwners=new HashSet<>();
        for(int round=1;round<=4;round++){
            int attemptNumber=round;long waitSeconds=round==1?15:((30L<<(round-2))+15);
            Attempt pa=null,ka=null;
            try{
                pa=PRODUCT_FAULT.entered.poll(waitSeconds,TimeUnit.SECONDS);assertThat(pa).as("Product attempt "+round).isNotNull();
                ka=KNOWLEDGE_FAULT.entered.poll(15,TimeUnit.SECONDS);assertThat(ka).as("Knowledge attempt "+round).isNotNull();
                assertThat(pa.number()).isEqualTo(round);assertThat(ka.number()).isEqualTo(round);
                if(round>1){assertThat(pa.arrivalMillis()).isGreaterThanOrEqualTo(productDue);assertThat(ka.arrivalMillis()).isGreaterThanOrEqualTo(knowledgeDue);}
                long currentJob=jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product);
                if(round==1)productJob=currentJob;else assertThat(currentJob).isEqualTo(productJob);
                String po=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,productJob),ko=jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,knowledgeJob);
                assertThat(po).startsWith("product-");assertThat(ko).startsWith("knowledge-");assertThat(productOwners.add(po)).isTrue();assertThat(knowledgeOwners.add(ko)).isTrue();
                assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,productJob)).isEqualTo(round-1);
                assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,knowledgeJob)).isEqualTo(round-1);
                work.add(Map.of("stage","automatic-attempt","attempt",round,"sameJobs",true,"freshOwners",true,"afterStoredDeadlines",true));
            }finally{if(pa!=null)pa.release().countDown();if(ka!=null)ka.release().countDown();}
            final long pj=productJob;String expected=round<4?"RETRY_WAIT":"FAILED";
            await("product-after-attempt-"+round,()->expected.equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,pj)));
            await("knowledge-after-attempt-"+round,()->expected.equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));
            int count=Math.min(round,3);assertJob(operator,"/admin/catalog/index-jobs/",productJob,expected,count);assertJob(operator,"/admin/knowledge/jobs/",Long.parseLong(knowledgeJob),expected,count);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();
            assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,version)).isEqualTo("FAILED");
            assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
            if(round<4){productDue=retryDeadline(productJob,30L<<(round-1));knowledgeDue=retryDeadline(Long.parseLong(knowledgeJob),30L<<(round-1));}
            if(round==1){noCandidates(plan(turn(guest)));action("pending-failure-not-publishable",version,"publish",0,operator,409);}
        }
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product)).isEqualTo("DEAD");
        assertTerminal(productJob);assertTerminal(Long.parseLong(knowledgeJob));
        assertThat(jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",String.class,product)).isNull();
        assertThat(FAILURE_RESPONSES.get()).isEqualTo(8);assertThat(PRODUCT_FAULT.requests.get()).isEqualTo(4);assertThat(KNOWLEDGE_FAULT.requests.get()).isEqualTo(4);
        json("exhausted-product-retry-rejected","POST","/admin/catalog/index-jobs/"+productJob+"/retry",operator,null,null,409);
        json("exhausted-knowledge-retry-rejected","POST","/admin/knowledge/jobs/"+knowledgeJob+"/retry",operator,null,null,409);
        action("exhausted-knowledge-not-publishable",version,"publish",0,operator,409);noCandidates(plan(turn(guest)));
        var productFinished=jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,productJob);var knowledgeFinished=jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,knowledgeJob);
        PROVIDER_HEALTHY.set(true);
        // New work proves both schedulers still run after old exhausted work has become terminal.
        json("off-sale-new-event","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",4),200);
        await("new-product-event-succeeded",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==5);
        var recovery=upload("upload-new-version-after-provider-recovery","/admin/knowledge/sources/"+source+"/versions",operator,"guide-v2.txt","text/plain",(CONTENT+"恢复后新版本资料。").getBytes(StandardCharsets.UTF_8),202);
        String newJob=recovery.path("jobId").asText(),newVersion=recovery.path("versionId").asText();assertThat(newJob).isNotEqualTo(knowledgeJob);assertThat(newVersion).isNotEqualTo(version);
        await("new-knowledge-job-succeeded",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,newJob)));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,newVersion)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,newJob)).isZero();action("publish-new-verified-version",newVersion,"publish",0,operator,200);
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);int observations=0;
        while(System.nanoTime()<until){assertTerminal(productJob);assertTerminal(Long.parseLong(knowledgeJob));assertThat(PRODUCT_FAULT.requests.get()).isEqualTo(4);assertThat(KNOWLEDGE_FAULT.requests.get()).isEqualTo(5);observations++;Thread.sleep(100);}
        work.add(Map.of("stage","terminal-observation-after-recovery","minimumSeconds",10,"observations",observations,"newProductEventSucceeded",true,"newKnowledgeJobSucceeded",true,"oldJobsResumed",false));
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,productJob)).isEqualTo(productFinished);assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,knowledgeJob)).isEqualTo(knowledgeFinished);
        noCandidates(plan(turn(guest)));assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,version)).isZero();assertThat(es.count(r->r.index(knowledgeIndexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isEqualTo(5);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='FAILED'",Integer.class)).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT SUM(retry_count) FROM ops_index_job",Integer.class)).isEqualTo(6);assertThat(FAILURE_RESPONSES.get()).isEqualTo(8);
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();
        Path output=Path.of("target/gates/exhausted-index-jobs-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                "facts",Map.of("injectedProvider503",8,"productFailedAttempts",4,"knowledgeFailedAttempts",4,"jobRetries",6,"terminalJobs",2,"newSuccessfulJobs",2,"persistedCitations",0,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0),
                "scope","Automatic retry exhaustion under unchanged 30/60/120s backoff; provider recovery does not restart old jobs; actual new API work confirms schedulers remain operational",
                "limitations","Single JVM, 1s scan, local synthetic models and 10s post-recovery observation, no default latency/capacity/crash/lease-stealing/multi-instance or real-provider acceptance"));
    }
    void noCandidates(JsonNode p){assertThat(p.path("candidateCount").asInt()).isZero();assertThat(p.path("products").size()).isZero();}
    void assertJob(String operator,String path,long job,String status,int retries)throws Exception{
        var j=json("job-"+status+"-"+retries,"GET",path+job,operator,null,null,200);assertThat(j.path("status").asText()).isEqualTo(status);assertThat(j.path("retryCount").asInt()).isEqualTo(retries);assertThat(j.path("maxRetry").asInt()).isEqualTo(3);assertThat(j.path("errorCode").asText()).isEqualTo("EMBEDDING_UNAVAILABLE");
        assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();
        assertThat(Optional.ofNullable(jdbc.queryForObject("SELECT error_message FROM ops_index_job WHERE id=?",String.class,job)).orElse("")).doesNotContain(UPSTREAM_MARKER);
    }
    void assertTerminal(long job){assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("FAILED");assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(3);for(String col:List.of("lease_owner","lease_until","next_retry_at"))assertThat(jdbc.queryForObject("SELECT "+col+" FROM ops_index_job WHERE id=?",Object.class,job)).isNull();assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNotNull();}
    long retryDeadline(long job,long seconds){var updated=jdbc.queryForObject("SELECT updated_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);var due=jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job);assertThat(Duration.between(updated,due).toSeconds()).isEqualTo(seconds);work.add(Map.of("stage","stored-backoff","seconds",seconds));return due.toInstant(ZoneOffset.UTC).toEpochMilli();}
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting exhaustion state: "+phase);}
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
    void action(String name,String version,String action,int sourceVersion,String token,int status)throws Exception{json(name,"POST","/admin/knowledge/versions/"+version+"/"+action,token,null,com.example.smartmall.test.KnowledgeActionPayloads.body(version,action,sourceVersion),status);}
    JsonNode upload(String name,String path,String token,String filename,String mime,byte[] bytes,int status)throws Exception{String boundary="PublishedGuideMultipart";var b=new java.io.ByteArrayOutputStream();b.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));b.write(bytes);b.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(b.toByteArray()));var response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return data(response);}
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return response;}
    void record(String name,HttpResponse<String> response,int status){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey","password_hash",UPSTREAM_MARKER);}
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            FailurePlan active=null;for(var input:request.path("input")){if(input.asText().contains(PRODUCT_MARKER))active=PRODUCT_FAULT;if(input.asText().contains(KNOWLEDGE_MARKER))active=KNOWLEDGE_FAULT;}
            if(active!=null){active.requests.incrementAndGet();if(!PROVIDER_HEALTHY.get()){
                int n=active.failures.incrementAndGet();var attempt=new Attempt(n,System.currentTimeMillis(),new CountDownLatch(1));active.all.add(attempt);active.entered.add(attempt);awaitGate(attempt.release());
                reply(e,503,Map.of("error",Map.of("message",UPSTREAM_MARKER,"type","service_unavailable")));FAILURE_RESPONSES.incrementAndGet();return;
            }}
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
