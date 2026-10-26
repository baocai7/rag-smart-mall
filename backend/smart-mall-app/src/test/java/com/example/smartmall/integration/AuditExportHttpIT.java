package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.smartmall.admin.application.AuditExportWorkerService;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.test.TestAccessTokens;
import com.fasterxml.jackson.databind.*;
import io.minio.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real application HTTP, RBAC, MySQL, Redis and MinIO; production worker is invoked explicitly. */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.initial-delay-ms=3600000",
        "smart-mall.admin.audit-export.cleanup-initial-delay-ms=3600000",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.infrastructure.minio.enabled=true", "smart-mall.infrastructure.minio.connect-timeout=1s",
        "smart-mall.infrastructure.minio.read-timeout=1s", "smart-mall.infrastructure.minio.write-timeout=1s",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class AuditExportHttpIT {
    private static final String BUCKET = "audit-http-it", ACCESS = "synthetic-access", SECRET = "synthetic-secret-key";
    private static final long ADMIN_A=921001, ADMIN_B=921002, READER=921003, CUSTOMER=921004;
    private static final String BASE = "/api/v1/admin/platform/audit-logs";
    private static final ObjectMapper JSON = new ObjectMapper();
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("smart_mall_audit_export_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @Container static final GenericContainer<?> MINIO = new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withEnv("MINIO_ROOT_USER", ACCESS).withEnv("MINIO_ROOT_PASSWORD", SECRET)
            .withCommand("server", "/data").withExposedPorts(9000).waitingFor(Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);r.add("spring.datasource.username", MYSQL::getUsername);r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost);r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));r.add("spring.data.redis.password", () -> "");
        r.add("smart-mall.infrastructure.minio.endpoint", () -> "http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        r.add("smart-mall.infrastructure.minio.access-key", () -> ACCESS);r.add("smart-mall.infrastructure.minio.secret-key", () -> SECRET);r.add("smart-mall.infrastructure.minio.bucket", () -> BUCKET);
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationContext context;
    @Autowired AuditExportWorkerService worker;
    @Autowired com.example.smartmall.admin.domain.AuditLogRepository auditRepository;
    @Autowired com.example.smartmall.file.application.FileObjectStorageService storage;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();
    String adminA,adminB,reader,customer;

    @Test @Timeout(90)
    void queriesRedactedPagesAndExportsWithApprovalDownloadExpiryAndStorageFailure() throws Exception {
        MinioClient minio=MinioClient.builder().endpoint("http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000)).credentials(ACCESS,SECRET).build();
        minio.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
        fixtures();
        json("anonymous-denied","GET","?actionCode=TEST_AUDIT",null,null,401);
        json("customer-denied","GET","?actionCode=TEST_AUDIT",customer,null,403);
        var page=json("reader-page-one","GET","?actionCode=TEST_AUDIT&limit=2",reader,null,200);
        assertThat(page.path("items").size()).isEqualTo(2);assertThat(page.path("hasMore").asBoolean()).isTrue();
        assertThat(page.path("items").get(0).hasNonNull("actorUserId")).isFalse();
        assertThat(page.path("items").get(1).path("actorUserId").asText()).isEqualTo(Long.toString(ADMIN_A));
        assertThat(page.toString()).doesNotContain("13800138000","synthetic-sensitive");
        var next=json("reader-page-two","GET","?actionCode=TEST_AUDIT&limit=2&cursor="+page.path("nextCursor").asText(),reader,null,200);
        assertThat(next.path("items").size()).isEqualTo(1);assertThat(next.path("hasMore").asBoolean()).isFalse();
        assertThat(next.path("items").get(0).path("id").asText()).isEqualTo("921100");
        String id=request();
        json("self-approval-denied","PATCH","/export-requests/"+id+"/decision",adminA,Map.of("approve",true,"reason","Synthetic review"),422);
        json("reader-approval-denied","PATCH","/export-requests/"+id+"/decision",reader,Map.of("approve",true,"reason","Synthetic review"),403);
        json("pending-download-denied","GET","/export-requests/"+id+"/download",adminA,null,409);
        approve(id);worker.poll();
        assertThat(jobStatus(id)).isEqualTo("SUCCEEDED");
        assertThat(json("export-status","GET","/export-requests/"+id,adminA,null,200).path("status").asText()).isEqualTo("SUCCEEDED");
        json("reader-download-denied","GET","/export-requests/"+id+"/download",reader,null,403);
        var first=http.sendAsync(request("GET","/export-requests/"+id+"/download",adminA,null),HttpResponse.BodyHandlers.ofString());
        var second=http.sendAsync(request("GET","/export-requests/"+id+"/download",adminB,null),HttpResponse.BodyHandlers.ofString());
        var one=first.get(15,TimeUnit.SECONDS);var two=second.get(15,TimeUnit.SECONDS);
        observations.add(Map.of("case","concurrent-download","statuses",List.of(one.statusCode(),two.statusCode())));
        assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);
        var csv=one.statusCode()==200?one:two;
        assertThat(csv.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(csv.headers().firstValue("Content-Type").orElse("")).startsWith("text/csv");
        assertThat(csv.body()).contains("id,trace_id", "\"'=2+2\"").doesNotContain("13800138000","synthetic-sensitive");
        assertThat(csv.body().lines().count()).isEqualTo(4);
        json("download-replay-denied","GET","/export-requests/"+id+"/download",adminA,null,409);
        assertThat(count("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='AUDIT_EXPORT_DOWNLOADED' AND target_id=?",id)).isEqualTo(1);
        String expiring=request();approve(expiring);worker.poll();assertThat(jobStatus(expiring)).isEqualTo("SUCCEEDED");
        long file=jdbc.queryForObject("SELECT result_file_id FROM ops_maintenance_job WHERE id=?",Long.class,expiring);
        String object=jdbc.queryForObject("SELECT object_key FROM sys_file_object WHERE id=?",String.class,file);
        jdbc.update("UPDATE ops_maintenance_job SET result_expires_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=?",expiring);
        json("expired-download-denied","GET","/export-requests/"+expiring+"/download",adminA,null,409);
        worker.cleanupExpired();assertThat(jobStatus(expiring)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM sys_file_object WHERE id=?",Boolean.class,file)).isTrue();
        try {minio.statObject(StatObjectArgs.builder().bucket(BUCKET).object(object).build());throw new AssertionError("Expired object still exists");}
        catch(io.minio.errors.ErrorResponseException missing){assertThat(missing.errorResponse().code()).isEqualTo("NoSuchKey");}
        String failed=request();approve(failed);
        var docker= DockerClientFactory.instance().client();
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        try {worker.poll();assertThat(jobStatus(failed)).isEqualTo("FAILED");}
        finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);boolean ready=false;
        while(System.nanoTime()<until){try{ready=minio.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build());if(ready)break;}catch(Exception unavailable){}Thread.sleep(100);}
        assertThat(ready).isTrue();
        assertThat(jdbc.queryForObject("SELECT result_file_id IS NULL AND error_message='EXPORT_GENERATION_FAILED' FROM ops_maintenance_job WHERE id=?",Boolean.class,failed)).isTrue();
        assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='ACTIVE' AND deleted_at IS NULL","audit-export/"+failed+".csv")).isZero();
        assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='FAILED'","audit-export/"+failed+".csv")).isEqualTo(1);
        json("failed-download-denied","GET","/export-requests/"+failed+"/download",adminA,null,409);
        String recovered=request();approve(recovered);worker.poll();assertThat(jobStatus(recovered)).isEqualTo("SUCCEEDED");
        assertThat(jobStatus(failed)).isEqualTo("FAILED");
        String failedObject="audit-export/"+failed+".csv";
        // Model a leftover object explicitly; a timed-out PUT may have reached storage before failing.
        byte[] orphan="synthetic leftover CSV".getBytes(StandardCharsets.UTF_8);
        minio.putObject(PutObjectArgs.builder().bucket(BUCKET).object(failedObject)
                .stream(new java.io.ByteArrayInputStream(orphan),orphan.length,-1).contentType("text/csv").build());
        docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        try {
            worker.cleanupFailedArtifacts();
            assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='FAILED' AND deleted_at IS NULL",failedObject)).isEqualTo(1);
        } finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        worker.cleanupFailedArtifacts();
        assertThat(count("SELECT COUNT(*) FROM sys_file_object WHERE object_key=? AND status='DELETED' AND deleted_at IS NOT NULL",failedObject)).isEqualTo(1);
        assertObjectMissing(minio,failedObject);
        assertThat(jobStatus(failed)).isEqualTo("FAILED");
        assertThat(jobStatus(recovered)).isEqualTo("SUCCEEDED");
        String stale=request();approve(stale);
        var claimed=auditRepository.claimApprovedExport("synthetic-crashed-worker");
        assertThat(claimed.id()).isEqualTo(Long.parseLong(stale));
        long staleFile=storage.nextId();String staleKey="audit-export/"+stale+".csv";
        Path artifact=Files.createTempFile("audit-stale-it-",".csv");
        try {
            Files.write(artifact,orphan);
            storage.createUploading(staleFile,staleKey,"synthetic-stale.csv","text/csv",orphan.length,
                    java.security.MessageDigest.getInstance("SHA-256").digest(orphan),"EXPORT",ADMIN_A);
            storage.put(staleKey,artifact,"text/csv");storage.activate(staleFile);
        } finally {Files.deleteIfExists(artifact);}
        worker.cleanupFailedArtifacts();
        assertThat(jobStatus(stale)).isEqualTo("RUNNING");
        assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,staleFile)).isEqualTo("ACTIVE");
        jdbc.update("UPDATE ops_maintenance_job SET started_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 30 MINUTE) WHERE id=?",stale);
        worker.cleanupFailedArtifacts();
        assertThat(jobStatus(stale)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT error_message FROM ops_maintenance_job WHERE id=?",String.class,stale)).isEqualTo("EXPORT_WORKER_TIMEOUT");
        assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,staleFile)).isEqualTo("DELETED");
        assertObjectMissing(minio,staleKey);
        assertThat(auditRepository.completeExport(Long.parseLong(stale),staleFile,java.time.LocalDateTime.now().plusHours(1))).isFalse();
        json("timed-out-approval-replay-denied","PATCH","/export-requests/"+stale+"/decision",adminB,Map.of("approve",true,"reason","Synthetic retry"),409);
        assertThat(jobStatus(recovered)).isEqualTo("SUCCEEDED");
        for(String mismatch:List.of("bucket","creator","biz-type")){
            String guarded=request();
            jdbc.update("UPDATE ops_maintenance_job SET status='FAILED' WHERE id=?",guarded);
            long guardFile=storage.nextId();String guardKey="audit-export/"+guarded+".csv";
            // Intentionally inconsistent metadata fixtures prove the janitor cannot broaden its scope.
            jdbc.update("""
                    INSERT INTO sys_file_object
                      (id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by)
                    VALUES (?,?,?,'synthetic-guard.csv','text/csv',1,UNHEX(SHA2('synthetic',256)),?,'ACTIVE',?)
                    """,guardFile,mismatch.equals("bucket")?"another-test-bucket":BUCKET,guardKey,
                    mismatch.equals("biz-type")?"PRODUCT_MEDIA":"EXPORT",mismatch.equals("creator")?ADMIN_B:ADMIN_A);
            assertThat(auditRepository.findFailedExportArtifacts(BUCKET,50)).noneMatch(value->value.fileId()==guardFile);
            assertThat(auditRepository.markFailedExportArtifactDeleted(Long.parseLong(guarded),guardFile,BUCKET)).isFalse();
            worker.cleanupFailedArtifacts();
            assertThat(jdbc.queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,guardFile)).isEqualTo("ACTIVE");
        }
        Path out=Path.of("target/gates/audit-export-http.json");Files.createDirectories(out.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("scope","Actual application HTTP/JWT/RBAC/MySQL/Redis/MinIO; production worker invoked explicitly, synthetic audit content only","observations",observations,
                "facts",Map.of("singleDownloadWinners",1,"downloadAudits",1,"exportedRows",3,"expiredObjectDeleted",true,"storageFailureJob","FAILED","recoveredNewJob","SUCCEEDED",
                        "failedArtifactReclaimed",true,"staleWorkerCannotPublish",true,"liveExportPreserved",true)));
    }
    private void assertObjectMissing(MinioClient minio,String key)throws Exception{
        try{minio.statObject(StatObjectArgs.builder().bucket(BUCKET).object(key).build());throw new AssertionError("Object still exists");}
        catch(io.minio.errors.ErrorResponseException missing){assertThat(missing.errorResponse().code()).isEqualTo("NoSuchKey");}
    }
    private String request() throws Exception{return json("export-request","POST","/export-requests?actionCode=TEST_AUDIT",adminA,Map.of("reason","Synthetic audit integration verification","confirmationText","EXPORT AUDIT LOGS"),202).path("requestId").asText();}
    private void approve(String id)throws Exception{json("independent-approval","PATCH","/export-requests/"+id+"/decision",adminB,Map.of("approve",true,"reason","Synthetic approval"),200);}
    private String jobStatus(String id){return jdbc.queryForObject("SELECT status FROM ops_maintenance_job WHERE id=?",String.class,id);}
    private int count(String sql,Object arg){return jdbc.queryForObject(sql,Integer.class,arg);}
    private HttpRequest request(String method,String path,String token,Object body)throws Exception{
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+BASE+path)).timeout(Duration.ofSeconds(15));if(token!=null)b.header("Authorization",token);
        if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    private JsonNode json(String name,String method,String path,String bearer,Object body,int status)throws Exception{
        // Shared helper returns a Bearer header value; keep raw token out of the evidence.
        var r=http.send(request(method,path,bearer,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(status);return JSON.readTree(r.body()).path("data");}
    private void fixtures(){
        jdbc.update("INSERT INTO sys_role (id,role_code,role_name,status) VALUES (921010,'AUDIT_READER_IT','Synthetic read-only','ACTIVE')");
        jdbc.update("INSERT INTO sys_role_permission (role_id,permission_id) SELECT 921010,id FROM sys_permission WHERE permission_code='audit:read'");
        for(long user:new long[]{ADMIN_A,ADMIN_B,READER,CUSTOMER}){
            jdbc.update("INSERT INTO sys_user (id,username,password_hash,nickname,status) VALUES (?,?,'unused','Synthetic','ACTIVE')",user,"audit_http_"+user);
            String role=user==READER?"AUDIT_READER_IT":user==CUSTOMER?"CUSTOMER":"PLATFORM_ADMIN";
            jdbc.update("INSERT INTO sys_user_role (user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",user,role);
        }
        adminA=TestAccessTokens.bearerWithoutRoleClaims(context,ADMIN_A);adminB=TestAccessTokens.bearerWithoutRoleClaims(context,ADMIN_B);
        reader=TestAccessTokens.bearerWithoutRoleClaims(context,READER);customer=TestAccessTokens.bearerWithoutRoleClaims(context,CUSTOMER);
        for(int i=0;i<3;i++)jdbc.update("""
                INSERT INTO sys_audit_log (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json,created_at)
                VALUES (?,'01J00000000000000000000000',?,'PLATFORM_ADMIN','TEST_AUDIT','USER',?,'SUCCESS',
                  JSON_OBJECT('phone','13800138000','nested',JSON_OBJECT('accessToken','synthetic-sensitive')),JSON_OBJECT('note','safe'),'2026-10-01 00:00:00.000')
                """,921100+i,i==2?null:Long.valueOf(ADMIN_A),i==0?"=2+2":"synthetic-"+i);
    }
}
