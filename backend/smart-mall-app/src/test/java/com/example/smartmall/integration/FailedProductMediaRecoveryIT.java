package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=true", "smart-mall.infrastructure.minio.connect-timeout=400ms",
        "smart-mall.infrastructure.minio.read-timeout=500ms", "smart-mall.infrastructure.minio.write-timeout=500ms",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class FailedProductMediaRecoveryIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-recovery";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("failed_media_recovery_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired io.minio.MinioClient minio;


    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();

    @Autowired com.example.smartmall.file.application.FailedProductMediaRecoveryService recovery;
    @Test @Timeout(180)
    void actualOrphanRecoveryRejectsUnsafeScopesAndSurvivesStorageAndMetadataFailures() throws Exception {
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (947001,'media_compensation',?,'Synthetic recovery','ACTIVE')",passwords.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 947001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        jdbc.execute("CREATE TABLE test_media_activation_control (id INT PRIMARY KEY,fail_active BOOLEAN NOT NULL,fail_deleted BOOLEAN NOT NULL)");
        jdbc.update("INSERT INTO test_media_activation_control VALUES (1,false,false)");
        jdbc.execute("""
                CREATE TRIGGER test_media_activation_denial BEFORE UPDATE ON sys_file_object
                FOR EACH ROW BEGIN
                  IF NEW.created_by=947001 AND NEW.biz_type='PRODUCT_MEDIA' AND NEW.original_name='activation-failure.png' THEN
                    IF NEW.status='ACTIVE' AND (SELECT fail_active FROM test_media_activation_control WHERE id=1)=true THEN
                      DO SLEEP(4);
                      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation denial';
                    END IF;
                    IF NEW.status='DELETED' AND (SELECT fail_deleted FROM test_media_activation_control WHERE id=1)=true THEN
                      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic recovery metadata denial';
                    END IF;
                  END IF;
                END
                """);
        String token=login();byte[] png=png();
        var docker=org.testcontainers.DockerClientFactory.instance().client();boolean paused=false;
        try {
            var baseline=send("baseline-upload",token,"baseline.png",png,201).path("data");long baselineId=baseline.path("fileId").asLong();
            jdbc.update("UPDATE test_media_activation_control SET fail_active=true WHERE id=1");
            var pending=http.sendAsync(upload(token,"activation-failure.png",png),HttpResponse.BodyHandlers.ofString());
            var orphan=awaitStoredUploadingObject(png);long id=((Number)orphan.get("id")).longValue();String key=(String)orphan.get("object_key");
            docker.pauseContainerCmd(MINIO.getContainerId()).exec();paused=true;
            assertThat(verify("activation-and-compensation-storage-failure",pending.get(20,java.util.concurrent.TimeUnit.SECONDS),500).path("code").asText()).isEqualTo("ERR-017");
            assertThat(row(id).get("status")).isEqualTo("FAILED");
            expect("quiet-period-refused",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            // Synthetic eligibility timestamp; this is not a five-minute wall-clock/late-write test.
            jdbc.update("UPDATE sys_file_object SET created_at=UTC_TIMESTAMP(3)-INTERVAL 6 MINUTE WHERE id=?",id);
            expect("paused-storage-recovery-fails-closed",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.DEPENDENCY_UNAVAILABLE);
            assertThat(row(id).get("status")).isEqualTo("FAILED");assertThat(row(id).get("deleted_at")).isNull();
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();paused=false;
            readBack("orphan-remains-after-storage-delete-failure",row(id),png);
            expect("creator-mismatch",()->recovery.recover(id,947002,key),com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND);
            expect("object-key-mismatch",()->recovery.recover(id,947001,key.replace(".png",".pdf")),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            expect("active-file-protected",()->recovery.recover(baselineId,947001,(String)row(baselineId).get("object_key")),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            jdbc.update("UPDATE sys_file_object SET biz_type='KNOWLEDGE' WHERE id=?",id);
            expect("other-business-protected",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND);
            jdbc.update("UPDATE sys_file_object SET biz_type='PRODUCT_MEDIA',bucket='synthetic-other-bucket' WHERE id=?",id);
            expect("other-bucket-protected",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.RESOURCE_NOT_FOUND);
            jdbc.update("UPDATE sys_file_object SET bucket=? WHERE id=?",BUCKET,id);
            jdbc.update("UPDATE sys_user SET avatar_file_id=? WHERE id=947001",id);
            expect("existing-business-reference-protected",()->recovery.recover(id,947001,key),com.example.smartmall.shared.error.ErrorCode.STATE_CONFLICT);
            jdbc.update("UPDATE sys_user SET avatar_file_id=NULL WHERE id=947001");
            readBack("orphan-preserved-by-all-eligibility-guards",row(id),png);
            jdbc.update("UPDATE test_media_activation_control SET fail_deleted=true WHERE id=1");
            org.assertj.core.api.Assertions.assertThatThrownBy(()->recovery.recover(id,947001,key)).isInstanceOf(org.springframework.dao.DataAccessException.class);
            assertThat(row(id).get("status")).isEqualTo("FAILED");assertThat(row(id).get("deleted_at")).isNull();missing(key);
            observations.add(Map.of("case","metadata-write-failure-after-real-delete","scope","internal recovery application call","metadataStatus","FAILED","objectMissing",true));
            jdbc.update("UPDATE test_media_activation_control SET fail_deleted=false WHERE id=1");
            assertThat(recovery.recover(id,947001,key)).isEqualTo(com.example.smartmall.file.application.FailedProductMediaRecoveryService.Result.DELETED);
            assertThat(row(id).get("status")).isEqualTo("DELETED");assertThat(row(id).get("deleted_at")).isNotNull();
            observations.add(Map.of("case","retry-deletes-already-absent-object-and-marks-deleted","scope","internal recovery application call","result","DELETED"));
            assertThat(recovery.recover(id,947001,key)).isEqualTo(com.example.smartmall.file.application.FailedProductMediaRecoveryService.Result.ALREADY_MARKED_DELETED);
            observations.add(Map.of("case","idempotent-metadata-result","scope","internal recovery application call","result","ALREADY_MARKED_DELETED"));
            readBack("active-baseline-object-preserved",row(baselineId),png);assertCounts(1,0,1,1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product",Integer.class)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
            observations.add(Map.of("case","final-persistence","scope","internal SQL/list","activeFiles",1,"failedFiles",0,"deletedFiles",1,"storedObjects",1));
        } finally {
            if(paused)docker.unpauseContainerCmd(MINIO.getContainerId()).exec();
            Path output=Path.of("target/gates/failed-media-recovery.json");Files.createDirectories(output.toAbsolutePath().getParent());
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"gate","NOT_EVALUATED","scope","Actual HTTP generates orphan, internal recovery application+real SQL/MinIO faults; synthetic age eligibility","limitations","No recovery HTTP/RBAC/job/scanner, no multi-process or arbitrary late PUT cleanup guarantee; successful GETs are not total storage probes"));
        }
    }
    void expect(String name,Runnable action,com.example.smartmall.shared.error.ErrorCode expected){
        org.assertj.core.api.Assertions.assertThatThrownBy(action::run).isInstanceOf(com.example.smartmall.shared.error.ApiException.class).satisfies(e->{var error=(com.example.smartmall.shared.error.ApiException)e;assertThat(error.errorCode()).isEqualTo(expected);observations.add(Map.of("case",name,"scope","internal recovery application call","errorCode",error.errorCode().code()));});
    }
    void missing(String key)throws Exception {
        try {minio.statObject(io.minio.StatObjectArgs.builder().bucket(BUCKET).object(key).build());Assertions.fail("Deleted orphan still exists");}
        catch(io.minio.errors.ErrorResponseException e){assertThat(e.errorResponse().code()).isEqualTo("NoSuchKey");}
    }
    void assertCounts(int active,int failed,int deleted,int objects)throws Exception {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(active);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(failed);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='DELETED'",Integer.class)).isEqualTo(deleted);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(active+failed+deleted);
        int count=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){object.get();count++;}assertThat(count).isEqualTo(objects);
    }
    Map<String,Object> row(long id){return jdbc.queryForMap("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE id=?",id);}
    Map<String,Object> awaitStoredUploadingObject(byte[] expected)throws Exception {
        long deadline=System.nanoTime()+Duration.ofSeconds(8).toNanos();
        while(System.nanoTime()<deadline) {
            var rows=jdbc.queryForList("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE created_by=947001 AND original_name='activation-failure.png' AND status='UPLOADING'");
            if(!rows.isEmpty()) {
                var current=rows.getFirst();
                try {readBack("new-object-observed-before-activation-denial",current,expected);return current;}
                catch(io.minio.errors.ErrorResponseException missing){if(!"NoSuchKey".equals(missing.errorResponse().code()))throw missing;}
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Did not observe committed UPLOADING metadata and its real new object during activation delay");
    }
    void readBack(String name,Map<String,Object> row,byte[] expected)throws Exception {
        assertThat(row.get("content_type")).isEqualTo("image/png");assertThat(((Number)row.get("size_bytes")).longValue()).isEqualTo(expected.length);assertThat(java.util.HexFormat.of().formatHex((byte[])row.get("sha256"))).isEqualTo(hash(expected));
        try(var response=minio.getObject(io.minio.GetObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build())) {
            byte[] actual=response.readAllBytes();assertThat(actual).isEqualTo(expected);
            observations.add(Map.of("case",name,"scope","direct synthetic MinIO GET, not application HTTP","status",200,"metadataStatus",row.get("status"),"sizeBytes",actual.length,"sha256",hash(actual)));
        }
    }
    HttpRequest upload(String token,String filename,byte[] bytes)throws Exception {
        String boundary="SyntheticCompensationBoundary";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: image/png\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Authorization","Bearer "+token).header("Content-Type","multipart/form-data; boundary="+boundary).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
    }
    JsonNode send(String name,String token,String filename,byte[] bytes,int expected)throws Exception {return verify(name,http.send(upload(token,filename,bytes),HttpResponse.BodyHandlers.ofString()),expected);}
    JsonNode verify(String name,HttpResponse<String> response,int expected)throws Exception {
        var json=JSON.readTree(response.body());observations.add(Map.of("case",name,"status",response.statusCode(),"errorCode",json.path("code").asText()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);
        assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","java.io.");return json;
    }
    String login()throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","media_compensation","password",PASSWORD)))).build();
        return verify("login",http.send(request,HttpResponse.BodyHandlers.ofString()),200).path("data").path("accessToken").asText();
    }
    byte[] png()throws Exception {var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);image.setRGB(0,0,0x336699);var out=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",out)).isTrue();return out.toByteArray();}
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
}
