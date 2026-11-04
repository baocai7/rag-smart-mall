package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeSourceRepository;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import io.minio.MinioClient;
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

@org.springframework.context.annotation.Import(KnowledgeUploadRegistrationHttpIT.TestClocks.class)
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "springdoc.api-docs.enabled=true",
 "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=true","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-upload-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class KnowledgeUploadRegistrationHttpIT implements KnowledgeUploadRegistrationHost {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/knowledge/sources";
    static final String ACCESS="synthetic-upload-registration",SECRET="synthetic-upload-registration-secret",BUCKET="synthetic-upload-registration";
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(n->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET)
            .withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_upload_http_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);
        r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired ModelCallBudgetStatusPort budget;
    @MockitoSpyBean JdbcKnowledgeIndexJobRepository jobs;
    @MockitoSpyBean KnowledgeUploadRegistrationService registration;
    @MockitoSpyBean com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobWriteRepository indexWrites;
    @MockitoSpyBean com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionWriteRepository versionWrites;
    @MockitoSpyBean org.springframework.transaction.PlatformTransactionManager transactions;
    @MockitoSpyBean com.example.smartmall.file.infrastructure.storage.MinioObjectStorage objects;
    @Autowired io.minio.MinioClient minio;
    @Autowired KnowledgeUploadTestClock cleanupClock;
    @MockitoSpyBean com.example.smartmall.file.infrastructure.storage.MinioPrivateObjectPresence presence;
    @MockitoSpyBean com.example.smartmall.file.infrastructure.JdbcKnowledgeUploadCleanupRepository cleanups;
    final HttpClient http=HttpClient.newHttpClient();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    boolean completed;

    volatile long source,changedSource;
    final java.util.concurrent.atomic.AtomicReference<String> mode=new java.util.concurrent.atomic.AtomicReference<>("NORMAL");
    final AtomicBoolean loseCommit=new AtomicBoolean(),failObservation=new AtomicBoolean();
    final java.util.concurrent.atomic.AtomicInteger lostCommits=new java.util.concurrent.atomic.AtomicInteger(),puts=new java.util.concurrent.atomic.AtomicInteger(),deleteAttempts=new java.util.concurrent.atomic.AtomicInteger(),deletes=new java.util.concurrent.atomic.AtomicInteger();
    volatile CountDownLatch concurrentPuts=new CountDownLatch(0);
    String operator,service,admin;

    @Test void storageAndCommitOutcomesCannotDeleteRegisteredKnowledge()throws Exception {
        seed();minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());configureFaults();
        admin=login("upload_admin");operator=login("upload_operator");service=login("upload_service");String faq=login("upload_faq"),customer=login("upload_customer");
        source=Long.parseLong(data(call("create-upload-source","POST",BASE,service,Map.of("sourceCode","UPLOAD-MAIN","sourceType","MANUAL","title","Synthetic upload source"),201)).path("id").asText());
        changedSource=Long.parseLong(data(call("create-change-source","POST",BASE,admin,Map.of("sourceCode","UPLOAD-CHANGE","sourceType","MANUAL","title","Synthetic change source"),201)).path("id").asText());
        upload("anonymous-upload",source,null,"anonymous",401);upload("faq-only-upload",source,faq,"faq",403);upload("wrong-role-upload",source,customer,"customer",403);
        call("warm-operator-authority","GET",BASE,operator,null,200);
        revoke();try {upload("warm-revoked-upload",source,operator,"revoked-before-read",403);}finally{restore();}
        for(String id:List.of("0","-1","9223372036854775808","18446744073709551615"))uploadPath("invalid-source-"+id,id,operator,"invalid","guide.txt","text/plain",400);
        upload("missing-source",999999999,operator,"missing",404);
        uploadPath("unsupported-file",Long.toString(source),operator,"unsupported","guide.exe","application/octet-stream",422);
        uploadPath("invalid-signature",Long.toString(source),operator,"not a PDF","guide.pdf","application/pdf",422);
        String firstText="Private synthetic knowledge upload for verified preview.";
        var first=upload("service-upload",source,service,firstText,202);accepted(first,firstText,"CUSTOMER_SERVICE",1);
        long firstVersion=Long.parseLong(data(first).path("versionId").asText());
        var preview=data(call("actual-private-file-preview","GET","/admin/knowledge/versions/"+firstVersion+"/chunks/preview",service,null,200));
        assertThat(preview.path("items").get(0).path("content").asText()).contains(firstText);
        upload("duplicate-content-before-storage",source,operator,firstText,409);assertThat(puts.get()).isEqualTo(1);

        jdbc.execute("CREATE TRIGGER reject_knowledge_upload_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='KNOWLEDGE_VERSION_RECEIVED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic upload audit rejection'; END IF; END");
        try {upload("audit-failure-rolls-back-all-registration",source,operator,"audit-rejected-content",503);assertThat(registrations()).isEqualTo(1);}
        finally {jdbc.execute("DROP TRIGGER reject_knowledge_upload_audit");}
        inMode("PUT_LOSS",()->upload("put-applied-acknowledgement-lost",source,operator,"put-ack-loss-content",503));
        inMode("REVOKE",()->upload("permission-revoked-after-put",source,operator,"post-put-revoke-content",403));restore();
        inMode("POST_WRITE_REVOKE",()->upload("permission-revoked-after-file-version-job-write",source,operator,"post-register-write-revoke-content",403));restore();
        inMode("POST_AUDIT_REVOKE",()->upload("permission-revoked-after-receipt-audit",source,operator,"post-register-audit-revoke-content",403));restore();
        assertThat(registrations()).isEqualTo(1);assertThat(receiptAudits()).isEqualTo(1);
        inMode("SOURCE_DISABLE",()->upload("source-disabled-after-put",source,operator,"post-put-disable-content",409));
        upload("disabled-source-preflight",source,operator,"disabled-preflight",409);
        call("reenable-source","PATCH",BASE+"/"+source+"/status",service,Map.of("status","ENABLED","version",1),200);
        inMode("SOURCE_CHANGE",()->upload("source-metadata-changed-after-put",changedSource,operator,"changed-source-content",409));

        concurrentPuts=new CountDownLatch(2);mode.set("CONCURRENT");var pool=Executors.newFixedThreadPool(2);
        String concurrentText="Concurrent identical synthetic knowledge bytes.";
        try {
            var a=pool.submit(()->upload("concurrent-upload-a",source,operator,concurrentText,202,409));
            var b=pool.submit(()->upload("concurrent-upload-b",source,operator,concurrentText,202,409));
            var firstResponse=a.get(25,TimeUnit.SECONDS);var secondResponse=b.get(25,TimeUnit.SECONDS);
            assertThat(List.of(firstResponse.statusCode(),secondResponse.statusCode())).containsExactlyInAnyOrder(202,409);
            accepted(firstResponse.statusCode()==202?firstResponse:secondResponse,concurrentText,"PRODUCT_OPERATOR",2);
        } finally {mode.set("NORMAL");pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        loseCommit.set(true);
        var recovered=upload("actual-commit-acknowledgement-lost-recovered",source,operator,"committed-receipt-content",202);
        accepted(recovered,"committed-receipt-content","PRODUCT_OPERATOR",3);assertThat(lostCommits.get()).isEqualTo(1);
        loseCommit.set(true);failObservation.set(true);
        try {upload("committed-but-observation-unavailable",source,operator,"unobservable-committed-content",503);}
        finally {failObservation.set(false);}
        assertThat(lostCommits.get()).isEqualTo(2);assertThat(registrations()).isEqualTo(4);
        long observed=jdbc.queryForObject("SELECT id FROM ai_knowledge_version WHERE source_id=? AND content_hash=UNHEX(SHA2(?,256))",Long.class,source,"unobservable-committed-content");
        assertRegisteredObject(observed,"unobservable-committed-content");
        upload("retry-unknown-commit-deduplicates",source,operator,"unobservable-committed-content",409);
        inMode("DELETE_FAILURE",()->upload("unregistered-object-cleanup-fails-retained",source,operator,"retained-failed-object-content",503));
        assertRegisteredObject(firstVersion,firstText);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE biz_type='KNOWLEDGE'",Integer.class)).isEqualTo(13);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE biz_type='KNOWLEDGE' AND status='ACTIVE'",Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE biz_type='KNOWLEDGE' AND status='FAILED'",Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForList("SELECT version_no FROM ai_knowledge_version WHERE source_id=? ORDER BY version_no",Integer.class,source)).containsExactly(1,2,3,4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE job_type='KNOWLEDGE_INDEX'",Integer.class)).isEqualTo(4);
        assertThat(receiptAudits()).isEqualTo(4);assertThat(objectCount()).isEqualTo(5);
        assertThat(puts.get()).isEqualTo(13);assertThat(deleteAttempts.get()).isEqualTo(9);assertThat(deletes.get()).isEqualTo(8);
        var failed=jdbc.queryForMap("SELECT f.object_key FROM sys_file_object f WHERE f.status='FAILED' AND f.sha256=UNHEX(SHA2(?,256))","retained-failed-object-content");
        assertThat(minio.statObject(io.minio.StatObjectArgs.builder().bucket(BUCKET).object(failed.get("object_key").toString()).build()).size()).isGreaterThan(0);
        String path="/admin/platform/audit-logs?actionCode=KNOWLEDGE_VERSION_RECEIVED&targetType=AI_KNOWLEDGE_VERSION&limit=20";
        var auditRows=data(call("administrator-receipt-audit-query","GET",path,admin,null,200));assertThat(auditRows.path("items").size()).isEqualTo(4);
        for(var row:auditRows.path("items"))assertThat(row.path("after").asText()).doesNotContain("objectKey",BUCKET,"originalName","Private synthetic");
        call("service-audit-query-denied","GET",path,service,null,403);
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();verify(jobs,never()).claimBatch(anyString(),anyInt(),any(),any());
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk",Integer.class)).isZero();
        facts.putAll(Map.of("registeredVersions",4,"registeredJobs",4,"receiptAuditRows",4,"activeFiles",4,"failedFiles",9,
                "physicalObjects",5,"retainedFailedObjects",1,"storagePuts",13,"deletionAttempts",9,"completedDeletions",8));
        facts.put("postRegistrationWriteRevocationRolledBack",true);
        facts.put("postRegistrationAuditRevocationRolledBack",true);
        facts.put("lostCommitAcknowledgementsAfterActualCommit",2);facts.put("confirmedCommitRecovered202",1);facts.put("unobservableCommitReturned503ButPreserved",1);
        facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);facts.put("modelBudgetAttempts",0);facts.put("persistedChunks",0);
        facts.put("fixtures",List.of("realJWT/MySQL/MinIO;explicitlygrantedCS upload,FAQ-only/wrongrole/currentrevocationdenied",
                "allstorageput/get/delete delegates assert no actualSQLtransaction",
                "transactionmanagercommit delegate finishes actual new registrationcommit before synthetic acknowledgementfailure",
                "matching receipt resolves202; unavailable receipt observation leaves ACTIVEfile/version/job/audit/object intact",
                "source status/metadata changes useactualHTTPwhileputdelegatereturns,not SQL businessfieldrewrite",
                "unregistereddeletefailure preserves FAILEDmetadata andoneobject for later authorizedrecovery;not an automaticcleanupsuccessclaim"));
        completed=true;
        new OwnedKnowledgeUploadCleanupHttpScenario(this,faq,customer).run();
    }
    void configureFaults(){
        doAnswer(inv -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            String action=mode.get();puts.incrementAndGet();
            if(action.equals("CONCURRENT")){concurrentPuts.countDown();assertThat(concurrentPuts.await(10,TimeUnit.SECONDS)).isTrue();}
            Object result=inv.callRealMethod();
            switch(action){
                case "PUT_LOSS","DELETE_FAILURE" -> throw new IllegalStateException("synthetic applied put acknowledgement lost");
                case "REVOKE" -> CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
                case "SOURCE_DISABLE" -> call("disable-source-during-storage","PATCH",BASE+"/"+source+"/status",service,Map.of("status","DISABLED","version",0),200);
                case "SOURCE_CHANGE" -> {var body=new LinkedHashMap<String,Object>();body.put("sourceType","MANUAL");body.put("title","Changed during upload");body.put("description",null);body.put("version",0);call("change-source-during-storage","PATCH",BASE+"/"+changedSource,operator,body,200);}
                default -> {}
            }
            return result;
        }).when(objects).put(anyString(),anyString(),any(),anyString());
        doAnswer(inv -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            String key=inv.getArgument(1);deleteAttempts.incrementAndGet();
            assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE bucket=? AND object_key=?",String.class,BUCKET,key)).isEqualTo("FAILED");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version v JOIN sys_file_object f ON f.id=v.file_id WHERE f.bucket=? AND f.object_key=?",Integer.class,BUCKET,key)).isZero();
            if(mode.get().equals("DELETE_FAILURE"))throw new IllegalStateException("synthetic cleanup unavailable");
            Object result=inv.callRealMethod();deletes.incrementAndGet();return result;
        }).when(objects).delete(anyString(),anyString());
        doAnswer(inv -> {assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return inv.callRealMethod();}).when(objects).get(anyString(),anyString());
        doAnswer(inv -> {
            Object result=inv.callRealMethod();
            if(mode.get().equals("POST_WRITE_REVOKE")) {
                assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                long jobId=inv.getArgument(0);
                assertThat(jdbc.queryForObject("SELECT f.status FROM ops_index_job j JOIN ai_knowledge_version v ON v.id=j.knowledge_version_id JOIN sys_file_object f ON f.id=v.file_id WHERE j.id=?",String.class,jobId)).isEqualTo("ACTIVE");
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            return result;
        }).when(indexWrites).insert(anyLong(),anyString(),any(),anyLong(),anyLong());
        doAnswer(inv -> {
            if(!mode.get().equals("POST_AUDIT_REVOKE")){inv.callRealMethod();return null;}
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            int audits=receiptAudits();
            inv.callRealMethod();
            assertThat(receiptAudits()).isEqualTo(audits+1);
            CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            return null;
        }).when(versionWrites).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());
        doAnswer(inv -> {
            org.springframework.transaction.TransactionStatus status=inv.getArgument(0);
            String name=org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionName();
            boolean lose=status.isNewTransaction()&&name!=null&&name.endsWith("KnowledgeUploadRegistrationService.register")&&loseCommit.compareAndSet(true,false);
            Object result=inv.callRealMethod();
            if(lose){assertThat(status.isCompleted()).isTrue();lostCommits.incrementAndGet();throw new org.springframework.transaction.TransactionSystemException("synthetic commit acknowledgement lost");}
            return result;
        }).when(transactions).commit(any(org.springframework.transaction.TransactionStatus.class));
        KnowledgeUploadRegistrationService registrationTarget=org.springframework.test.util.AopTestUtils.getUltimateTargetObject(registration);
        doAnswer(inv -> {if(failObservation.get())throw new org.springframework.dao.DataAccessResourceFailureException("synthetic receipt unavailable");return inv.callRealMethod();}).when(registrationTarget).committed(any());
    }
    void accepted(HttpResponse<String> response,String content,String role,int version)throws Exception {
        var root=JSON.readTree(response.body());var value=root.path("data");long id=Long.parseLong(value.path("versionId").asText());
        assertThat(value.path("status").asText()).isEqualTo("PENDING");assertThat(value.path("versionNo").asInt()).isEqualTo(version);
        assertRegisteredObject(id,content);
        var row=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.fileId')) AS file_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.jobId')) AS job_id FROM sys_audit_log WHERE action_code='KNOWLEDGE_VERSION_RECEIVED' AND target_id=?",Long.toString(id));
        assertThat(row.get("actor_role_code")).isEqualTo(role);assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());
        assertThat(row.get("file_id")).isEqualTo(value.path("fileId").asText());assertThat(row.get("job_id")).isEqualTo(value.path("jobId").asText());
    }
    void assertRegisteredObject(long version,String content)throws Exception {
        var file=jdbc.queryForMap("SELECT f.status,f.object_key FROM sys_file_object f JOIN ai_knowledge_version v ON v.file_id=f.id WHERE v.id=?",version);
        assertThat(file.get("status")).isEqualTo("ACTIVE");
        try(var stream=minio.getObject(io.minio.GetObjectArgs.builder().bucket(BUCKET).object(file.get("object_key").toString()).build())){assertThat(stream.readAllBytes()).isEqualTo(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    }
    public int objectCount()throws Exception {int n=0;for(var value:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){value.get();n++;}return n;}
    public int registrations(){return jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version",Integer.class);}
    public int receiptAudits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_VERSION_RECEIVED'",Integer.class);}
    void inMode(String action,ThrowingAction work)throws Exception {mode.set(action);try{work.run();}finally{mode.set("NORMAL");}}
    interface ThrowingAction{void run()throws Exception;}

    public ObjectMapper mapper(){return JSON;}
    public String bucket(){return BUCKET;}
    public String access(){return ACCESS;}
    public String secret(){return SECRET;}
    public String password(){return PASSWORD;}
    public String registrationGate(){return "target/gates/knowledge-upload-registration-http.json";}
    public String cleanupGate(){return "target/gates/knowledge-upload-cleanup-http.json";}
    public JdbcTemplate jdbc(){return jdbc;}
    public HttpClient http(){return http;}
    public URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    public MinioClient minio(){return minio;}
    public ModelCallBudgetStatusPort budget(){return budget;}
    public KnowledgeUploadTestClock cleanupClock(){return cleanupClock;}
    public com.example.smartmall.file.infrastructure.JdbcKnowledgeUploadCleanupRepository cleanups(){return cleanups;}
    public com.example.smartmall.file.infrastructure.storage.MinioObjectStorage objects(){return objects;}
    public com.example.smartmall.file.infrastructure.storage.MinioPrivateObjectPresence presence(){return presence;}
    public org.springframework.transaction.PlatformTransactionManager transactions(){return transactions;}
    public String operator(){return operator;}
    public String admin(){return admin;}
    public String service(){return service;}
    public long source(){return source;}
    public long operatorUserId(){return 993002L;}
    public int port(){return port;}
    public void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    public void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    void seed(){
        String hash=encoder.encode(PASSWORD);
        for(var row:Map.of(993001L,"upload_admin",993002L,"upload_operator",993003L,"upload_faq",993004L,"upload_service",993005L,"upload_customer").entrySet())jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic upload','ACTIVE')",row.getKey(),row.getValue(),hash);
        for(var row:Map.of(993001L,"PLATFORM_ADMIN",993002L,"PRODUCT_OPERATOR",993003L,"CUSTOMER_SERVICE",993004L,"CUSTOMER_SERVICE",993005L,"CUSTOMER").entrySet())jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (993010,'KNOWLEDGE_UPLOAD_FIXTURE','Synthetic grant','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (993004,993010),(993005,993010)");
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 993010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
    }
    String login(String account)throws Exception{return data(call("login","POST","/auth/login",null,Map.of("account",account,"password",PASSWORD),200)).path("accessToken").asText();}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> upload(String name,long id,String token,String content,int... expected)throws Exception{return uploadPath(name,Long.toString(id),token,content,"guide.txt","text/plain",expected);}
    HttpResponse<String> uploadPath(String name,String id,String token,String content,String filename,String type,int... expected)throws Exception {
        String boundary="SyntheticUpload"+UUID.randomUUID().toString().replace("-","");
        String body="--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+type+"\r\n\r\n"+content+"\r\n--"+boundary+"--\r\n";
        var request=HttpRequest.newBuilder(uri(BASE+"/"+id+"/versions")).timeout(Duration.ofSeconds(25)).header("Origin","http://localhost:5173").header("Content-Type","multipart/form-data; boundary="+boundary);
        if(token!=null)request.header("Authorization","Bearer "+token);
        return record(name,http.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString()),expected);
    }
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception {
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        return record(name,http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString()),expected);
    }
    HttpResponse<String> record(String name,HttpResponse<String> response,int... expected){
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        if(response.statusCode()<300&&!name.equals("login")&&!name.contains("audit-query"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain(PASSWORD,ACCESS,SECRET,BUCKET,"objectKey","jdbc:","SIGNAL SQLSTATE","synthetic commit acknowledgement","synthetic upload audit rejection");return response;
    }
    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods=false)
    static class TestClocks {
        @org.springframework.context.annotation.Bean @org.springframework.context.annotation.Primary
        KnowledgeUploadTestClock uploadCleanupTestClock(){return new KnowledgeUploadTestClock();}
    }
    @AfterEach void save()throws Exception {
        var path=Path.of(registrationGate());Files.createDirectories(path.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual multipart JWT/MySQL/MinIO upload, atomic file/version/job/audit, commit acknowledgement loss after actual SQL commit and no SQL transaction over storage",
                "limitations","Synthetic TXT/privatebucket and fault delegates; workersoff,registration only; one failed cleanup object retained at this phase boundary; subsequent explicit recovery is recorded separately; no OS/network late-request or multi-instance/quality/UI acceptance."));
    }
}
