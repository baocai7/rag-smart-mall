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
        "smart-mall.search.product-worker.enabled=false","smart-mall.search.product-worker.initial-delay-ms=0",
        "smart-mall.search.product-worker.scan-interval-ms=1000","smart-mall.search.product-worker.heartbeat-interval-ms=1000","smart-mall.search.product-worker.max-run-time=30s","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.connect-timeout=2s","smart-mall.infrastructure.minio.read-timeout=3s","smart-mall.infrastructure.minio.write-timeout=3s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=product-postwrite-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class ProductPostWriteCrashHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    static final String ACCESS="synthetic-product-postwrite",SECRET="synthetic-product-postwrite-secret",BUCKET="synthetic-product-postwrite";
    static final String PRODUCT_MARKER="ProductRetryPayloadXYZ",KNOWLEDGE_MARKER="KnowledgeRetryPayloadXYZ",UPSTREAM_MARKER="SYNTHETIC_PROVIDER_FAILURE_DO_NOT_PERSIST";
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。"+KNOWLEDGE_MARKER;
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    static final AtomicInteger WORKER_REQUESTS=new AtomicInteger();
    static final CountDownLatch FIRST_ENTERED=new CountDownLatch(1),FIRST_RELEASE=new CountDownLatch(1),SECOND_ENTERED=new CountDownLatch(1),SECOND_RELEASE=new CountDownLatch(1);
    static volatile long secondArrivalMillis;
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("product_postwrite_crash_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z").withImagePullPolicy(n->false)
            .withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false)
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    static Map<String,String> configuration(){
        var values=new LinkedHashMap<String,String>();
        for(String entry:ProductPostWriteCrashHttpIT.class.getAnnotation(SpringBootTest.class).properties()){int i=entry.indexOf('=');values.put(entry.substring(0,i),entry.substring(i+1));}
        values.put("spring.datasource.url",MYSQL.getJdbcUrl());values.put("spring.datasource.username",MYSQL.getUsername());values.put("spring.datasource.password",MYSQL.getPassword());
        values.put("spring.data.redis.host",REDIS.getHost());values.put("spring.data.redis.port",String.valueOf(REDIS.getMappedPort(6379)));values.put("spring.data.redis.password","");
        values.put("spring.elasticsearch.uris","http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        values.put("smart-mall.infrastructure.minio.endpoint","http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));values.put("smart-mall.infrastructure.minio.access-key",ACCESS);values.put("smart-mall.infrastructure.minio.secret-key",SECRET);values.put("smart-mall.infrastructure.minio.bucket",BUCKET);
        values.put("smart-mall.embedding.base-url","http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");values.put("smart-mall.chat.base-url","http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        values.put("smart-mall.security.secrets.jwt-private-key",JwtTestKeys.privateKey());values.put("smart-mall.security.secrets.jwt-public-key",JwtTestKeys.publicKey());return values;
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){configuration().forEach((k,v)->r.add(k,()->v));}
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@Autowired io.minio.MinioClient minio;
    @Autowired ProductSearchIndexProvisioner productIndexes;
    @Autowired ProductOutboxWorkerProperties productProperties;@Autowired KnowledgeIndexWorkerProperties knowledgeProperties;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    @Autowired ElasticsearchClient es;@Autowired ModelCallBudgetStatusPort budget;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();final List<Map<String,Object>> requests=new ArrayList<>(),work=new ArrayList<>();
    final List<Process> children=new ArrayList<>();Path fixtureDirectory;
    @AfterEach void stopChildren()throws Exception{FIRST_RELEASE.countDown();SECOND_RELEASE.countDown();for(Process child:children)if(child.isAlive()){child.destroy();if(!child.waitFor(10,TimeUnit.SECONDS)){child.destroyForcibly();assertThat(child.waitFor(10,TimeUnit.SECONDS)).isTrue();}}}
    @AfterAll static void close(){FIRST_RELEASE.countDown();SECOND_RELEASE.countDown();MODEL.stop(0);THREADS.shutdownNow();}
    record Guest(String id,String cookie) { }
    Map<String,Object> lastTurn;

    @Test @Timeout(240)
    void postWriteProcessDeathReplaysSameDocumentAndCommitsSqlAfterLeaseExpiry()throws Exception{
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).isEmpty();assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).hasSize(1);
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);String operator=login(0);
        String product=json("create-product","POST","/admin/products",operator,null,Map.of("productNo","POSTWRITE-CRASH-P1","categoryId",944101,"title","CreatedGuide headphones","description",PRODUCT_MARKER,"servicePolicy","Synthetic policy"),201).path("id").asText();
        String file=upload("upload-main-image","/admin/files/product-media",operator,"cover.png","image/png",png(),201).path("fileId").asText();
        json("bind-main-image","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        String sku=json("create-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","POSTWRITE-CRASH-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        json("submit-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);
        Process first=startWorker(1);await("child-review-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==3);
        var guest=guest();confirmPreferences(guest);String cover="/api/v1/files/"+file+"/content";
        json("publish-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);
        assertThat(FIRST_ENTERED.await(10,TimeUnit.SECONDS)).isTrue();assertThat(first.isAlive()).isTrue();
        long event=jdbc.queryForObject("SELECT id FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",Long.class,product),job=jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product);
        String originalOwner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE id=?",String.class,event),originalToken=jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE id=?",String.class,event);assertThat(originalOwner).startsWith("product-");assertThat(originalToken).isNotBlank();
        var firstHeartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event);
        await("child-product-heartbeat-renewed",()->jdbc.queryForObject("SELECT heartbeat_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event).isAfter(firstHeartbeat));
        co.elastic.clients.elasticsearch.core.GetResponse<Map> beforeDocument;
        try(var rowLock=jdbc.getDataSource().getConnection()){
            rowLock.setAutoCommit(false);
            try{
                try(var statement=rowLock.prepareStatement("SELECT version,search_version FROM mall_product WHERE id=? FOR UPDATE")){
                    statement.setLong(1,Long.parseLong(product));try(var rows=statement.executeQuery()){assertThat(rows.next()).isTrue();assertThat(rows.getInt("version")).isEqualTo(4);assertThat(rows.getInt("search_version")).isEqualTo(3);}
                }
                FIRST_RELEASE.countDown();await("es-written-and-search-visible-with-sql-ack-blocked",()->esWrittenAndVisible(product));
                beforeDocument=es.get(r->r.index(productIndexes.configuredContract().physicalIndexName()).id(product),Map.class);
                assertThat(beforeDocument.seqNo()).isNotNull();assertThat(beforeDocument.primaryTerm()).isNotNull();assertThat(beforeDocument.version()).isEqualTo(5L);assertThat(((Number)beforeDocument.source().get("version")).longValue()).isEqualTo(4L);
                assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
                assertUnclaimed(event,job,originalOwner,originalToken);assertThat(first.isAlive()).isTrue();
                first.destroyForcibly();assertThat(first.waitFor(10,TimeUnit.SECONDS)).isTrue();assertThat(first.isAlive()).isFalse();
                work.add(Map.of("stage","actual-post-es-pre-sql-death","esSearchVisible",true,"businessVersion",4,"externalVersion",5,"sqlSearchVersion",3,"catalogRowLockHeld",true,"processExited",true));
            }finally{rowLock.rollback();}
        }
        var lastHeartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event);var oldExpiry=jdbc.queryForObject("SELECT lease_until FROM ops_outbox_event WHERE id=?",LocalDateTime.class,event);
        assertThat(Duration.between(lastHeartbeat,oldExpiry).toMillis()).isEqualTo(60000);assertThat(jdbc.queryForObject("SELECT lease_until FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isEqualTo(oldExpiry);
        long dueMillis=oldExpiry.toInstant(ZoneOffset.UTC).toEpochMilli();assertThat(dueMillis).isGreaterThan(System.currentTimeMillis());assertUnclaimed(event,job,originalOwner,originalToken);
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,job)).isNull();assertUnclaimed(event,job,originalOwner,originalToken);
        assertCandidate(plan(turn(guest)),product,sku,cover,false);
        assertThat(json("postwrite-unconfirmed-product-query","GET","/admin/products/"+product,operator,null,null,200).path("esVersion").asInt()).isEqualTo(3);
        Process restarted=startWorker(2);assertThat(restarted.pid()).isNotEqualTo(first.pid());assertThat(System.currentTimeMillis()).as("Restart ready before old lease expires").isLessThan(dueMillis);
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(80);int checks=0;
        try{
            while(SECOND_ENTERED.getCount()>0&&System.nanoTime()<deadline){if(System.currentTimeMillis()+250<dueMillis){assertUnclaimed(event,job,originalOwner,originalToken);checks++;}Thread.sleep(100);}
            assertThat(SECOND_ENTERED.getCount()).isZero();assertThat(checks).isPositive();assertThat(secondArrivalMillis).isGreaterThanOrEqualTo(dueMillis);
            assertThat(jdbc.queryForObject("SELECT id FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=4",Long.class,product)).isEqualTo(event);assertThat(jdbc.queryForObject("SELECT id FROM ops_index_job WHERE product_id=? AND target_version=4",Long.class,product)).isEqualTo(job);
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_outbox_event WHERE id=?",String.class,event),token=jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE id=?",String.class,event);assertThat(owner).startsWith("product-").isNotEqualTo(originalOwner);assertThat(token).isNotBlank().isNotEqualTo(originalToken);
            assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo(owner);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id=?",Integer.class,event)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,job)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(3);
            work.add(Map.of("stage","postwrite-process-reclaimed","forcedProcessDeath",true,"differentProcess",true,"sameEventAndJob",true,"newOwnerAndToken",true,"leaseSeconds",60,"beforeExpiryChecks",checks,"requestAfterStoredExpiry",true,"retryCount",1));
        }finally{SECOND_RELEASE.countDown();}
        await("restarted-product-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==4);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id=?",String.class,event)).isEqualTo("PUBLISHED");assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("SUCCEEDED");
        assertThat(jdbc.queryForObject("SELECT lease_token FROM ops_outbox_event WHERE id=?",String.class,event)).isNull();assertThat(jdbc.queryForObject("SELECT lease_owner FROM ops_index_job WHERE id=?",String.class,job)).isNull();
        var projection=es.get(r->r.index(productIndexes.configuredContract().physicalIndexName()).id(product),Map.class);assertThat(projection.found()).isTrue();assertThat(projection.version()).isEqualTo(5L);assertThat(((Number)projection.source().get("version")).longValue()).isEqualTo(4L);assertThat(projection.source().get("status")).isEqualTo("ON_SALE");
        assertThat(projection.seqNo()).isEqualTo(beforeDocument.seqNo());assertThat(projection.primaryTerm()).isEqualTo(beforeDocument.primaryTerm());assertThat(projection.source()).isEqualTo(beforeDocument.source());
        work.add(Map.of("stage","same-document-replay-confirmed","externalVersionUnchanged",true,"sequenceAndTermUnchanged",true,"sourceUnchanged",true,"sqlSearchVersion",4,"sameEventAndJobCompleted",true));
        assertCandidate(plan(turn(guest)),product,sku,cover,false);
        String source=json("create-product-knowledge","POST","/admin/knowledge/sources",operator,null,Map.of("sourceCode","POSTWRITE_CRASH_K1","productId",product,"sourceType","PRODUCT_SPEC","title","CreatedGuide product statement"),201).path("id").asText();
        var reception=upload("upload-real-txt","/admin/knowledge/sources/"+source+"/versions",operator,"guide.txt","text/plain",CONTENT.getBytes(StandardCharsets.UTF_8),202);String version=reception.path("versionId").asText(),knowledgeJob=reception.path("jobId").asText();
        await("knowledge-completed-after-replay",()->"SUCCEEDED".equals(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,knowledgeJob)));action("publish-product-knowledge",version,"publish",0,operator,200);
        var response=turn(guest);var published=plan(response);assertCandidate(published,product,sku,cover,true);assertThat(published.path("guideRound").asInt()).isEqualTo(3);
        int beforeEmbedding=EMBEDDINGS.get(),beforeChat=CHATS.get();assertThat(rawTurn(guest,lastTurn,200).body()).isEqualTo(response.body());
        var history=json("restarted-product-history","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(history.get(5).path("guidePlan")).isEqualTo(published);assertThat(EMBEDDINGS.get()).isEqualTo(beforeEmbedding);assertThat(CHATS.get()).isEqualTo(beforeChat);
        json("off-sale-after-restart","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",4),200);await("restart-worker-off-sale-projected",()->jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product)==5);noCandidates(plan(turn(guest)));
        var oldHistory=json("old-plan-retained-after-off-sale","GET","/assistant/sessions/"+guest.id()+"/messages?limit=100",null,guest.cookie(),null,200).path("items");assertThat(oldHistory.get(5).path("guidePlan")).isEqualTo(published);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE status='PUBLISHED'",Integer.class)).isEqualTo(3);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isEqualTo(4);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(4);assertThat(jdbc.queryForObject("SELECT SUM(retry_count) FROM ops_index_job",Integer.class)).isEqualTo(1);
        assertThat(WORKER_REQUESTS.get()).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());assertThat(MODEL_REQUESTS_VALID.get()).isTrue();assertThat(restarted.isAlive()).isTrue();
        Path output=Path.of("target/gates/product-postwrite-crash-http.json");Files.createDirectories(output.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,"observations",work,
                "facts",Map.of("workerProcessesStarted",2,"forcedWorkerDeaths",1,"workerEmbeddingRequests",2,"jobRetries",1,"publishedProductEvents",3,"succeededIndexJobs",4,"persistedCitations",1,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0),
                "scope","Actual product JVM death after ES write/search visibility but before SQL acknowledgement; unchanged 60s lease, same document replay and atomic SQL confirmation",
                "limitations","One post-ES/pre-SQL crash with fixture row lock, sequential JVMs and API host alive, 1s scan/heartbeat/local models; not concurrent instances, arbitrary late writes, repeated crashes, full API failover or capacity SLA"));
    }
    boolean esWrittenAndVisible(String product){
        try{
            var result=es.search(r->r.index(productIndexes.configuredContract().physicalIndexName()).size(1).query(q->q.term(t->t.field("status").value("ON_SALE"))),Map.class);
            if(result.hits().hits().size()!=1)return false;
            var hit=result.hits().hits().getFirst();return product.equals(hit.id())&&hit.source()!=null&&((Number)hit.source().get("version")).longValue()==4;
        }catch(java.io.IOException e){return false;}
    }
    void assertUnclaimed(long event,long job,String owner,String token){
        assertThat(jdbc.queryForMap("SELECT status,lease_owner,lease_token,retry_count FROM ops_outbox_event WHERE id=?",event)).containsEntry("status","PROCESSING").containsEntry("lease_owner",owner).containsEntry("lease_token",token).containsEntry("retry_count",0);
        assertThat(jdbc.queryForMap("SELECT status,lease_owner,retry_count FROM ops_index_job WHERE id=?",job)).containsEntry("status","RUNNING").containsEntry("lease_owner",owner).containsEntry("retry_count",0);
    }
    void noCandidates(JsonNode plan){assertThat(plan.path("candidateCount").asInt()).isZero();assertThat(plan.path("products").size()).isZero();}
    Process startWorker(int number)throws Exception{
        if(fixtureDirectory==null){Files.createDirectories(Path.of("target/gates"));fixtureDirectory=Files.createTempDirectory(Path.of("target/gates"),"product-postwrite-crash-").toAbsolutePath();}
        Path helper=fixtureDirectory.resolve("classes/processfixture/ProductWorkerProcess.class");if(!Files.exists(helper)){Files.createDirectories(helper.getParent());try(var input=getClass().getClassLoader().getResourceAsStream("processfixture/ProductWorkerProcess.class")){if(input==null)throw new IllegalStateException("Missing worker launcher class");Files.copy(input,helper);}}
        var values=configuration();values.put("server.port","0");values.put("smart-mall.knowledge.index-worker.enabled","false");values.put("smart-mall.search.product-worker.enabled","true");
        var settings=new Properties();settings.putAll(values);Path config=fixtureDirectory.resolve("worker-"+number+".properties");try(var output=Files.newOutputStream(config,StandardOpenOption.CREATE_NEW)){settings.store(output,"Only synthetic isolated fixture values; never archive as evidence");}
        String raw=System.getProperty("surefire.test.class.path",System.getProperty("java.class.path"));var entries=new ArrayList<String>();entries.add(helper.getParent().getParent().toString());
        for(String entry:raw.split(java.io.File.pathSeparator)){Path path=Path.of(entry).toAbsolutePath().normalize();if(!path.endsWith("test-classes"))entries.add(path.toString());}
        assertThat(entries).noneMatch(e->e.endsWith("/target/test-classes"));Path log=fixtureDirectory.resolve("worker-"+number+".log");
        Path childTemp=fixtureDirectory.resolve("tmp");Files.createDirectories(childTemp);
        var builder=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin/java").toString(),"-Xmx384m","-Duser.home="+fixtureDirectory,"-Djava.io.tmpdir="+childTemp,"-cp",String.join(java.io.File.pathSeparator,entries),"processfixture.ProductWorkerProcess",config.toUri().toString());
        builder.environment().clear();builder.directory(fixtureDirectory.toFile());builder.redirectErrorStream(true);builder.redirectOutput(log.toFile());Process child=builder.start();children.add(child);assertThat(child.pid()).isNotEqualTo(ProcessHandle.current().pid());
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);while(System.nanoTime()<deadline){if(!child.isAlive())throw new AssertionError("Synthetic worker exited before readiness; inspect its local fixture log");if(Files.exists(log)&&Files.readString(log).contains("SYNTHETIC_PRODUCT_WORKER_READY")){work.add(Map.of("stage","worker-ready","instance",number,"environmentCleared",true,"productionClasspathOnly",true));return child;}Thread.sleep(100);}
        throw new AssertionError("Synthetic worker readiness deadline exceeded");
    }
    void await(String phase,java.util.function.BooleanSupplier ready)throws Exception{long start=System.nanoTime(),deadline=start+TimeUnit.SECONDS.toNanos(20);int polls=0;while(System.nanoTime()<deadline){polls++;if(ready.getAsBoolean()){work.add(Map.of("stage",phase,"polls",polls,"elapsedMs",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)));return;}Thread.sleep(100);}throw new AssertionError("Timed out awaiting process state: "+phase);}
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
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);return response;}
    void record(String name,HttpResponse<String> response,int status){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey","password_hash",UPSTREAM_MARKER);}
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            boolean worker=false;for(var input:request.path("input"))if(input.asText().contains(PRODUCT_MARKER))worker=true;
            if(worker){int n=WORKER_REQUESTS.incrementAndGet();if(n==1){FIRST_ENTERED.countDown();awaitGate(FIRST_RELEASE);}else if(n==2){secondArrivalMillis=System.currentTimeMillis();SECOND_ENTERED.countDown();awaitGate(SECOND_RELEASE);}else throw new java.io.IOException("Unexpected extra worker request");}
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
