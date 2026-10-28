package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.catalog.infrastructure.*;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.embedding.infrastructure.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.file.*;
import java.sql.Connection;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Internal production services/scheduler with real DB/ES and model HTTP; not operator HTTP/JWT or alias publication. */
@Testcontainers
class ProductRebuildExecutionIT {
    static final ObjectMapper JSON=new ObjectMapper();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("product_rebuild_execution_it").withUsername("test").withPassword("synthetic-test").withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    static JdbcTemplate jdbc;static DataSourceTransactionManager manager;static RestClientTransport transport;static ElasticsearchClient es;static HttpServer provider;
    static ExecutorService PROVIDER_THREADS;static final AtomicInteger REQUESTS=new AtomicInteger(),BUDGET_ATTEMPTS=new AtomicInteger();static final AtomicReference<String> MODE=new AtomicReference<>("SUCCESS");static volatile CountDownLatch entered,release;
    static final List<Map<String,Object>> evidence=new ArrayList<>();
    String namespace;final AtomicLong actor=new AtomicLong(950001);ProductRebuildService service;ProductRebuildLeaseService leases;ProductRebuildScheduler scheduler;ProductRebuildExecutor executor;ProductSearchIndexProvisioner indexes;CatalogProductIndexQueryService catalog;ProductIndexingService indexing;ProductRebuildRepository repository;EmbeddingContractDescriptor descriptor;ProductRebuildProperties properties;ScheduledExecutorService heartbeat;final List<ExecutorService> threads=new ArrayList<>();ProductRebuildCommand command;

    @BeforeAll static void setup()throws Exception{
        PROVIDER_THREADS=Executors.newCachedThreadPool();evidence.clear();
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        try(Connection c=ds.getConnection()){ScriptUtils.executeSqlScript(c,new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));}
        jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950001,'rebuild_admin','synthetic-unused','Synthetic admin','ACTIVE'),(950002,'rebuild_operator','synthetic-unused','Synthetic operator','ACTIVE')");jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950002,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        transport=new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(),ES.getMappedPort(9200))).build(),new JacksonJsonpMapper());es=new ElasticsearchClient(transport);
        provider=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);provider.setExecutor(PROVIDER_THREADS);provider.createContext("/v1/embeddings",exchange->{try(exchange){var input=JSON.readTree(exchange.getRequestBody());assertThat(input.path("model").asText()).isEqualTo("synthetic-rebuild");assertThat(input.path("dimensions").asInt()).isEqualTo(2);int n=REQUESTS.incrementAndGet();if("BLOCK".equals(MODE.get())){entered.countDown();try{if(!release.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic provider barrier timed out");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic provider interrupted");}}
            boolean fail="DOWN".equals(MODE.get())||("FLAKY".equals(MODE.get())&&n<3);byte[] body=JSON.writeValueAsBytes(fail?Map.of("error",Map.of("message","SYNTHETIC_UPSTREAM_DO_NOT_PERSIST")):Map.of("data",List.of(Map.of("index",0,"embedding",List.of(1.0,0.0)))));exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(fail?503:200,body.length);exchange.getResponseBody().write(body);}});provider.start();
    }
    @BeforeEach void fixture()throws Exception{
        REQUESTS.set(0);BUDGET_ATTEMPTS.set(0);MODE.set("SUCCESS");entered=new CountDownLatch(1);release=new CountDownLatch(1);actor.set(950001);
        jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id IN (950001,950002)");jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PLATFORM_ADMIN'");jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");
        jdbc.update("UPDATE mall_product SET status='OFF_SALE',version=2,search_version=0");jdbc.update("UPDATE mall_product SET status='ON_SALE' WHERE id=88010001");
        namespace="rebuild-exec-"+UUID.randomUUID().toString().substring(0,8);var indexProps=new ProductSearchIndexProperties(1,2,"ik_smart");indexes=new ProductSearchIndexProvisioner(new org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate(es),new DeploymentResourceProperties("test","test","test",namespace),indexProps);indexes.switchReadAlias(null);
        catalog=transactional(new CatalogProductIndexQueryService(new JdbcProductAdministrationRepository(jdbc,JSON),new JdbcCategoryRepository(jdbc),new JdbcBrandRepository(jdbc),new JdbcProductIndexAttributeRepository(jdbc),new JdbcProductProjectionStateRepository(jdbc)));
        // Explicit old-active fixture; target generation and item manifest are produced by the real executor.
        var old=catalog.snapshot(88010001).orElseThrow();new ElasticsearchProductIndexStore(es).upsert(indexes.configuredContract(),new ProductIndexAssembler(t->List.of(new EmbeddingVector(0,List.of(1.0,0.0)))).assemble(old.product().orElseThrow(),2));
        var modelProps=new EmbeddingProperties("http://127.0.0.1:"+provider.getAddress().getPort()+"/v1","synthetic-key","synthetic-rebuild",2,Duration.ofSeconds(3),10,2);descriptor=new EmbeddingContractDescriptor(modelProps);
        var model=new OpenAiCompatibleEmbeddingClient(modelProps,JSON,HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(),kind->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();BUDGET_ATTEMPTS.incrementAndGet();});
        var routing=transactional(new ProductIndexRoutingService(new JdbcProductIndexRoutingRepository(jdbc)));indexing=transactional(new ProductIndexingService(indexes,new ProductIndexAssembler(model),new ElasticsearchProductIndexStore(es),routing,new ElasticsearchProductIndexReuseReader(es)));repository=transactional(new JdbcProductRebuildRepository(jdbc));properties=new ProductRebuildProperties(true,1,1000,0,1000,Duration.ofSeconds(30));
        service=transactional(new ProductRebuildService(repository,catalog,routing,indexes,indexProps,descriptor,properties,()->Optional.of(new CurrentPrincipal(actor.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))),new TraceIdGenerator(),Clock.systemUTC()));leases=transactional(new ProductRebuildLeaseService(repository,Clock.systemUTC()));heartbeat=Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory());executor=transactional(new ProductRebuildExecutor(leases,catalog,indexing,indexes,indexProps,descriptor,properties,heartbeat,Clock.systemUTC()));scheduler=new ProductRebuildScheduler(leases,executor,indexes);
        var preview=service.preview();assertThat(preview.products()).isEqualTo(12);assertThat(preview.maximumCallReservation()).isEqualTo(3);command=new ProductRebuildCommand(UUID.randomUUID(),preview.activeGeneration(),preview.contractFingerprint(),12,3,"REBUILD");
    }
    @AfterEach void close(TestInfo info)throws Exception{release.countDown();for(var t:threads){t.shutdownNow();assertThat(t.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}heartbeat.shutdownNow();evidence.add(Map.of("case",info.getTestMethod().orElseThrow().getName(),"modelHttpRequests",REQUESTS.get(),"dailyBudgetAttempts",BUDGET_ATTEMPTS.get(),"jobs",jdbc.queryForList("SELECT status,processed_count,embedding_call_count FROM ops_product_index_rebuild WHERE namespace=? ORDER BY id",namespace),"applicationHttpRequests",0));}
    @AfterAll static void closeAll()throws Exception{Path p=Path.of("target/gates/product-rebuild-execution-db.json");Files.createDirectories(p.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("cases",evidence,"scope","Internal production admission/lease/scheduler/executor with actual MySQL/ES and local retrying model HTTP; catalog and principal fixtures explicit","limitations","Explicit poll invocation, direct synthetic catalog/ACL/lease fault fixtures; not operator HTTP/JWT, automatic scheduling, real model or alias publication"));if(provider!=null)provider.stop(0);PROVIDER_THREADS.shutdownNow();if(transport!=null)transport.close();}
    long request(){return Long.parseLong(service.request(command).id());}
    Map job(long id){return jdbc.queryForMap("SELECT status,error_code,processed_count,embedding_call_count,scan_after_id,lease_owner,lease_token FROM ops_product_index_rebuild WHERE id=?",id);}
    void finish(long id){for(int n=0;n<16;n++){String status=service.detail(id).status();if("READY".equals(status)||"FAILED".equals(status)||"CANCELLED".equals(status))return;scheduler.poll();}throw new AssertionError("Synthetic rebuild did not reach a bounded end state");}
    void activeUnchanged()throws Exception{assertThat(es.indices().getAlias(r->r.name(namespace+"_product_read")).result().keySet()).containsExactly(namespace+"_product_v1");assertThat(jdbc.queryForObject("SELECT active_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,namespace)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isZero();}
    void code(Runnable task,ErrorCode expected){assertThatThrownBy(task::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}

    @Test void fullCatalogReachesReadyWithTombstonesAndNoAliasChange()throws Exception{
        long id=request();var before=es.get(r->r.index(namespace+"_product_v1").id("88010001"),Map.class);finish(id);assertThat(job(id)).containsEntry("status","READY").containsEntry("processed_count",12L).containsEntry("embedding_call_count",3L).containsEntry("lease_owner",null).containsEntry("lease_token",null);assertThat(REQUESTS.get()).isEqualTo(1);assertThat(BUDGET_ATTEMPTS.get()).isEqualTo(1);assertThat(es.count(r->r.index(namespace+"_product_v2")).count()).isEqualTo(12);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isEqualTo(12);activeUnchanged();assertThat(es.get(r->r.index(namespace+"_product_v1").id("88010001"),Map.class).seqNo()).isEqualTo(before.seqNo());assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_REBUILD' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
    }
    @Test void adapterRetriesFitReservationAndRuntimeCatalogGrowthCannotOverspend()throws Exception{
        long id=request();jdbc.update("UPDATE mall_product SET status='ON_SALE',version=3 WHERE id=88010002");MODE.set("FLAKY");scheduler.poll();assertThat(job(id)).containsEntry("status","BUILDING").containsEntry("processed_count",1L).containsEntry("embedding_call_count",3L);assertThat(REQUESTS.get()).isEqualTo(3);scheduler.poll();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("error_code","EMBEDDING_LIMIT_REACHED").containsEntry("processed_count",1L).containsEntry("embedding_call_count",3L);assertThat(REQUESTS.get()).isEqualTo(3);activeUnchanged();assertThat(jdbc.queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,namespace)).isNull();
    }
    @Test void providerFailureKeepsBudgetAndIdempotentFailureButAllocatesFreshNextGeneration()throws Exception{
        long id=request();MODE.set("DOWN");scheduler.poll();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("embedding_call_count",3L).containsEntry("processed_count",0L);assertThat(REQUESTS.get()).isEqualTo(3);assertThat(service.request(command).id()).isEqualTo(Long.toString(id));assertThat(REQUESTS.get()).isEqualTo(3);activeUnchanged();var next=new ProductRebuildCommand(UUID.randomUUID(),1,command.expectedContractFingerprint(),12,3,"REBUILD");assertThat(service.request(next).targetGeneration()).isEqualTo(3);
    }
    @Test void currentDatabasePermissionOverridesForgedRoleClaimsAndRevocationStopsCost()throws Exception{
        actor.set(950002);code(()->service.request(command),ErrorCode.ACCESS_DENIED);actor.set(950001);long id=request();jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");code(()->service.detail(id),ErrorCode.ACCESS_DENIED);scheduler.poll();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("error_code","REQUESTOR_PERMISSION_REVOKED").containsEntry("embedding_call_count",0L);assertThat(REQUESTS.get()).isZero();activeUnchanged();
    }
    @Test void cancelDuringActualModelRequestFencesCheckpointAndDoesNotRefundReservation()throws Exception{
        long id=request();MODE.set("BLOCK");var t=Executors.newSingleThreadExecutor();threads.add(t);var future=t.submit(scheduler::poll);
        try{assertThat(entered.await(10,TimeUnit.SECONDS)).isTrue();assertThat(job(id)).containsEntry("embedding_call_count",3L);assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");}finally{release.countDown();}
        future.get(15,TimeUnit.SECONDS);assertThat(job(id)).containsEntry("status","CANCELLED").containsEntry("embedding_call_count",3L).containsEntry("processed_count",0L);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_CANCELLED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);activeUnchanged();
    }
    @Test void expiredOwnedRebuildFailsWithoutReembeddingAndOldClaimCannotCommit()throws Exception{
        long id=request();var claim=leases.claim(namespace,"lost-worker").orElseThrow();assertThat(leases.reserve(claim,88010001,3)).isTrue();jdbc.update("UPDATE ops_product_index_rebuild SET lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);assertThat(leases.claim(namespace,"replacement")).isEmpty();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("error_code","WORKER_LEASE_EXPIRED").containsEntry("embedding_call_count",3L);assertThat(leases.checkpoint(claim,88010001,2)).isFalse();assertThat(REQUESTS.get()).isZero();activeUnchanged();
    }
    @Test void admissionAuditFailureRollsBackJobBindingAndGeneration()throws Exception{
        jdbc.execute("CREATE TRIGGER reject_rebuild_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='PRODUCT_INDEX_REBUILD' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic audit rejection'; END IF; END");try{code(()->service.request(command),ErrorCode.DEPENDENCY_UNAVAILABLE);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,namespace)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_state WHERE namespace=?",Integer.class,namespace)).isZero();}finally{jdbc.execute("DROP TRIGGER reject_rebuild_audit");}assertThat(service.request(command).targetGeneration()).isEqualTo(2);assertThat(REQUESTS.get()).isZero();
    }
    @Test void insufficientLimitsAndChangedRequestDoNotCreateAnotherJob(){var tooSmall=new ProductRebuildCommand(command.requestId(),1,command.expectedContractFingerprint(),11,3,"REBUILD");code(()->service.request(tooSmall),ErrorCode.VALIDATION_FAILED);long id=request();code(()->service.request(new ProductRebuildCommand(command.requestId(),1,command.expectedContractFingerprint(),12,4,"REBUILD")),ErrorCode.STATE_CONFLICT);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,namespace)).isEqualTo(1);assertThat(service.request(command).id()).isEqualTo(Long.toString(id));}
    @Test void concurrentSameRequestCreatesOneJobAndOneAudit()throws Exception{
        var start=new CountDownLatch(1);var t=Executors.newFixedThreadPool(2);threads.add(t);Callable<String> create=()->{start.await();return service.request(command).id();};var a=t.submit(create);var b=t.submit(create);start.countDown();String id=a.get(10,TimeUnit.SECONDS);assertThat(b.get(10,TimeUnit.SECONDS)).isEqualTo(id);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,namespace)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_REBUILD' AND target_id=?",Integer.class,id)).isEqualTo(1);
    }
    @Test void itemCheckpointRejectionCannotAdvanceCursorOrLoseReservedCost()throws Exception{
        long id=request();jdbc.execute("CREATE TRIGGER reject_rebuild_item BEFORE INSERT ON ops_product_index_rebuild_item FOR EACH ROW BEGIN IF NEW.job_id="+id+" THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic checkpoint rejection'; END IF; END");try{scheduler.poll();}finally{jdbc.execute("DROP TRIGGER reject_rebuild_item");}assertThat(job(id)).containsEntry("status","FAILED").containsEntry("processed_count",0L).containsEntry("embedding_call_count",3L);assertThat(jdbc.queryForObject("SELECT scan_after_id FROM ops_product_index_rebuild WHERE id=?",Long.class,id)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isZero();activeUnchanged();
    }
    @SuppressWarnings("unchecked")static <T>T transactional(T target){var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));return (T)proxy.getProxy();}
}
