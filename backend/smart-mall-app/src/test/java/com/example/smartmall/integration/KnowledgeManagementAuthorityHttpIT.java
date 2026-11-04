package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeSourceRepository;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionRepository;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-management-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class KnowledgeManagementAuthorityHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/knowledge/sources";
    static final long SOURCE=994300,VERSION=994400,JOB=994500,PRODUCT=994200;
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_management_http_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired ModelCallBudgetStatusPort budget;
    @MockitoSpyBean JdbcKnowledgeIndexJobRepository jobs;
    @MockitoSpyBean JdbcKnowledgeSourceRepository sources;
    @MockitoSpyBean KnowledgeVersionDocumentService documents;
    @MockitoSpyBean JdbcKnowledgeVersionRepository versions;
    final java.util.concurrent.atomic.AtomicReference<String> readTarget=new java.util.concurrent.atomic.AtomicReference<>();
    Runnable afterRead=()->{};
    final HttpClient http=HttpClient.newHttpClient();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    boolean completed;

    long created;
    @Test void currentAuthorityAndAuditProtectSourcesVersionsAndPreview() throws Exception {
        seed();
        String admin=login("management_admin"),operator=login("management_operator"),faq=login("management_faq"),service=login("management_service"),customer=login("management_customer");
        call("anonymous-list","GET",BASE,null,null,401);call("faq-only-list","GET",BASE,faq,null,403);call("wrong-role-list","GET",BASE,customer,null,403);
        status("anonymous-source-status",SOURCE,"DISABLED",0,null,401);
        status("wrong-role-source-status",SOURCE,"DISABLED",0,customer,403);
        call("operator-list","GET",BASE,operator,null,200);
        call("explicit-customer-service-list","GET",BASE,service,null,200);
        var creation=call("customer-service-creates-source","POST",BASE,service,createBody("AUTH-SOURCE"),201);
        created=Long.parseLong(data(creation).path("id").asText());accepted(creation,"KNOWLEDGE_SOURCE_CREATED","CUSTOMER_SERVICE",0);
        assertThat(jdbc.queryForObject("SELECT created_by FROM ai_knowledge_source WHERE id=?",Long.class,created)).isEqualTo(994004L);
        call("operator-detail","GET",BASE+"/"+created,operator,null,200);
        call("service-version-list","GET","/admin/knowledge/versions?sourceId="+SOURCE,service,null,200);
        var preview=data(call("service-inline-preview","GET",previewPath(),service,null,200));
        assertThat(preview.path("items").get(0).path("content").asText()).contains("Reviewed fixture content");
        verifyReadFences(operator);
        var before=sourceState(created);revoke();
        try {
            call("warm-list-revoked","GET",BASE,operator,null,403);
            call("warm-detail-revoked","GET",BASE+"/"+created,operator,null,403);
            call("warm-version-list-revoked","GET","/admin/knowledge/versions?sourceId="+SOURCE,operator,null,403);
            call("warm-preview-revoked","GET",previewPath(),operator,null,403);
            call("warm-create-revoked","POST",BASE,operator,createBody("AUTH-DENIED"),403);
            binding("warm-binding-revoked",created,null,0,operator,403);
            metadata("warm-metadata-revoked",0,operator,403);
            status("warm-status-revoked",created,"DISABLED",0,operator,403);
        } finally {restore();}
        assertThat(sourceState(created)).isEqualTo(before);assertThat(sourceAudits()).isEqualTo(1);
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=994002");
        try {call("warm-disabled-user","GET",BASE,operator,null,403);}
        finally {jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=994002");}
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");
        try {call("warm-disabled-role","GET",BASE,operator,null,403);}
        finally {jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");}
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()) {
            assertThat(a.isValid(1)).isTrue();assertThat(b.isValid(1)).isTrue();
            call("sql-unavailable","GET",BASE,operator,null,503);
            for(String path:List.of(BASE+"/"+SOURCE,"/admin/knowledge/versions?sourceId="+SOURCE,"/admin/knowledge/jobs","/admin/knowledge/jobs/"+JOB))call("sql-unavailable-other-read","GET",path,operator,null,503);
        }
        call("sql-restored","GET",BASE,operator,null,200);
        for(String id:List.of("0","-1","9223372036854775808","18446744073709551615")) {
            call("invalid-product-filter-"+id,"GET",BASE+"?productId="+id,operator,null,400);
            call("invalid-source-detail-"+id,"GET",BASE+"/"+id,operator,null,400);
            call("invalid-version-source-"+id,"GET","/admin/knowledge/versions?sourceId="+id,operator,null,400);
            call("invalid-preview-id-"+id,"GET","/admin/knowledge/versions/"+id+"/chunks/preview",operator,null,400);
        }
        binding("invalid-write-source",0,null,0,operator,400);
        status("source-version-overflow",created,"DISABLED",Integer.MAX_VALUE,operator,400);
        call("missing-source","GET",BASE+"/999999999",operator,null,404);
        binding("missing-product",created,"999999999",0,operator,404);
        binding("received-version-blocks-rebind",SOURCE,Long.toString(PRODUCT),0,operator,422);
        call("received-version-blocks-metadata","PATCH",BASE+"/"+SOURCE,operator,metadataBody(0),422);
        verifySourceAuditFences(operator);
        var jobInitial=jobState();
        jdbc.execute("CREATE TRIGGER reject_source_management_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='AI_KNOWLEDGE_SOURCE' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic source audit rejection'; END IF; END");
        try {
            call("create-audit-failure","POST",BASE,operator,createBody("AUDIT-REJECTED"),503);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE source_code='AUDIT-REJECTED'",Integer.class)).isZero();
            metadata("metadata-audit-failure",0,operator,503);
            binding("binding-audit-failure",created,Long.toString(PRODUCT),0,operator,503);
            status("status-and-job-audit-failure",SOURCE,"DISABLED",0,operator,503);
            assertThat(sourceState(created)).isEqualTo(before);assertThat(jobState()).isEqualTo(jobInitial);assertThat(sourceAudits()).isEqualTo(1);
        } finally {jdbc.execute("DROP TRIGGER reject_source_management_audit");}
        accepted(metadata("metadata-after-audit-restored",0,operator,200),"KNOWLEDGE_SOURCE_METADATA_UPDATED","PRODUCT_OPERATOR",1);
        accepted(binding("bind-product",created,Long.toString(PRODUCT),1,operator,200),"KNOWLEDGE_SOURCE_PRODUCT_UPDATED","PRODUCT_OPERATOR",2);
        var current=sourceState(created);var once=new AtomicBoolean(true);
        doAnswer(inv -> {
            Object result=inv.callRealMethod();
            if(Boolean.TRUE.equals(result)&&once.compareAndSet(true,false)) {
                assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,created)).isEqualTo(3);
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            return result;
        }).when(sources).updateMetadata(anyLong(),anyString(),anyString(),any(),anyInt());
        try {
            metadata("committed-revoke-after-source-write",2,operator,403);
            assertThat(once.get()).isFalse();assertThat(sourceState(created)).isEqualTo(current);assertThat(sourceAudits()).isEqualTo(3);
        } finally {restore();doCallRealMethod().when(sources).updateMetadata(anyLong(),anyString(),anyString(),any(),anyInt());}
        accepted(metadata("administrator-recovers-metadata",2,admin,200),"KNOWLEDGE_SOURCE_METADATA_UPDATED","PLATFORM_ADMIN",3);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->status("concurrent-disable-a",created,"DISABLED",3,operator,200,409));
            var b=pool.submit(()->status("concurrent-disable-b",created,"DISABLED",3,operator,200,409));
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
            accepted(first.statusCode()==200?first:second,"KNOWLEDGE_SOURCE_STATUS_UPDATED","PRODUCT_OPERATOR",4);
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        accepted(status("service-reenables-source",created,"ENABLED",4,service,200),"KNOWLEDGE_SOURCE_STATUS_UPDATED","CUSTOMER_SERVICE",5);
        accepted(status("source-disable-terminates-active-job",SOURCE,"DISABLED",0,operator,200),"KNOWLEDGE_SOURCE_STATUS_UPDATED","PRODUCT_OPERATOR",1);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,JOB)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,VERSION)).isEqualTo("FAILED");
        assertThat(jdbc.queryForMap("SELECT lease_owner,lease_until,heartbeat_at,next_retry_at FROM ops_index_job WHERE id=?",JOB).values()).containsOnlyNulls();
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,JOB)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB)).isEqualTo(1);
        call("disabled-source-retry-denied","POST","/admin/knowledge/jobs/"+JOB+"/retry",operator,null,409);
        accepted(status("service-reenables-job-source",SOURCE,"ENABLED",1,service,200),"KNOWLEDGE_SOURCE_STATUS_UPDATED","CUSTOMER_SERVICE",2);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,JOB)).isEqualTo("FAILED");
        verifyRetryAuditFence(operator);
        var queued=data(call("explicit-retry-after-source-enabled","POST","/admin/knowledge/jobs/"+JOB+"/retry",operator,null,202));
        assertThat(queued.path("status").asText()).isEqualTo("RETRY_WAIT");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB)).isEqualTo(2);
        doAnswer(inv -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            Object result=inv.callRealMethod();CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);return result;
        }).when(documents).parseVersion(VERSION);
        try {
            var denied=call("preview-read-then-committed-revoke","GET",previewPath(),operator,null,403);
            assertThat(denied.body()).doesNotContain("Reviewed fixture content");
        } finally {restore();doCallRealMethod().when(documents).parseVersion(VERSION);}
        call("administrator-preview-after-permission-restored","GET",previewPath(),admin,null,200);
        String auditPath="/admin/platform/audit-logs?targetType=AI_KNOWLEDGE_SOURCE&limit=20";
        var auditRows=data(call("administrator-source-audit-query","GET",auditPath,admin,null,200));
        assertThat(auditRows.path("items").size()).isEqualTo(8);
        for(var row:auditRows.path("items")) {
            var after=JSON.readTree(row.path("after").asText());assertThat(after.path("titleSha256").asText()).matches("[0-9a-f]{64}");
            assertThat(row.path("after").asText()).doesNotContain("合成审计标题","合成审计说明","Updated metadata");
        }
        call("service-audit-read-denied","GET",auditPath,service,null,403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source",Integer.class)).isEqualTo(2);
        assertThat(sourceAudits()).isEqualTo(8);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role_permission rp ON rp.role_id=ur.role_id JOIN sys_permission permission ON permission.id=rp.permission_id WHERE ur.user_id=994004 AND permission.permission_code IN ('catalog:manage','index-job:manage')",Integer.class)).isZero();
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();verify(jobs,never()).claimBatch(anyString(),anyInt(),any(),any());
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        for(String table:List.of("ai_knowledge_chunk","ops_outbox_event","ops_product_index_rebuild","ops_product_index_cleanup"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).as(table).isZero();
        facts.putAll(Map.of("sourceAuditRows",8,"retryAuditRows",1,"createdSources",1,"sourceRowsIncludingFixture",2,
                "finalSourceVersion",5,"fixtureSourceVersion",2,"postWriteRevocationRolledBack",true,"postReadRevocationSuppressedPreview",true,
                "newEmbeddingBudgetAttempts",0,"newChatBudgetAttempts",0));
        facts.put("writtenAuditRevocationsRolledBack",5);
        facts.put("readAfterCommittedRevocationsWithheld",5);facts.put("missingTargetsAlsoRechecked",2);facts.put("independentReadCommittedInsideOuterRepeatableRead",5);
        facts.put("fixtureJobState","RETRY_WAIT");facts.put("fixtureJobRetryCount",2);facts.put("fixtureVersionState","FAILED");
        facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);facts.put("auditRejectedWriteKinds",List.of("create","metadata","product-binding","status-with-job-version-termination"));
        facts.put("fixtures",List.of("realJWT,FAQ-only andwrong-role denied;explicitknowledge-grantedCS allowedwithoutproductgrants",
                "syntheticRUNNINGjob/INDEXINGinlineversion;workersoff,source disable terminalizes then explicitretryqueues",
                "audittrigger removed;roles/grants/user faults restored;two localpoolconnections heldandreleased",
                "separate-threadcommitted revocation aftersourcewrite andafteractualinlineparse; parsingoutsideSQLtransaction",
                "audit snapshots storeSHA256title/description withstate/identity/version,notrawmetadata text"));
        completed=true;
    }
    @FunctionalInterface interface CheckedHttp {HttpResponse<String> run()throws Exception;}
    void verifySourceAuditFences(String operator)throws Exception {
        var actions=new LinkedHashMap<String,CheckedHttp>();
        actions.put("create",()->call("revoke-after-source-create-audit","POST",BASE,operator,createBody("AUDIT-REVOKED"),403));
        actions.put("metadata",()->metadata("revoke-after-source-metadata-audit",0,operator,403));
        actions.put("binding",()->binding("revoke-after-source-binding-audit",created,Long.toString(PRODUCT),0,operator,403));
        actions.put("disable-with-job",()->status("revoke-after-source-disable-audit",SOURCE,"DISABLED",0,operator,403));
        for(var entry:actions.entrySet()) {
            var before=sourceState(created);var sourceJob=jobState();int audits=sourceAudits();var once=new AtomicBoolean(true);
            doAnswer(inv->{inv.callRealMethod();
                assertThat(sourceAudits()).isEqualTo(audits+1);
                if(once.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
                return null;
            }).when(sources).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
            try {
                entry.getValue().run();assertThat(once.get()).as(entry.getKey()).isFalse();
                assertThat(sourceState(created)).isEqualTo(before);assertThat(jobState()).isEqualTo(sourceJob);assertThat(sourceAudits()).isEqualTo(audits);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE source_code='AUDIT-REVOKED'",Integer.class)).isZero();
            }finally{restore();doCallRealMethod().when(sources).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());}
        }
    }
    void verifyRetryAuditFence(String operator)throws Exception {
        var before=jobState();int audits=jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class);var once=new AtomicBoolean(true);
        doAnswer(inv->{inv.callRealMethod();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(audits+1);
            if(once.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);return null;
        }).when(jobs).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
        try {
            call("revoke-after-knowledge-retry-audit","POST","/admin/knowledge/jobs/"+JOB+"/retry",operator,null,403);assertThat(once.get()).isFalse();
            assertThat(jobState()).isEqualTo(before);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(audits);
        }finally{restore();doCallRealMethod().when(jobs).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());}
    }
    void readObserved(String name) {
        if(!readTarget.compareAndSet(name,null))return;
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()).isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);
        afterRead.run();
    }
    void installReadObservers() {
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("source-list");return result;}).when(sources).findPage(any());
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("source-detail");return result;}).when(sources).findById(anyLong());
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("version-list");return result;}).when(versions).findPage(any());
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("job-list");return result;}).when(jobs).findPage(any());
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("job-detail");return result;}).when(jobs).findDetail(anyLong());
    }
    void verifyReadFences(String operator)throws Exception {
        installReadObservers();
        var paths=new LinkedHashMap<String,String>();paths.put("source-list",BASE);paths.put("source-detail",BASE+"/"+SOURCE);
        paths.put("version-list","/admin/knowledge/versions?sourceId="+SOURCE);paths.put("job-list","/admin/knowledge/jobs");paths.put("job-detail","/admin/knowledge/jobs/"+JOB);
        for(var entry:paths.entrySet()) {
            call("read-fence-warm-"+entry.getKey(),"GET",entry.getValue(),operator,null,200);
            afterRead=()->{try{CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);}catch(Exception ex){throw new AssertionError(ex);}};
            readTarget.set(entry.getKey());
            try {
                var response=call("committed-revoke-after-real-query-"+entry.getKey(),"GET",entry.getValue(),operator,null,403);
                assertThat(readTarget.get()).isNull();assertThat(response.body()).doesNotContain("Fixture inline knowledge","Reviewed fixture content","KB-MANAGEMENT-FIXTURE");
            }finally{readTarget.set(null);restore();}
            call("read-fence-recovery-"+entry.getKey(),"GET",entry.getValue(),operator,null,200);
        }
        for(var name:List.of("source-detail","job-detail")) {
            String path=name.equals("source-detail")?BASE+"/999999999":"/admin/knowledge/jobs/999999999";
            readTarget.set(name);
            try {call("missing-target-committed-revoke-"+name,"GET",path,operator,null,403);assertThat(readTarget.get()).isNull();}
            finally {readTarget.set(null);restore();}
            call("missing-target-after-restore-"+name,"GET",path,operator,null,404);
        }
        // Direct service checks are separate from TCP observations. Decode the actual login JWT.
        var holder=org.springframework.security.core.context.SecurityContextHolder.getContext();var previous=holder.getAuthentication();
        holder.setAuthentication(new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(context.getBean(org.springframework.security.oauth2.jwt.JwtDecoder.class).decode(operator),List.of()));
        try {
            var outer=new org.springframework.transaction.support.TransactionTemplate(context.getBean(org.springframework.transaction.PlatformTransactionManager.class));
            outer.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);outer.setReadOnly(true);outer.setTimeout(15);
            for(String name:paths.keySet())outer.executeWithoutResult(status->{
                assertThat(currentGrantCount()).isPositive();
                afterRead=()->{try{CompletableFuture.runAsync(this::revokeDirect).get(5,TimeUnit.SECONDS);}catch(Exception ex){throw new AssertionError(ex);}};
                readTarget.set(name);
                try {
                    assertThatThrownBy(()->invokeRead(name)).isInstanceOf(com.example.smartmall.shared.error.ApiException.class).satisfies(ex->assertThat(((com.example.smartmall.shared.error.ApiException)ex).errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED));
                    assertThat(readTarget.get()).isNull();assertThat(currentGrantCount()).isPositive();
                }finally{readTarget.set(null);restoreDirect();}
            });
        }finally{holder.setAuthentication(previous);afterRead=()->{};readTarget.set(null);}
    }
    int currentGrantCount(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'",Integer.class);}
    void invokeRead(String name) {
        switch(name) {
            case "source-list" -> context.getBean(KnowledgeSourceQueryService.class).list(null,null,null,null);
            case "source-detail" -> context.getBean(KnowledgeSourceQueryService.class).detail(Long.toString(SOURCE));
            case "version-list" -> context.getBean(KnowledgeVersionQueryService.class).list(Long.toString(SOURCE),null,null,null);
            case "job-list" -> context.getBean(KnowledgeIndexJobQueryService.class).list(null,null,null,null,null);
            case "job-detail" -> context.getBean(KnowledgeIndexJobQueryService.class).detail(Long.toString(JOB));
            default -> throw new IllegalArgumentException();
        }
    }
    void revokeDirect(){direct("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    void restoreDirect(){direct("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    void direct(String sql){try(var connection=java.sql.DriverManager.getConnection(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());var statement=connection.createStatement()){statement.executeUpdate(sql);}catch(java.sql.SQLException ex){throw new AssertionError("Synthetic fixture connection failed",ex);}}
    Object createBody(String code){return Map.of("sourceCode",code,"sourceType","faq","title"," 合成审计标题 ","description"," 合成审计说明 ");}
    Object metadataBody(int version){var body=new LinkedHashMap<String,Object>();body.put("sourceType","MANUAL");body.put("title","Updated metadata");body.put("description",null);body.put("version",version);return body;}
    String previewPath(){return "/admin/knowledge/versions/"+VERSION+"/chunks/preview";}
    HttpResponse<String> metadata(String name,int version,String token,int... expected)throws Exception{return call(name,"PATCH",BASE+"/"+created,token,metadataBody(version),expected);}
    HttpResponse<String> binding(String name,long id,String product,int version,String token,int... expected)throws Exception{var body=new LinkedHashMap<String,Object>();body.put("productId",product);body.put("version",version);return call(name,"PUT",BASE+"/"+id+"/product",token,body,expected);}
    HttpResponse<String> status(String name,long id,String status,int version,String token,int... expected)throws Exception{return call(name,"PATCH",BASE+"/"+id+"/status",token,Map.of("status",status,"version",version),expected);}
    void accepted(HttpResponse<String> response,String action,String role,int version)throws Exception {
        var root=JSON.readTree(response.body());var result=root.path("data");assertThat(result.path("version").asInt()).isEqualTo(version);
        var audit=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_EXTRACT(after_json,'$.version') AS source_version,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.titleSha256')) AS title_hash FROM sys_audit_log WHERE action_code=? AND target_id=? ORDER BY id DESC LIMIT 1",action,result.path("id").asText());
        assertThat(audit.get("actor_role_code")).isEqualTo(role);assertThat(audit.get("trace_id")).isEqualTo(root.path("traceId").asText());assertThat(audit.get("source_version").toString()).isEqualTo(Integer.toString(version));
        var titleHash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(result.path("title").asText().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(audit.get("title_hash")).isEqualTo(titleHash);
    }
    List<Map<String,Object>> sourceState(long id){return jdbc.queryForList("SELECT source_code,product_id,source_type,title,description,status,version,updated_at FROM ai_knowledge_source WHERE id=?",id);}
    List<Map<String,Object>> jobState(){return jdbc.queryForList("SELECT s.status AS source_status,s.version AS source_version,v.status AS version_status,v.error_code AS version_error,j.status,j.retry_count,j.error_code,j.finished_at,j.lease_owner,j.lease_until,j.heartbeat_at,j.next_retry_at FROM ops_index_job j JOIN ai_knowledge_version v ON v.id=j.knowledge_version_id JOIN ai_knowledge_source s ON s.id=v.source_id WHERE j.id=?",JOB);}
    int sourceAudits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_SOURCE'",Integer.class);}
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission permission ON permission.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND permission.permission_code='knowledge:manage'");}
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,permission.id FROM sys_role r JOIN sys_permission permission ON permission.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    void seed() {
        String hash=encoder.encode(PASSWORD);
        for(var row:Map.of(994001L,"management_admin",994002L,"management_operator",994003L,"management_faq",994004L,"management_service",994005L,"management_customer").entrySet())jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic source management','ACTIVE')",row.getKey(),row.getValue(),hash);
        for(var row:Map.of(994001L,"PLATFORM_ADMIN",994002L,"PRODUCT_OPERATOR",994003L,"CUSTOMER_SERVICE",994004L,"CUSTOMER_SERVICE",994005L,"CUSTOMER").entrySet())jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 994001,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (994010,'KNOWLEDGE_MANAGEMENT_FIXTURE','Synthetic grant','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (994004,994010),(994005,994010)");
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 994010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (994100,'KNOWLEDGE-MANAGEMENT','Synthetic category')");
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (?,'KNOWLEDGE-MANAGEMENT',994100,'Synthetic product','ON_SALE',4,994001,994001)",PRODUCT);
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by) VALUES (?,'MANAGEMENT-FIXTURE','FAQ','Fixture inline knowledge','ENABLED',994001)",SOURCE);
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status) VALUES (?,?,1,'Reviewed fixture content.',UNHEX(SHA2('Reviewed fixture content.',256)),'INDEXING')",VERSION,SOURCE);
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,retry_count,max_retry,lease_owner,lease_until,heartbeat_at) VALUES (?,'KB-MANAGEMENT-FIXTURE',UNHEX(LPAD(HEX(?),64,'0')),'KNOWLEDGE_INDEX',?,'PARSE','RUNNING',1,3,'fixture-worker',UTC_TIMESTAMP(3)+INTERVAL 60 SECOND,UTC_TIMESTAMP(3))",JOB,JOB,VERSION);
    }
    String login(String account)throws Exception{return data(call("login","POST","/auth/login",null,Map.of("account",account,"password",PASSWORD),200)).path("accessToken").asText();}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception {
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        var result=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",result.statusCode()));assertThat(result.statusCode()).as(name+" "+result.body()).isIn(Arrays.stream(expected).boxed().toList());
        if(result.statusCode()<300&&(path.startsWith(BASE)||path.startsWith("/admin/knowledge/versions")))assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD,"password_hash","jdbc:","SIGNAL SQLSTATE","synthetic source audit rejection");return result;
    }
    @AfterEach void save()throws Exception {
        var output=Path.of("target/gates/knowledge-management-authority-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual JWT current authority, source CRUD/audit atomicity, terminal job/version onsource disable, bounded private preview andpostreadrevocation; five reads rechecked after real SQL in independent READ_COMMITTED, also under an outer REPEATABLE_READ service transaction",
                "limitations","Synthetic failed inline version/RUNNING job anddirectory rows; workersoff,accepted retry onlyqueued; no actualupload/MinIO,formalprovider/data/quality orUI acceptance."));
    }
}
