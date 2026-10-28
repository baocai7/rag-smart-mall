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

/** Real login, strict rebuild HTTP and automatic workers; product/media/SKU/status use production HTTP. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","springdoc.api-docs.enabled=true",
        "spring.datasource.hikari.maximum-pool-size=2","spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
        "smart-mall.search.product-rebuild.enabled=true","smart-mall.search.product-rebuild.initial-delay-ms=0","smart-mall.search.product-rebuild.scan-interval-ms=1000",
        "smart-mall.search.product-rebuild.heartbeat-interval-ms=1000","smart-mall.search.product-rebuild.batch-size=5","smart-mall.search.product-rebuild.max-batch-run-time=30s","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.knowledge.index-worker.initial-delay-ms=0",
        "smart-mall.knowledge.index-worker.scan-interval-ms=1000","smart-mall.knowledge.index-worker.heartbeat-interval-ms=1000","smart-mall.knowledge.index-worker.max-run-time=30s",
        "smart-mall.search.product-worker.enabled=true","smart-mall.search.product-worker.initial-delay-ms=0",
        "smart-mall.search.product-worker.scan-interval-ms=1000","smart-mall.search.product-worker.heartbeat-interval-ms=1000","smart-mall.search.product-worker.max-run-time=30s","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.connect-timeout=2s","smart-mall.infrastructure.minio.read-timeout=3s","smart-mall.infrastructure.minio.write-timeout=3s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=rebuild-workflow-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class ProductRebuildWorkflowHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String ORIGIN="http://localhost:5173",PASSWORD="SyntheticPublishedGuide123!";
    static final String ACCESS="synthetic-rebuild-http",SECRET="synthetic-rebuild-http-secret",BUCKET="synthetic-rebuild-http";
    static final String SLOT_PROMPT="Extract the current explicit shopping preferences.",QUESTION_PROMPT="Select only approved guide topics.";
    static final String MESSAGE="实时耳机，预算80到120元，场景通勤";
    static final String CONTENT="本商品适合通勤。CreatedGuide headphones采用柔软头梁和轻量外壳，支持日常佩戴，头梁可以调整长度。";
    static final AtomicInteger EMBEDDINGS=new AtomicInteger(),CHATS=new AtomicInteger();
    static final AtomicBoolean MODEL_REQUESTS_VALID=new AtomicBoolean(true);
    static final AtomicBoolean BLOCK_NEXT=new AtomicBoolean();static final AtomicInteger BLOCKED=new AtomicInteger(),RELEASED=new AtomicInteger();
    static volatile CountDownLatch entered=new CountDownLatch(0),release=new CountDownLatch(0);
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("rebuild_workflow_http_it").withUsername("test").withPassword("synthetic-test");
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
    static final String BASE="/admin/catalog/index-rebuilds";
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;
    @Autowired io.minio.MinioClient minio;@Autowired ProductSearchIndexProvisioner productIndexes;@Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    @Autowired ElasticsearchClient es;@Autowired ModelCallBudgetStatusPort budget;@Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.context.ApplicationContext context;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());final Map<String,Object> facts=new LinkedHashMap<>();
    boolean completed;
    record Guest(String id,String cookie) { }
    @AfterAll static void close(){release.countDown();MODEL.stop(0);THREADS.shutdownNow();}

    @Test @Timeout(360)
    void realAdministratorHttpAndAutomaticWorkersCompleteCancelRebuildPublishAndGuide()throws Exception{
        assertThat(context.getBeansOfType(ProductRebuildScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(ProductPublicationScheduler.class)).hasSize(1);assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).hasSize(1);
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        // Deployment fixtures only. No product alias switch or direct worker invocation after this point.
        productIndexes.switchReadAlias(null);knowledgeIndexes.provision();
        String admin=login(0),operator=login(1),customer=login(2);
        var operatorIdentity=json("operator-maintenance-grant-without-platform-role","GET","/auth/me",operator,null,null,200);
        assertThat(operatorIdentity.path("permissions").toString()).contains("maintenance:manage");assertThat(operatorIdentity.path("roles").toString()).doesNotContain("PLATFORM_ADMIN");
        call("anonymous-preview","GET",BASE+"/preview",null,null,null,401);call("invalid-jwt-preview","GET",BASE+"/preview","synthetic-invalid-jwt",null,null,401);
        call("operator-permission-is-not-platform-role","GET",BASE+"/preview",operator,null,null,403);call("customer-preview","GET",BASE+"/preview",customer,null,null,403);
        json("initial-empty-preview","GET",BASE+"/preview",admin,null,null,200);
        // Current authorization must survive stale cached grants and fail closed on DB unavailability.
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
        try{call("current-maintenance-revocation","GET",BASE+"/preview",admin,null,null,403);}finally{jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
        json("restored-maintenance-same-jwt","GET",BASE+"/preview",admin,null,null,200);
        try(var first=dataSource.getConnection();var second=dataSource.getConnection()){
            var unavailable=call("authorization-database-pool-unavailable","GET",BASE+"/preview",admin,null,null,503);assertThat(unavailable.headers().firstValue("Retry-After")).isPresent();
        }
        json("database-recovered-preview","GET",BASE+"/preview",admin,null,null,200);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class)).isZero();
        verifyOpenApi();
        var created=json("create-main-product","POST","/admin/products",operator,null,Map.of("productNo","REBUILD-HTTP-MAIN","categoryId",955101,"title","CreatedGuide headphones","description","Synthetic rebuild workflow","servicePolicy","Synthetic policy"),201);String product=created.path("id").asText();
        byte[] image=png();String file=upload(operator,image).path("fileId").asText();
        json("bind-main-cover","POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
        String sku=json("create-main-sku","POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","REBUILD-HTTP-SKU","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201).path("skus").get(0).path("id").asText();
        json("submit-main-review","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);await("review-worker-completion",()->version(product)==3);
        json("publish-main-catalog-product","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);await("catalog-published-worker-completion",()->version(product)==4);
        for(int n=1;n<=22;n++)json("create-draft-"+n,"POST","/admin/products",operator,null,Map.of("productNo","REBUILD-HTTP-DRAFT-"+n,"categoryId",955101,"title","Synthetic rebuild draft "+n,"description","Synthetic draft"),201);
        var preview=json("preview-all-23-rows","GET",BASE+"/preview",admin,null,null,200);assertThat(preview.path("products").asInt()).isEqualTo(23);assertThat(preview.path("maximumCallReservation").asInt()).isEqualTo(1);
        var request=admission(preview);String encoded=JSON.writeValueAsString(request);
        raw("duplicate-confirmation","POST",BASE,admin,encoded.replace("\"confirmation\":\"REBUILD\"","\"confirmation\":\"REBUILD\",\"confirmation\":\"REBUILD\""),400);
        var unknown=new LinkedHashMap<>(request);unknown.put("namespace","arbitrary");call("client-index-scope-rejected","POST",BASE,admin,null,unknown,400);
        call("query-scope-rejected","POST",BASE+"?namespace=arbitrary",admin,null,request,400);
        call("cursor-duplicate-rejected","GET",BASE+"?limit=1&limit=2",admin,null,null,400);call("noncanonical-detail-id","GET",BASE+"/01",admin,null,null,400);call("missing-job","GET",BASE+"/1",admin,null,null,404);
        arm();String cancelled;
        try{
            cancelled=json("request-cancellable-rebuild","POST",BASE,admin,null,request,202).path("id").asText();assertThat(entered.await(15,TimeUnit.SECONDS)).isTrue();
            var detail=json("building-job-http-responsive","GET",BASE+"/"+cancelled,admin,null,null,200);assertThat(detail.path("status").asText()).isEqualTo("BUILDING");assertThat(detail.path("reservedEmbeddingCalls").asInt()).isEqualTo(1);
            String owner=jdbc.queryForObject("SELECT lease_owner FROM ops_product_index_rebuild WHERE id=?",String.class,cancelled);assertThat(owner).startsWith("rebuild-");
            var heartbeat=jdbc.queryForObject("SELECT heartbeat_at FROM ops_product_index_rebuild WHERE id=?",java.sql.Timestamp.class,cancelled);
            await("rebuild-scheduler-heartbeat",()->jdbc.queryForObject("SELECT heartbeat_at FROM ops_product_index_rebuild WHERE id=?",java.sql.Timestamp.class,cancelled).after(heartbeat));
            facts.put("automaticRebuildHeartbeatObserved",true);
            call("early-publish-building-conflict","POST",BASE+"/"+cancelled+"/publish",admin,null,publication(detail),409);
            var another=admission(preview);call("concurrent-active-rebuild-conflict","POST",BASE,admin,null,another,409);
            aliasIs(1);assertSearch(product,sku,file);
            assertThat(json("cancel-building","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200).path("status").asText()).isEqualTo("CANCELLED");
            json("cancel-idempotent","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200);
        }finally{release.countDown();}
        assertThat(json("replay-cancelled-request","POST",BASE,admin,null,request,202).path("status").asText()).isEqualTo("CANCELLED");
        var changed=new LinkedHashMap<>(request);changed.put("maxEmbeddingCalls",2);call("changed-idempotent-content","POST",BASE,admin,null,changed,409);
        var secondRequest=admission(preview);String job=json("request-full-rebuild","POST",BASE,admin,null,secondRequest,202).path("id").asText();
        await("automatic-full-backfill-ready",()->"READY".equals(status(job)));
        var ready=json("ready-job-detail","GET",BASE+"/"+job,admin,null,null,200);assertThat(ready.path("targetGeneration").asInt()).isEqualTo(3);assertThat(ready.path("processedProducts").asInt()).isEqualTo(23);aliasIs(1);
        assertThat(es.count(r->r.index("rebuild-workflow-http-it_product_v3")).count()).isEqualTo(23);assertThat(jdbc.queryForObject("SELECT SUM(acknowledged) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,job)).isZero();
        var firstPage=json("history-first-page","GET",BASE+"?limit=1",admin,null,null,200);assertThat(firstPage.path("items").get(0).path("id").asText()).isEqualTo(job);
        var next=json("history-next-page","GET",BASE+"?limit=1&cursor="+firstPage.path("nextCursor").asText(),admin,null,null,200);assertThat(next.path("items").get(0).path("id").asText()).isEqualTo(cancelled);assertThat(next.hasNonNull("nextCursor")).isFalse();
        int before=EMBEDDINGS.get();var old=es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class);var publish=publication(ready);
        var pool=Executors.newFixedThreadPool(2);try{
            var a=pool.submit(()->json("concurrent-publish-a","POST",BASE+"/"+job+"/publish",admin,null,publish,202));var b=pool.submit(()->json("concurrent-publish-b","POST",BASE+"/"+job+"/publish",admin,null,publish,202));a.get(15,TimeUnit.SECONDS);b.get(15,TimeUnit.SECONDS);
        }finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        await("automatic-alias-publication-and-acks",()->"PUBLISHED".equals(status(job)));aliasIs(3);assertThat(EMBEDDINGS.get()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=? AND acknowledged=1",Integer.class,job)).isEqualTo(23);
        assertThat(jdbc.queryForObject("SELECT active_generation FROM ops_product_index_state WHERE namespace='rebuild-workflow-http-it'",Integer.class)).isEqualTo(3);
        assertThat(json("published-confirmation-replay","POST",BASE+"/"+job+"/publish",admin,null,publish,202).path("status").asText()).isEqualTo("PUBLISHED");call("published-job-cannot-cancel","POST",BASE+"/"+job+"/cancel",admin,null,Map.of("confirmed",true),409);
        assertSearch(product,sku,file);verifyImage("/api/v1/files/"+file+"/content",image);assertGuide(product,sku,file,1);
        jdbc.execute("CREATE TRIGGER reject_live_edit_event BEFORE INSERT ON ops_outbox_event FOR EACH ROW BEGIN IF NEW.aggregate_type='PRODUCT' AND NEW.aggregate_id="+product+" AND NEW.aggregate_version=5 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic live edit event rejection'; END IF; END");
        try{call("live-edit-outbox-rejection","PATCH","/admin/products/"+product,operator,null,Map.of("title","Rejected synthetic title","version",4),503);}finally{jdbc.execute("DROP TRIGGER reject_live_edit_event");}
        assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT title FROM mall_product WHERE id=?",String.class,product)).isEqualTo("CreatedGuide headphones");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_id=? AND aggregate_version=5",Integer.class,product)).isZero();
        json("post-rebuild-product-update","PATCH","/admin/products/"+product,operator,null,Map.of("title","CreatedGuide revised headphones","version",4),200);await("incremental-follows-new-persistent-generation",()->version(product)==5);
        assertThat(jdbc.queryForObject("SELECT brand_id FROM mall_product WHERE id=?",Long.class,product)).isNull();
        facts.put("liveEditOutboxRollbackVerified",true);facts.put("nullableBrandPreserved",true);
        assertThat(((Number)es.get(r->r.index("rebuild-workflow-http-it_product_v3").id(product),Map.class).source().get("version")).longValue()).isEqualTo(5);
        assertThat(es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class).seqNo()).isEqualTo(old.seqNo());
        json("take-rebuilt-product-off-sale","PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","OFF_SALE","version",5),200);await("off-sale-new-generation-tombstone",()->version(product)==6);
        assertThat(json("off-sale-hidden-after-rebuild","GET","/search/products?q=CreatedGuide&mode=bm25",null,null,null,200).path("items").size()).isZero();assertGuide(product,sku,file,0);
        var tombstone=es.get(r->r.index("rebuild-workflow-http-it_product_v3").id(product),Map.class).source();assertThat(tombstone.get("status")).isEqualTo("OFF_SALE");assertThat(((Number)tombstone.get("version")).longValue()).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_id=? AND status='PUBLISHED'",Integer.class,product)).isEqualTo(4);
        assertThat(es.get(r->r.index("rebuild-workflow-http-it_product_v1").id(product),Map.class).seqNo()).isEqualTo(old.seqNo());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_REBUILD' AND action_code='PRODUCT_REBUILD_REQUESTED'",Integer.class)).isEqualTo(2);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_CANCELLED'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISHED'",Integer.class)).isEqualTo(1);
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(budget.snapshot().chatUsed()).isEqualTo(CHATS.get());
        facts.putAll(Map.of("productsCreatedThroughHttp",23,"cancelledRebuilds",1,"publishedRebuilds",1,"manifestAcknowledged",23,"activeGeneration",3,"finalBusinessVersion",6,"finalSearchVersion",6,"embeddingHttpCalls",EMBEDDINGS.get(),"chatHttpCalls",CHATS.get(),"manualWorkerCalls",0));facts.put("productAliasFixtureCalls",1);facts.put("oldIndexRetained",es.indices().exists(r->r.index("rebuild-workflow-http-it_product_v1")).value());facts.put("publicationExtraEmbeddingCalls",0);facts.put("currentDatabaseRoleGateVerified",true);
        completed=true;
    }
    @AfterEach void saveEvidence()throws Exception{
        facts.put("observedEmbeddingHttpCalls",EMBEDDINGS.get());facts.put("observedChatHttpCalls",CHATS.get());
        Path output=Path.of("target/gates/product-rebuild-workflow-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Actual login/JWT, strict rebuild HTTP, automatically scheduled backfill/publication/acknowledgement and normal product worker; API-created catalog/media/SKU reaching search/guide","limitations","Single JVM, synthetic identities/category/prompts and initial alias deployment fixtures; local synthetic models, 1s scan/heartbeat; SQL grant revocation and connection-pool fault fixtures; not formal provider/UI/capacity or process failover"));
    }
    void bootstrap(){
        for(int n=0;n<3;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic rebuild workflow','ACTIVE')",955001+n,"rebuild_http_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",955001+n,n==0?"PLATFORM_ADMIN":n==1?"PRODUCT_OPERATOR":"CUSTOMER");}
        // A signed maintenance grant alone must not replace the current DB platform role.
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PRODUCT_OPERATOR'");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (955101,'REBUILD-HTTP-C','Synthetic rebuild headphones')");
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (955201,'GUIDE_FOLLOW_UP','Synthetic guide','Synthetic rebuild workflow',955001)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (955202,955201,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',955001)",QUESTION_PROMPT,QUESTION_PROMPT);
    }
    String login(int n)throws Exception{return json("login-"+n,"POST","/auth/login",null,null,Map.of("account","rebuild_http_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    Map<String,Object> admission(JsonNode preview){return Map.of("requestId",UUID.randomUUID().toString(),"expectedActiveGeneration",preview.path("activeGeneration").asInt(),"expectedContractFingerprint",preview.path("contractFingerprint").asText(),"maxProducts",23,"maxEmbeddingCalls",1,"confirmation","REBUILD");}
    Map<String,Object> publication(JsonNode job){return Map.of("sourceGeneration",job.path("sourceGeneration").asInt(),"targetGeneration",job.path("targetGeneration").asInt(),"contractFingerprint",job.path("contractFingerprint").asText(),"confirmation","PUBLISH");}
    String status(String id){return jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,id);}
    int version(String product){return jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product);}
    void aliasIs(int generation)throws Exception{assertThat(es.indices().getAlias(r->r.name("rebuild-workflow-http-it_product_read")).result().keySet()).containsExactly("rebuild-workflow-http-it_product_v"+generation);}
    void arm(){entered=new CountDownLatch(1);release=new CountDownLatch(1);BLOCK_NEXT.set(true);}
    void await(String name,java.util.function.BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);while(System.nanoTime()<end){if(condition.getAsBoolean())return;Thread.sleep(200);}throw new AssertionError(name+" did not complete automatically");}
    void assertSearch(String product,String sku,String file)throws Exception{var result=json("search-current-rebuilt-product","GET","/search/products?q=CreatedGuide&mode=bm25",null,null,null,200);assertThat(result.path("items").size()).isEqualTo(1);var card=result.path("items").get(0);assertThat(card.path("id").asText()).isEqualTo(product);assertThat(card.path("cover").asText()).isEqualTo("/api/v1/files/"+file+"/content");assertThat(card.path("price").asText()).isEqualTo("99.00");}
    void assertGuide(String product,String sku,String file,int count)throws Exception{
        var reception=call("create-guide-guest","POST","/assistant/sessions",null,null,Map.of(),201);var guest=new Guest(data(reception).path("sessionId").asText(),reception.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);
        var state=json("read-guide-state","GET","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),null,200);
        var preferences=new LinkedHashMap<String,Object>();preferences.put("guideSlots",Map.of("categoryId","955101","budgetMin",80,"budgetMax",120,"scenario","commute","onlyInStock",false));
        if(state.hasNonNull("revision"))preferences.put("expectedRevision",state.path("revision").asText());
        state=json("confirm-guide-preferences","PUT","/assistant/sessions/"+guest.id()+"/guide-state",null,guest.cookie(),preferences,200);
        var turn=call("guide-after-rebuild","POST","/assistant/chat/stream",null,guest.cookie(),Map.of("sessionId",guest.id(),"message","Recommend CreatedGuide headphones","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state.path("revision").asText())),200);
        assertThat(turn.body()).contains("event:done").doesNotContain("event:error");JsonNode plan=null;for(String block:turn.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))plan=JSON.readTree(line.substring(5)).path("guide");
        assertThat(plan).isNotNull();assertThat(plan.path("candidateCount").asInt()).isEqualTo(count);
        if(count==1){assertThat(plan.path("outcome").asText()).isEqualTo("CANDIDATES");var card=plan.path("products").get(0);assertThat(card.path("product").path("id").asText()).isEqualTo(product);assertThat(card.path("product").path("defaultSkuId").asText()).isEqualTo(sku);assertThat(card.path("product").path("cover").asText()).isEqualTo("/api/v1/files/"+file+"/content");}
    }
    void verifyOpenApi()throws Exception{
        var api=JSON.readTree(call("admin-openapi-contract","GET","/v3/api-docs/admin",null,null,null,200).body());String path="/api/v1"+BASE;
        for(String suffix:List.of("","/preview","/{jobId}","/{jobId}/cancel","/{jobId}/publish"))assertThat(api.path("paths").has(path+suffix)).isTrue();
        facts.put("openApiRebuildGetResponses",api.path("paths").path(path).path("get").path("responses"));
        assertThat(api.path("paths").path(path).path("get").path("responses").path("200").path("content").has("application/json")).isTrue();
        assertThat(responseData(api,path,"get").path("properties").has("nextCursor")).as("Resolved rebuild page schema: %s",responseData(api,path,"get")).isTrue();
        assertThat(responseData(api,path+"/preview","get").path("properties").has("activeGeneration")).isTrue();
        var view=responseData(api,path+"/{jobId}","get");assertThat(view.path("properties").has("targetGeneration")).isTrue();assertThat(view.path("properties").has("leaseToken")).isFalse();
        var media=responseData(api,"/api/v1/admin/files/product-media/failed","get");assertThat(media.path("properties").has("page")).isTrue();assertThat(media.path("properties").has("nextCursor")).isFalse();
        assertThat(api.path("paths").path(path).path("get").path("security").get(0).has("bearerAuth")).isTrue();
        for(String schema:List.of("ProductRebuildRequest","ProductRebuildPublicationRequest","ProductRebuildCancellationRequest"))assertThat(api.path("components").path("schemas").path(schema).path("additionalProperties").isBoolean()).isTrue();
        var request=api.path("components").path("schemas").path("ProductRebuildRequest");assertThat(request.path("additionalProperties").asBoolean()).isFalse();assertThat(request.path("properties").size()).isEqualTo(6);
        assertThat(api.path("paths").path(path).path("post").path("requestBody").path("content").path("application/json").path("schema").path("$ref").asText()).endsWith("/ProductRebuildRequest");assertThat(api.path("paths").path(path).path("post").path("responses").has("202")).isTrue();
    }
    JsonNode resolve(JsonNode api,JsonNode schema){return schema.has("$ref")?api.path("components").path("schemas").path(schema.path("$ref").asText().replaceAll(".*/","")):schema;}
    JsonNode responseData(JsonNode api,String path,String method){var content=api.path("paths").path(path).path(method).path("responses").path("200").path("content");var schema=content.path("application/json").path("schema");if(schema.isMissingNode()&&content.isObject()&&content.size()==1)schema=content.elements().next().path("schema");var envelope=resolve(api,schema);return resolve(api,envelope.path("properties").path("data"));}
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var out=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",out)).isTrue();return out.toByteArray();}
    JsonNode upload(String token,byte[] bytes)throws Exception{String boundary="RebuildWorkflowMultipart";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cover.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var response=http.send(HttpRequest.newBuilder(uri("/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());record("upload-real-cover",response,201);return data(response);}
    void verifyImage(String cover,byte[] bytes)throws Exception{var response=call("public-cover","GET",cover.substring("/api/v1".length()),null,null,null,307);URI signed=URI.create(response.headers().firstValue("Location").orElseThrow());assertThat(signed.getHost()).isEqualTo(MINIO.getHost());assertThat(signed.getPort()).isEqualTo(MINIO.getMappedPort(9000));var actual=http.send(HttpRequest.newBuilder(signed).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());assertThat(actual.statusCode()).isEqualTo(200);assertThat(actual.body()).isEqualTo(bytes);requests.add(Map.of("case","signed-cover-bytes","status",200,"scope","isolated storage GET; URL omitted"));}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+(path.startsWith("/v3/")?"":"/api/v1")+path);}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return exchange(name,method,path,token,cookie,body==null?null:JSON.writeValueAsString(body),status);}
    HttpResponse<String> raw(String name,String method,String path,String token,String body,int status)throws Exception{return exchange(name,method,path,token,null,body,status);}
    HttpResponse<String> exchange(String name,String method,String path,String token,String cookie,String body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);if(path.startsWith(BASE)&&status<300)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(path.startsWith(BASE))assertThat(response.body()).doesNotContain("leaseOwner","leaseToken","requestHash","namespace","jdbc:");return response;}
    void record(String name,HttpResponse<String> response,int expected){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","password_hash",PASSWORD);}
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            if(BLOCK_NEXT.compareAndSet(true,false)){var signal=entered;var gate=release;BLOCKED.incrementAndGet();signal.countDown();try{if(!gate.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic provider gate timed out");RELEASED.incrementAndGet();}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic provider gate interrupted",ex);}}
            int count=request.path("input").isArray()?request.path("input").size():1;var vectors=new ArrayList<Map<String,Object>>();for(int n=0;n<count;n++)vectors.add(Map.of("index",n,"embedding",List.of(1.0,0.0)));send(e,Map.of("data",vectors));}});
        server.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHATS.incrementAndGet();var messages=request.path("messages");var user=JSON.readTree(messages.get(1).path("content").asText());String content;
            if(messages.get(0).path("content").asText().endsWith("Approved template:\n"+SLOT_PROMPT)){
                if(user.size()!=1 || !MESSAGE.equals(user.path("message").asText()))MODEL_REQUESTS_VALID.set(false);
                var output=new LinkedHashMap<String,Object>();output.put("category",Map.of("value","实时耳机","quote","实时耳机"));output.put("budget",Map.of("min",80,"max",120,"quote","预算80到120元"));output.put("scenario",Map.of("value","通勤","quote","场景通勤"));output.put("specs",List.of());output.put("excludeBrands",List.of());content=JSON.writeValueAsString(output);
            }else{var topics=new ArrayList<String>();for(var topic:user.path("allowedTopics")){if(topics.size()==2)break;topics.add(topic.asText());}if(topics.isEmpty())MODEL_REQUESTS_VALID.set(false);content=JSON.writeValueAsString(Map.of("topics",topics));}
            send(e,Map.of("choices",List.of(Map.of("message",Map.of("role","assistant","content",content),"finish_reason","stop"))));}});server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    static void send(com.sun.net.httpserver.HttpExchange e,Object body)throws java.io.IOException{byte[] bytes=JSON.writeValueAsBytes(body);e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}
}
