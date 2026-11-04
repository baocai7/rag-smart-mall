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
        "smart-mall.search.product-cleanup.enabled=true","smart-mall.search.product-cleanup.initial-delay-ms=0","smart-mall.search.product-cleanup.scan-interval-ms=1000","smart-mall.search.product-cleanup.heartbeat-interval-ms=1000","smart-mall.search.product-cleanup.max-run-time=30s",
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
        "smart-mall.deployment.elasticsearch-index-prefix=repair-workflow-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding","smart-mall.embedding.api-key=synthetic-placeholder",
        "smart-mall.embedding.max-retries=0","smart-mall.embedding.request-timeout=20s",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=3s",
        "spring.elasticsearch.socket-timeout=5s","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class ProductRepairWorkflowHttpIT implements ProductRepairWorkflowHost {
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
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("repair_workflow_http_it").withUsername("test").withPassword("synthetic-test");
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
    boolean completed,cleanupCompleted;int repairRequestCount=-1;
    final Map<String,Object> cleanupFacts=new LinkedHashMap<>();
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ElasticsearchProductIndexInventory indexInventory;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ProductCleanupExecutor cleanupExecutor;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ElasticsearchProductIndexRemoval cleanupRemoval;
    ProductCleanupTaskHttpScenario deletion;
    ProductCleanupReconciliationHttpScenario reconciliation;
    ProductScopedRepairHttpScenario scopedRepair;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ProductRebuildExecutor rebuildExecutor;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ProductPublicationExecutor publicationExecutor;
    record Guest(String id,String cookie) { }
    @AfterAll static void close(){release.countDown();MODEL.stop(0);THREADS.shutdownNow();}

    static final String REPAIR="/admin/catalog/index-repairs",NS="repair-workflow-http-it_product_v";
    @Test @Timeout(360)
    void singleProductRepairCopiesOtherVectorsAndPublishesWithoutBusinessVersionChanges()throws Exception{
        bootstrap();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());productIndexes.switchReadAlias(null);
        String admin=login(0),operator=login(1),customer=login(2);List<String> products=new ArrayList<>();
        for(int n=0;n<3;n++){
            String product=json("create-live-"+n,"POST","/admin/products",operator,null,Map.of("productNo","REPAIR-HTTP-"+n,"categoryId",955101,"title","RepairProduct item "+n,"description","Synthetic repair input "+n,"servicePolicy","Synthetic policy"),201).path("id").asText();products.add(product);
            String file=upload(operator,png()).path("fileId").asText();json("cover-"+n,"POST","/admin/products/"+product+"/media",operator,null,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);
            json("sku-"+n,"POST","/admin/products/"+product+"/skus",operator,null,Map.of("skuCode","REPAIR-SKU-"+n,"specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201);
            json("review-"+n,"PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","PENDING_REVIEW","version",2),200);await("review-"+n,()->version(product)==3);
            json("publish-"+n,"PATCH","/admin/products/"+product+"/status",operator,null,Map.of("status","ON_SALE","version",3),200);await("indexed-"+n,()->version(product)==4);
        }
        String draft=json("create-tombstone","POST","/admin/products",operator,null,Map.of("productNo","REPAIR-DRAFT","categoryId",955101,"title","Synthetic repair draft"),201).path("id").asText();
        String target=products.get(0),last=products.get(2),previewPath=REPAIR+"/preview?productId="+target;
        call("anonymous-repair-preview","GET",previewPath,null,null,null,401);call("operator-cannot-repair","GET",previewPath,operator,null,null,403);call("customer-cannot-repair","GET",previewPath,customer,null,null,403);
        call("source-contract-unproven","GET",previewPath,admin,null,null,409);call("duplicate-product-query","GET",previewPath+"&productId="+target,admin,null,null,400);
        var fp=json("full-preview","GET",BASE+"/preview",admin,null,null,200);assertThat(fp.path("maximumCallReservation").asInt()).isEqualTo(3);
        var full=Map.of("requestId",UUID.randomUUID().toString(),"expectedActiveGeneration",1,"expectedContractFingerprint",fp.path("contractFingerprint").asText(),"maxProducts",4,"maxEmbeddingCalls",3,"confirmation","REBUILD");
        String initial=json("full-source","POST",BASE,admin,null,full,202).path("id").asText();await("full-ready",()->"READY".equals(status(initial)));publish(admin,initial);aliasIs(2);assertThat(EMBEDDINGS.get()).isEqualTo(6);
        var openApi=JSON.readTree(call("repair-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var schema=openApi.path("components").path("schemas").path("ProductIndexRepairRequest");assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").size()).isEqualTo(7);assertThat(openApi.path("paths").path("/api/v1"+REPAIR).path("post").path("responses").has("202")).isTrue();
        var preview=json("repair-preview-target-only","GET",previewPath,admin,null,null,200);assertThat(preview.path("maximumCallReservation").asInt()).isEqualTo(1);assertThat(preview.path("products").asInt()).isEqualTo(4);
        var command=repair(preview,target);String encoded=JSON.writeValueAsString(command);raw("duplicate-repair-json","POST",REPAIR,admin,encoded.replace("\"confirmation\":\"REPAIR\"","\"confirmation\":\"REPAIR\",\"confirmation\":\"REPAIR\""),400);
        var bad=new LinkedHashMap<>(command);bad.put("maxEmbeddingCalls",5);call("repair-cannot-pay-for-full","POST",REPAIR,admin,null,bad,400);call("operator-post-repair","POST",REPAIR,operator,null,command,403);
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
        try{call("repair-current-permission-revoked","POST",REPAIR,admin,null,command,403);}finally{jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
        var original=es.get(r->r.index(NS+2).id(target),Map.class);var corrupt=new LinkedHashMap<String,Object>(original.source());corrupt.put("embedding",List.of(0.0,1.0));overwrite(2,target,original.version(),corrupt);
        int before=EMBEDDINGS.get();String repaired=json("request-single-repair","POST",REPAIR,admin,null,command,202).path("id").asText();await("repair-ready",()->"READY".equals(status(repaired)));aliasIs(2);
        var ready=json("repair-detail","GET",BASE+"/"+repaired,admin,null,null,200);assertThat(ready.path("operation").asText()).isEqualTo("PRODUCT_REPAIR");assertThat(ready.path("repairProductId").asText()).isEqualTo(target);assertThat(ready.path("reservedEmbeddingCalls").asInt()).isEqualTo(1);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT repair_source_job_id FROM ops_product_index_rebuild WHERE id=?",String.class,repaired)).isEqualTo(initial);
        assertThat(json("repair-idempotent","POST",REPAIR,admin,null,command,202).path("id").asText()).isEqualTo(repaired);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        var changed=new LinkedHashMap<>(command);changed.put("productId",last);call("repair-idempotency-scope-conflict","POST",REPAIR,admin,null,changed,409);
        for(String product:products){var doc=es.get(r->r.index(NS+3).id(product),Map.class);assertThat(doc.version()).isEqualTo(5);assertThat(((Number)doc.source().get("version")).longValue()).isEqualTo(4);assertThat(doc.source().get("embedding")).isEqualTo(List.of(1.0,0.0));assertThat(jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,product)).isEqualTo(4);}
        assertThat(es.get(r->r.index(NS+2).id(target),Map.class).source().get("embedding")).isEqualTo(List.of(0.0,1.0));
        var inFlight=json("cleanup-building-protection","GET",CLEANUP,admin,null,null,200);JsonNode building=null;for(var item:inFlight.path("items"))if(item.path("generation").asInt()==3)building=item;assertThat(building).isNotNull();assertThat(building.path("eligible").asBoolean()).isFalse();assertThat(building.path("protections").toString()).contains("BUILDING_GENERATION","TASK_NOT_TERMINAL");publish(admin,repaired);aliasIs(3);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        assertThat(json("search-all-copied-products","GET","/search/products?q=RepairProduct&mode=bm25",null,null,null,200).path("items").size()).isEqualTo(3);
        // A corrupt non-target cannot trigger paid fallback. Target sorts last, so no target call occurs first.
        var source=es.get(r->r.index(NS+3).id(target),Map.class);var wrong=new LinkedHashMap<String,Object>(source.source());wrong.put("title","Synthetic stale source input");overwrite(3,target,source.version(),wrong);
        var nextPreview=json("repair-last-preview","GET",REPAIR+"/preview?productId="+last,admin,null,null,200);var badCopy=repair(nextPreview,last);before=EMBEDDINGS.get();String failed=json("repair-non-target-corrupt","POST",REPAIR,admin,null,badCopy,202).path("id").asText();await("copy-fails-closed",()->"FAILED".equals(status(failed)));
        var failure=json("safe-repair-failure","GET",BASE+"/"+failed,admin,null,null,200);assertThat(failure.path("errorCode").asText()).isEqualTo("REPAIR_SOURCE_NOT_CURRENT");assertThat(failure.path("reservedEmbeddingCalls").asInt()).isZero();assertThat(EMBEDDINGS.get()).isEqualTo(before);aliasIs(3);
        overwrite(3,target,source.version(),source.source());
        assertThatThrownBy(()->jdbc.update("UPDATE ops_product_index_rebuild SET repair_product_id=NULL WHERE id=?",failed)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThatThrownBy(()->jdbc.update("UPDATE ops_product_index_rebuild SET repair_source_job_id=id WHERE id=?",failed)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        String cancelled=json("repair-to-cancel","POST",REPAIR,admin,null,repair(nextPreview,last),202).path("id").asText();await("cancel-ready",()->"READY".equals(status(cancelled)));json("cancel-repair","POST",BASE+"/"+cancelled+"/cancel",admin,null,Map.of("confirmed",true),200);aliasIs(3);assertThat(EMBEDDINGS.get()-before).isEqualTo(1);
        var tombPreview=json("tombstone-repair-preview","GET",REPAIR+"/preview?productId="+draft,admin,null,null,200);assertThat(tombPreview.path("maximumCallReservation").asInt()).isZero();before=EMBEDDINGS.get();String tomb=json("repair-tombstone","POST",REPAIR,admin,null,repair(tombPreview,draft),202).path("id").asText();await("tombstone-repair-ready",()->"READY".equals(status(tomb)));publish(admin,tomb);aliasIs(6);assertThat(EMBEDDINGS.get()).isEqualTo(before);
        assertThat(es.get(r->r.index(NS+6).id(draft),Map.class).source().get("status")).isEqualTo("OFF_SALE");assertThat(es.count(r->r.index(NS+6)).count()).isEqualTo(4);assertThat(es.indices().exists(r->r.index(NS+2)).value()).isTrue();
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(EMBEDDINGS.get());assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REPAIR_REQUESTED'",Integer.class)).isEqualTo(4);
        facts.putAll(Map.of("apiCreatedProducts",4,"liveProducts",3,"fullRebuildEmbeddingCalls",3,"singleRepairEmbeddingCalls",1,"copyFailureEmbeddingCalls",0,"tombstoneRepairEmbeddingCalls",0,"unchangedBusinessVersion",4,"activeGeneration",6,"manualWorkerCalls",0,"oldIndexRetained",true));facts.put("v19ScopeChecksVerified",true);facts.put("currentRoleGateVerified",true);repairRequestCount=(int)requests.stream().filter(r->!r.get("case").toString().startsWith("cleanup-")&&!r.get("case").toString().startsWith("deletion-")&&!r.get("case").toString().startsWith("reconciliation-")&&!r.get("case").toString().startsWith("scoped-repair-")).count();cleanupPreview(admin,operator,customer);deletion=new ProductCleanupTaskHttpScenario(this);deletion.run(admin,operator,customer);reconciliation=new ProductCleanupReconciliationHttpScenario(this);reconciliation.run(admin,operator,customer);facts.put("observedEmbeddingHttpCalls",EMBEDDINGS.get());facts.put("observedChatHttpCalls",CHATS.get());scopedRepair=new ProductScopedRepairHttpScenario(this);scopedRepair.run(admin,operator,customer,target,last,draft);completed=true;
    }
    static final String CLEANUP="/admin/catalog/index-cleanup-candidates";
    void cleanupPreview(String admin,String operator,String customer)throws Exception{
        var remote=new AtomicInteger();var drift=new AtomicBoolean();
        org.mockito.Mockito.doAnswer(i->{assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();remote.incrementAndGet();return i.callRealMethod();}).when(indexInventory).inspect(org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.doAnswer(i->{assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();remote.incrementAndGet();Object result=i.callRealMethod();if(drift.compareAndSet(true,false))jdbc.update("UPDATE ops_product_index_state SET revision=revision+1 WHERE namespace='repair-workflow-http-it'");return result;}).when(indexInventory).readGeneration(org.mockito.ArgumentMatchers.any());
        call("cleanup-anonymous","GET",CLEANUP,null,null,null,401);call("cleanup-operator-with-maintenance","GET",CLEANUP,operator,null,null,403);call("cleanup-customer","GET",CLEANUP,customer,null,null,403);
        call("cleanup-query-namespace-rejected","GET",CLEANUP+"?namespace=other",admin,null,null,400);call("cleanup-query-duplicate","GET",CLEANUP+"?limit=1&limit=2",admin,null,null,400);call("cleanup-query-limit","GET",CLEANUP+"?limit=21",admin,null,null,400);
        var fresh=json("cleanup-retention-protected","GET",CLEANUP,admin,null,null,200);assertThat(fresh.path("items").size()).isEqualTo(5);for(var item:fresh.path("items"))assertThat(item.path("eligible").asBoolean()).isFalse();
        // Explicit historical-time, absent-index and foreign-namespace fixtures. No production/history rows are deleted.
        jdbc.update("UPDATE ops_product_index_rebuild SET created_at=created_at-INTERVAL 8 DAY,started_at=started_at-INTERVAL 8 DAY,finished_at=finished_at-INTERVAL 8 DAY WHERE namespace='repair-workflow-http-it'");
        long absent=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,finished_at) VALUES (?,'PR-CLEANUP-ABSENT','repair-workflow-http-it',955001,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('cd',32)),6,7,2,4,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)",absent,UUID.randomUUID().toString());
        jdbc.update("UPDATE ops_product_index_state SET last_allocated_generation=7,revision=revision+1 WHERE namespace='repair-workflow-http-it'");
        long foreign=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,finished_at) VALUES (?,'PR-CLEANUP-FOREIGN','foreign-cleanup-fixture',955001,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('ef',32)),1,2,2,4,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)",foreign,UUID.randomUUID().toString());
        es.indices().updateAliases(r->r.actions(a->a.add(v->v.index(NS+5).alias("synthetic-retention-hold").isWriteIndex(false))));
        var page=json("cleanup-old-terminal-candidates","GET",CLEANUP,admin,null,null,200);assertThat(page.path("items").size()).isEqualTo(6);assertThat(page.path("rollbackGeneration").asInt()).isEqualTo(3);var byGen=new HashMap<Integer,JsonNode>();for(var item:page.path("items"))byGen.put(item.path("generation").asInt(),item);
        assertThat(byGen.get(2).path("eligible").asBoolean()).isTrue();assertThat(byGen.get(4).path("eligible").asBoolean()).isTrue();assertThat(byGen.get(2).path("candidateFingerprint").asText()).matches("[0-9a-f]{64}");assertThat(byGen.get(3).path("protections").toString()).contains("ROLLBACK_GENERATION");assertThat(byGen.get(5).path("protections").toString()).contains("INDEX_HAS_ALIASES");assertThat(byGen.get(6).path("protections").toString()).contains("ACTIVE_GENERATION");assertThat(byGen.get(7).path("indexPresent").asBoolean()).isFalse();assertThat(byGen.get(7).path("eligible").asBoolean()).isFalse();
        var one=json("cleanup-page-one","GET",CLEANUP+"?limit=2",admin,null,null,200);var two=json("cleanup-page-two","GET",CLEANUP+"?limit=2&cursor="+one.path("nextCursor").asText(),admin,null,null,200);assertThat(one.path("items").get(1).path("jobId").asLong()).isGreaterThan(two.path("items").get(0).path("jobId").asLong());
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
        try{call("cleanup-current-permission-revoked","GET",CLEANUP,admin,null,null,403);}finally{jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
        drift.set(true);call("cleanup-route-changed-during-es-read","GET",CLEANUP,admin,null,null,409);json("cleanup-route-refreshed","GET",CLEANUP,admin,null,null,200);
        es.indices().updateAliases(r->r.actions(a->a.add(v->v.index(NS+6).alias("repair-workflow-http-it_product_read").isWriteIndex(false).filter(q->q.matchAll(m->m)))));
        try{call("cleanup-invalid-read-alias","GET",CLEANUP,admin,null,null,503);}finally{es.indices().updateAliases(r->r.actions(a->a.add(v->v.index(NS+6).alias("repair-workflow-http-it_product_read").isWriteIndex(false).filter(q->q.term(t->t.field("status").value("ON_SALE"))))));}
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()){call("cleanup-database-unavailable","GET",CLEANUP,admin,null,null,503);}
        json("cleanup-recovered","GET",CLEANUP,admin,null,null,200);
        call("cleanup-post-is-not-authorized","POST",CLEANUP,admin,null,Map.of("confirmation","DELETE"),403);
        var api=JSON.readTree(call("cleanup-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var operation=api.path("paths").path("/api/v1"+CLEANUP);assertThat(operation.has("get")).isTrue();assertThat(operation.has("post")).isFalse();assertThat(operation.path("get").path("security").get(0).has("bearerAuth")).isTrue();assertThat(api.path("components").path("schemas").path("ProductIndexCleanupCandidate").path("properties").has("protections")).isTrue();
        for(int generation:List.of(1,2,3,4,5,6))assertThat(es.indices().exists(r->r.index(NS+generation)).value()).isTrue();assertThat(es.indices().exists(r->r.index(NS+7)).value()).isFalse();aliasIs(6);assertThat(EMBEDDINGS.get()).isEqualTo(8);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace='repair-workflow-http-it'",Integer.class)).isEqualTo(6);
        cleanupFacts.putAll(Map.of("knownTaskTargets",6,"eligibleGenerations",List.of(2,4),"rollbackProtectedGeneration",3,"aliasedProtectedGeneration",5,"activeProtectedGeneration",6,"absentGeneration",7,"actualIndexDeletes",0,"extraModelCalls",0,"remoteReadChecksOutsideSqlTransaction",remote.get(),"retentionDays",7));cleanupFacts.put("explicitFixtures",List.of("eight-day synthetic history aging","absent target7 and foreign namespace history","non-read alias on generation5","SQL revision drift during remote read","malformed read alias filter restored","SQL permission revoke/restore and connection pool exhaustion"));cleanupCompleted=true;
    }
    Map<String,Object> repair(JsonNode preview,String product){return Map.of("requestId",UUID.randomUUID().toString(),"productId",product,"expectedActiveGeneration",preview.path("activeGeneration").asInt(),"expectedContractFingerprint",preview.path("contractFingerprint").asText(),"maxProducts",4,"maxEmbeddingCalls",1,"confirmation","REPAIR");}
    void publish(String admin,String id)throws Exception{var detail=json("publish-detail-"+id,"GET",BASE+"/"+id,admin,null,null,200);json("publish-"+id,"POST",BASE+"/"+id+"/publish",admin,null,publication(detail),202);await("published-"+id,()->"PUBLISHED".equals(status(id)));}
    public void overwrite(int generation,String id,long version,Map<String,Object> payload)throws Exception{es.index(r->r.index(NS+generation).id(id).version(version).versionType(co.elastic.clients.elasticsearch._types.VersionType.ExternalGte).refresh(co.elastic.clients.elasticsearch._types.Refresh.WaitFor).document(payload));}
    @AfterEach void saveEvidence()throws Exception{
        facts.putIfAbsent("observedEmbeddingHttpCalls",EMBEDDINGS.get());facts.putIfAbsent("observedChatHttpCalls",CHATS.get());
        Path output=Path.of("target/gates/product-repair-workflow-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests.stream().filter(r->!r.get("case").toString().startsWith("cleanup-")&&!r.get("case").toString().startsWith("deletion-")&&!r.get("case").toString().startsWith("reconciliation-")&&!r.get("case").toString().startsWith("scoped-repair-")).toList(),"facts",facts,"scope","Actual login/JWT and strict single-product repair HTTP; three API-created live products, automatic copy/rebuild/publication, target-only model requests and controlled ES corruption","limitations","Single JVM, synthetic identities/category/prompts and initial alias deployment fixtures; local synthetic models, 1s scan/heartbeat; SQL grant revocation and direct ES same-version corruption fixtures; not formal provider/UI/capacity or process failover"));
        Path cleanupOutput=Path.of("target/gates/product-index-cleanup-http.json");
        JSON.writerWithDefaultPrettyPrinter().writeValue(cleanupOutput.toFile(),Map.of("completed",completed&&cleanupCompleted,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("cleanup-")).toList(),"facts",cleanupFacts,"baselineRepairHttpObservations",repairRequestCount,"scope","Actual administrator cleanup preview HTTP over real generation history/ES metadata; no delete implementation or execution","limitations","Synthetic history aging/absent-target/foreign-namespace fixtures and intentional SQL/alias faults; prior real repair chain separate; not cleanup deletion, formal UI/retention approval/capacity or multi-instance"));
        Path deletionOutput=Path.of("target/gates/product-index-deletion-http.json");
        JSON.writerWithDefaultPrettyPrinter().writeValue(deletionOutput.toFile(),Map.of("completed",completed&&deletion!=null&&deletion.completed,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("deletion-")).toList(),"facts",deletion==null?Map.of():deletion.facts,"baselineRepairHttpObservations",repairRequestCount,"scope","Actual login/JWT cleanup confirmation, automatically scheduled deletion/reauthorization/cancellation over exact synthetic generations2/4","limitations","Initial alias/reference identities and prior history/role/alias faults are explicit fixtures. Worker/port spy barriers control races; no manual worker calls. Not production deletion, independent quality, capacity or multi-instance."));
        saveScopedRepairEvidence();
        Path reconciliationOutput=Path.of("target/gates/product-index-reconciliation-http.json");
        JSON.writerWithDefaultPrettyPrinter().writeValue(reconciliationOutput.toFile(),Map.of("completed",completed&&reconciliation!=null&&reconciliation.completed,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("reconciliation-")).toList(),"facts",reconciliation==null?Map.of():reconciliation.facts,"scope","Actual JWT metadata-only original UUID reconciliation, concurrent repeat and audit rollback; no additional removal calls","limitations","Three synthetic REVIEW_REQUIRED intents for missing7/replaced8/present5 are explicit legacy-state fixtures. Earlier deletion32/preview19/repair53 phases remain separate; not proof of real historical existence for synthetic old UUIDs."));
    }
    void saveScopedRepairEvidence()throws Exception{
        Path output=Path.of("target/gates/product-scoped-repair-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed&&scopedRepair!=null&&scopedRepair.completed,"requests",requests.stream().filter(r->r.get("case").toString().startsWith("scoped-repair-")).toList(),"facts",scopedRepair==null?Map.of():scopedRepair.facts,"scope","Actual JWT product-scoped operator repair admission, build, explicit bounded publication, revocation and reauthorization; prior administrator/cleanup phases separate","limitations","Synthetic catalog/models/SQL audit trigger and automatic scheduler executor barriers, 1s test timings. Not arbitrary OS crash, capacity, formal quality or multi-instance acceptance."));
    }


    public long operatorUserId(){return 955002L;}
    public long adminUserId(){return 955001L;}
    public String deploymentNamespace(){return "repair-workflow-http-it";}
    public void revokeMaintenance(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");}
    public void restoreMaintenance(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
    public ObjectMapper mapper(){return JSON;}
    public AtomicInteger embeddings(){return EMBEDDINGS;}
    public String ns(){return NS;}
    public String basePath(){return BASE;}
    public String cleanupPath(){return CLEANUP;}
    public JdbcTemplate jdbc(){return jdbc;}
    public ElasticsearchClient es(){return es;}
    public ModelCallBudgetStatusPort budget(){return budget;}
    public org.springframework.context.ApplicationContext context(){return context;}
    public ProductSearchIndexProvisioner productIndexes(){return productIndexes;}
    public ElasticsearchProductIndexInventory indexInventory(){return indexInventory;}
    public ProductCleanupExecutor cleanupExecutor(){return cleanupExecutor;}
    public ElasticsearchProductIndexRemoval cleanupRemoval(){return cleanupRemoval;}
    public ProductRebuildExecutor rebuildExecutor(){return rebuildExecutor;}
    public ProductPublicationExecutor publicationExecutor(){return publicationExecutor;}

    void bootstrap(){
        for(int n=0;n<3;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic rebuild workflow','ACTIVE')",955001+n,"rebuild_http_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",955001+n,n==0?"PLATFORM_ADMIN":n==1?"PRODUCT_OPERATOR":"CUSTOMER");}
        // A signed maintenance grant alone must not replace the current DB platform role.
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PRODUCT_OPERATOR'");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (955101,'REBUILD-HTTP-C','Synthetic rebuild headphones')");
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (955201,'GUIDE_FOLLOW_UP','Synthetic guide','Synthetic rebuild workflow',955001)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (955202,955201,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',955001)",QUESTION_PROMPT,QUESTION_PROMPT);
    }
    String login(int n)throws Exception{return json("login-"+n,"POST","/auth/login",null,null,Map.of("account","rebuild_http_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    public Map<String,Object> publication(JsonNode job){return Map.of("sourceGeneration",job.path("sourceGeneration").asInt(),"targetGeneration",job.path("targetGeneration").asInt(),"contractFingerprint",job.path("contractFingerprint").asText(),"confirmation","PUBLISH");}
    public String status(String id){return jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,id);}
    int version(String product){return jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Integer.class,product);}
    public void aliasIs(int generation)throws Exception{assertThat(es.indices().getAlias(r->r.name("repair-workflow-http-it_product_read")).result().keySet()).containsExactly("repair-workflow-http-it_product_v"+generation);}
    public void await(String name,java.util.function.BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);while(System.nanoTime()<end){if(condition.getAsBoolean())return;Thread.sleep(200);}throw new AssertionError(name+" did not complete automatically");}
    byte[] png()throws Exception{var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);var out=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",out)).isTrue();return out.toByteArray();}
    JsonNode upload(String token,byte[] bytes)throws Exception{String boundary="RebuildWorkflowMultipart";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cover.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));var response=http.send(HttpRequest.newBuilder(uri("/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());record("upload-real-cover",response,201);return data(response);}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+(path.startsWith("/v3/")?"":"/api/v1")+path);}
    public JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    public JsonNode json(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return data(call(name,method,path,token,cookie,body,status));}
    public HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int status)throws Exception{return exchange(name,method,path,token,cookie,body==null?null:JSON.writeValueAsString(body),status);}
    public HttpResponse<String> raw(String name,String method,String path,String token,String body,int status)throws Exception{return exchange(name,method,path,token,null,body,status);}
    HttpResponse<String> exchange(String name,String method,String path,String token,String cookie,String body,int status)throws Exception{var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(!method.equals("GET"))request.header("Origin",ORIGIN);if(body!=null)request.header("Content-Type","application/json");var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());record(name,response,status);if((path.startsWith(BASE)||path.startsWith(REPAIR)||path.startsWith(CLEANUP)||path.startsWith(ProductCleanupTaskHttpScenario.BASE))&&status<300)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if((path.startsWith(BASE)||path.startsWith(REPAIR)||path.startsWith(CLEANUP)||path.startsWith(ProductCleanupTaskHttpScenario.BASE)))assertThat(response.body()).doesNotContain("leaseOwner","leaseToken","requestHash","namespace","jdbc:");return response;}
    void record(String name,HttpResponse<String> response,int expected){requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","password_hash",PASSWORD);}
    static HttpServer model(){try{var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(THREADS);
        server.createContext("/v1/embeddings",e->{try(e){var request=JSON.readTree(e.getRequestBody());EMBEDDINGS.incrementAndGet();
            assertThat(request.path("model").asText()).isEqualTo("synthetic-embedding");assertThat(request.path("dimensions").asInt()).isEqualTo(2);
            int count=request.path("input").size();var vectors=new ArrayList<Map<String,Object>>();for(int n=0;n<count;n++)vectors.add(Map.of("index",n,"embedding",List.of(1.0,0.0)));
            byte[] bytes=JSON.writeValueAsBytes(Map.of("data",vectors));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}});server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
