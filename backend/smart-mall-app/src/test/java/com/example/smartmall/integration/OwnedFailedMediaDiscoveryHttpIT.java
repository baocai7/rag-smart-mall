package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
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
class OwnedFailedMediaDiscoveryHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-discovery";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("owned_failed_media_discovery_it").withUsername("test").withPassword("synthetic-test")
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

    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    @Autowired com.zaxxer.hikari.HikariDataSource pool;
    @MockitoSpyBean com.example.smartmall.file.infrastructure.JdbcFailedProductMediaRepository media;
    final java.util.concurrent.atomic.AtomicBoolean revokeAfterList=new java.util.concurrent.atomic.AtomicBoolean();
    @Test @Timeout(180)
    void discoverActualFailedUploadByHttpThenExplicitlyRecoverWithoutDatabaseIdLookup() throws Exception {
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        String[] users={"media_compensation","media_other","media_customer"};String[] roles={"PRODUCT_OPERATOR","PRODUCT_OPERATOR","CUSTOMER"};
        for(int i=0;i<3;i++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic discovery','ACTIVE')",949001+i,users[i],passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",949001+i,roles[i]);}
        fixture(949101,949001,BUCKET,"PRODUCT_MEDIA","FAILED",false,"application/pdf");fixture(949102,949001,BUCKET,"PRODUCT_MEDIA","FAILED",false,"synthetic-private-mime");
        fixture(949201,949002,BUCKET,"PRODUCT_MEDIA","FAILED",false,"image/png");fixture(949202,949001,"synthetic-other-bucket","PRODUCT_MEDIA","FAILED",false,"image/png");
        fixture(949203,949001,BUCKET,"KNOWLEDGE","FAILED",false,"image/png");fixture(949204,949001,BUCKET,"PRODUCT_MEDIA","FAILED",true,"image/png");fixture(949205,949001,BUCKET,"PRODUCT_MEDIA","DELETED",true,"image/png");fixture(949206,949001,BUCKET,"PRODUCT_MEDIA","UPLOADING",false,"image/png");
        // Tie both visible fixture dates exactly: descending id is the stable secondary order.
        jdbc.update("UPDATE sys_file_object SET created_at='2026-10-25 00:00:00.000' WHERE id IN (949101,949102)");
        jdbc.execute("CREATE TABLE test_media_activation_control (id INT PRIMARY KEY,fail_active BOOLEAN NOT NULL)");jdbc.update("INSERT INTO test_media_activation_control VALUES (1,true)");
        jdbc.execute("""
                CREATE TRIGGER test_media_activation_denial BEFORE UPDATE ON sys_file_object FOR EACH ROW BEGIN
                  IF NEW.created_by=949001 AND NEW.original_name='activation-failure.png' AND NEW.status='ACTIVE' THEN
                    DO SLEEP(4); SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation denial';
                  END IF;
                END
                """);
        String owner=login(),other=loginAccount("media_other"),customer=loginAccount("media_customer");byte[] png=png();var docker=org.testcontainers.DockerClientFactory.instance().client();boolean paused=false;
        doAnswer(inv->{
            Object result=inv.callRealMethod();
            if(revokeAfterList.compareAndSet(true,false)){
                long permission=jdbc.queryForObject("SELECT id FROM sys_permission WHERE permission_code='catalog:manage'",Long.class);
                java.util.concurrent.CompletableFuture.runAsync(()->jdbc.update("UPDATE sys_permission SET permission_code='synthetic-catalog-hidden' WHERE id=?",permission)).get(5,java.util.concurrent.TimeUnit.SECONDS);
            }
            return result;
        }).when(media).findOwnedFailed(anyLong(),anyString(),anyInt(),anyInt());
        try {
            long active=send("baseline-upload",owner,"baseline.png",png,201).path("data").path("fileId").asLong();
            var pending=http.sendAsync(upload(owner,"activation-failure.png",png),HttpResponse.BodyHandlers.ofString());awaitObjectCount(2);docker.pauseContainerCmd(MINIO.getContainerId()).exec();paused=true;verify("actual-upload-orphan-generated",pending.get(20,java.util.concurrent.TimeUnit.SECONDS),500);
            list("anonymous",null,"",401);list("customer-denied",customer,"",403);
            var all=list("owner-list-while-storage-paused",owner,"",200).path("data");assertThat(all.path("total").asLong()).isEqualTo(3);assertThat(all.path("page").asInt()).isEqualTo(1);assertThat(all.path("size").asInt()).isEqualTo(10);assertThat(all.path("items").size()).isEqualTo(3);
            for(var item:all.path("items"))assertThat(item.fieldNames()).toIterable().containsExactlyInAnyOrder("fileId","status","createdAt","sizeBytes","contentType");
            long id=list("discover-id-over-http",owner,"?page=1&size=1",200).path("data").path("items").get(0).path("fileId").asLong();
            assertThat(id).isNotIn(active,949101L,949102L,949201L,949202L,949203L,949204L,949205L,949206L);
            var second=list("stable-tie-page-two",owner,"?page=2&size=1",200).path("data").path("items").get(0);assertThat(second.path("fileId").asText()).isEqualTo("949102");assertThat(second.path("contentType").asText()).isEqualTo("application/octet-stream");
            assertThat(list("stable-tie-page-three",owner,"?page=3&size=1",200).path("data").path("items").get(0).path("fileId").asText()).isEqualTo("949101");
            var otherPage=list("other-operator-own-scope",other,"",200).path("data");assertThat(otherPage.path("total").asLong()).isEqualTo(1);assertThat(otherPage.path("items").get(0).path("fileId").asText()).isEqualTo("949201");
            assertThat(list("past-end-bounded",owner,"?page=200&size=50",200).path("data").path("items").isEmpty()).isTrue();
            for(String q:new String[]{"?creatorId=949002","?status=FAILED","?page=1&page=1","?size=51","?page=201","?page=0","?size=","?%6fwner=949002"})list("invalid-query-"+q,owner,q,400);
            request("recent-listed-is-not-eligible",id,owner,"{\"confirmed\":true}","",409);
            jdbc.update("UPDATE sys_file_object SET created_at=UTC_TIMESTAMP(3)-INTERVAL 6 MINUTE WHERE id=?",id);
            request("listed-file-storage-outage",id,owner,"{\"confirmed\":true}","",503);
            long permission=jdbc.queryForObject("SELECT id FROM sys_permission WHERE permission_code='catalog:manage'",Long.class);jdbc.update("UPDATE sys_permission SET permission_code='synthetic-catalog-hidden' WHERE id=?",permission);
            try {assertThat(rbac.findActiveAuthorization(949001).orElseThrow().permissions()).contains("catalog:manage");list("same-jwt-current-permission-denial",owner,"",403);}finally{jdbc.update("UPDATE sys_permission SET permission_code='catalog:manage' WHERE id=?",permission);}
            revokeAfterList.set(true);
            try {list("permission-revoked-after-owned-failed-list",owner,"",403);}
            finally {jdbc.update("UPDATE sys_permission SET permission_code='catalog:manage' WHERE permission_code='synthetic-catalog-hidden'");}
            try(var a=pool.getConnection();var b=pool.getConnection()){list("warm-auth-db-unavailable",owner,"",503);}
            docker.unpauseContainerCmd(MINIO.getContainerId()).exec();paused=false;
            readBack("discovered-orphan-before-explicit-recovery",row(id),png);
            assertThat(request("recover-http-discovered-id",id,owner,"{\"confirmed\":true}","",200).path("data").path("recoveryState").asText()).isEqualTo("DELETED");missing((String)row(id).get("object_key"));
            var after=list("after-recovery-list-excludes-deleted",owner,"",200).path("data");assertThat(after.path("total").asLong()).isEqualTo(2);assertThat(after.path("items").get(0).path("fileId").asText()).isEqualTo("949102");assertThat(after.path("items").get(1).path("fileId").asText()).isEqualTo("949101");
            assertThat(row(949201).get("status")).isEqualTo("FAILED");readBack("baseline-object-preserved",row(active),png);assertThat(objectCount()).isEqualTo(1);
            observations.add(Map.of("case","final-scoped-facts","scope","internal SQL/storage checks","ownerVisibleFailed",2,"recoveredDeleted",1,"foreignFailedPreserved",true,"storedObjects",1,"idSource","GET failed page1 item; no SQL lookup"));
        } finally {
            if(paused)docker.unpauseContainerCmd(MINIO.getContainerId()).exec();Path output=Path.of("target/gates/owned-failed-media-discovery-http.json");Files.createDirectories(output.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"gate","NOT_EVALUATED","scope","Real owned upload failure -> read-only HTTP discovery -> confirmed recovery. Foreign/filter/pagination metadata is synthetic SQL fixture without stored objects; only actual new orphan is deleted"));
        }
    }
    void fixture(long id,long actor,String bucket,String biz,String status,boolean deleted,String mime){
        String key="product-media/2026/10/00000000-0000-0000-0000-%012d.png".formatted(id);
        jdbc.update("INSERT INTO sys_file_object(id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by,created_at,deleted_at) VALUES (?,?,?,'private-filename-must-not-leak.png',?,69,?,?,?,?,'2026-10-24 00:00:00.000',?)",id,bucket,key,mime,new byte[32],biz,status,actor,deleted?java.time.LocalDateTime.now(java.time.Clock.systemUTC()):null);
    }
    int objectCount()throws Exception {int n=0;for(var o:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){o.get();n++;}return n;}
    void awaitObjectCount(int count)throws Exception {long deadline=System.nanoTime()+Duration.ofSeconds(8).toNanos();while(System.nanoTime()<deadline){if(objectCount()==count)return;Thread.sleep(25);}throw new AssertionError("Expected actual new uploaded object before activation fault");}
    JsonNode list(String name,String token,String query,int expected)throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media/failed"+query)).timeout(Duration.ofSeconds(20));if(token!=null)builder.header("Authorization","Bearer "+token);var response=http.send(builder.GET().build(),HttpResponse.BodyHandlers.ofString());if(expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");assertThat(response.body()).doesNotContain("private-filename-must-not-leak","synthetic-private-mime","synthetic-other-bucket","sha256","objectKey","createdBy");return verify(name,response,expected);
    }
    JsonNode request(String name,long id,String token,String body,String query,int expected)throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/"+id+"/recovery"+query)).timeout(Duration.ofSeconds(20)).header("Content-Type","application/json");if(token!=null)builder.header("Authorization","Bearer "+token);
        var response=http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());if(expected==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return verify(name,response,expected);
    }
    String loginAccount(String account)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();return verify("login-"+account,http.send(request,HttpResponse.BodyHandlers.ofString()),200).path("data").path("accessToken").asText();
    }
    void missing(String key)throws Exception {
        try {minio.statObject(io.minio.StatObjectArgs.builder().bucket(BUCKET).object(key).build());Assertions.fail("Deleted orphan still exists");}
        catch(io.minio.errors.ErrorResponseException e){assertThat(e.errorResponse().code()).isEqualTo("NoSuchKey");}
    }
    Map<String,Object> row(long id){return jdbc.queryForMap("SELECT id,bucket,object_key,original_name,content_type,size_bytes,sha256,status,deleted_at FROM sys_file_object WHERE id=?",id);}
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
