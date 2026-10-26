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
        "smart-mall.infrastructure.minio.read-timeout=5s", "smart-mall.infrastructure.minio.write-timeout=5s",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductMultipartBoundaryHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-multipart-boundary";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("product_multipart_boundary_it").withUsername("test").withPassword("synthetic-test");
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

    static final int FILE_LIMIT = 10 * 1024 * 1024;
    static final int REQUEST_LIMIT = 11 * 1024 * 1024;
    static final String BOUNDARY = "SyntheticMultipartBoundary";
    @Autowired org.springframework.boot.autoconfigure.web.servlet.MultipartProperties limits;
    @Autowired org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext web;

    @Test @Timeout(180)
    void realServletHonorsFileAndRequestLimitsWithoutPersistingRejectedUploads() throws Exception {
        assertThat(limits.getMaxFileSize().toBytes()).isEqualTo(FILE_LIMIT);
        assertThat(limits.getMaxRequestSize().toBytes()).isEqualTo(REQUEST_LIMIT);
        var tomcat=(org.springframework.boot.web.embedded.tomcat.TomcatWebServer)web.getWebServer();
        var protocol=(org.apache.coyote.http11.AbstractHttp11Protocol<?>)tomcat.getTomcat().getConnector().getProtocolHandler();
        assertThat(protocol.getMaxSwallowSize()).isEqualTo(12*1024*1024);
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (944001,'multipart_boundary',?,'Synthetic boundary','ACTIVE')",passwords.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 944001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        String token=login();
        try {
            reject("empty-file",token,new byte[0],null,422,0);
            accept("file-limit-minus-one",token,png(FILE_LIMIT-1),null);
            accept("file-limit-exact",token,png(FILE_LIMIT),null);
            reject("file-limit-plus-one",token,png(FILE_LIMIT+1),null,422,2);
            // The total includes boundaries, headers, and a synthetic text part. No production limit overrides.
            accept("request-limit-exact",token,png(FILE_LIMIT),REQUEST_LIMIT);
            reject("request-limit-plus-one",token,png(FILE_LIMIT),REQUEST_LIMIT+1,422,3);
            reject("oversized-file-and-request",token,png(REQUEST_LIMIT+1),null,422,3);
            assertCounts(3);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product",Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
            observations.add(Map.of("case","final-persistence","scope","internal SQL and recursive object listing; not HTTP","fileRows",3,"activeRows",3,"otherStatusRows",0,"objects",3,"productRows",0,"messageRows",0));
        } finally {
            Path output=Path.of(System.getProperty("smartmall.gate.product-multipart-boundary-output","target/gates/product-multipart-boundary.json"));
            Files.createDirectories(output.toAbsolutePath().getParent());
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"fileLimitBytes",FILE_LIMIT,"requestLimitBytes",REQUEST_LIMIT,"scope","Real embedded servlet/HTTP and isolated MySQL/Redis/MinIO; PNG private ancillary chunk padding with CRC; no production multipart override","gate","NOT_EVALUATED"));
        }
    }

    void reject(String name,String token,byte[] bytes,Integer total,int expected,int count)throws Exception {
        send(name,token,bytes,total,expected);
        assertCounts(count);
    }
    void accept(String name,String token,byte[] bytes,Integer total)throws Exception {
        JsonNode uploaded=send(name,token,bytes,total,201).path("data");
        assertThat(uploaded.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(uploaded.path("sizeBytes").asLong()).isEqualTo(bytes.length);
        assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(bytes));
        var row=jdbc.queryForMap("SELECT bucket,object_key,size_bytes,sha256,status FROM sys_file_object WHERE id=?",uploaded.path("fileId").asLong());
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat(((Number)row.get("size_bytes")).longValue()).isEqualTo(bytes.length);
        assertThat(java.util.HexFormat.of().formatHex((byte[])row.get("sha256"))).isEqualTo(hash(bytes));
        try(var stored=minio.getObject(io.minio.GetObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build())) {
            byte[] actual=stored.readAllBytes();assertThat(actual).isEqualTo(bytes);
            observations.add(Map.of("case",name+"-storage-readback","status",200,"bytes",actual.length,"sha256",hash(actual),"scope","direct synthetic MinIO GET, not application HTTP"));
        }
    }
    void assertCounts(int count)throws Exception {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(count);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status<>'ACTIVE'",Integer.class)).isZero();
        int objects=0;for(var result:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){result.get();objects++;}
        assertThat(objects).isEqualTo(count);
    }
    byte[] png(int length)throws Exception {
        var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);
        image.setRGB(0,0,0x336699);var small=new java.io.ByteArrayOutputStream();
        assertThat(javax.imageio.ImageIO.write(image,"png",small)).isTrue();byte[] original=small.toByteArray();
        int padding=length-original.length-12;assertThat(padding).isGreaterThanOrEqualTo(0);
        var output=new java.io.ByteArrayOutputStream(length);output.write(original,0,original.length-12);
        var chunk=new java.io.DataOutputStream(output);chunk.writeInt(padding);
        byte[] type="paDd".getBytes(java.nio.charset.StandardCharsets.US_ASCII),data=new byte[padding];
        chunk.write(type);chunk.write(data);var crc=new java.util.zip.CRC32();crc.update(type);crc.update(data);chunk.writeInt((int)crc.getValue());
        output.write(original,original.length-12,12);byte[] result=output.toByteArray();assertThat(result).hasSize(length);
        var decoded=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(result));assertThat(decoded.getWidth()).isEqualTo(1);assertThat(decoded.getHeight()).isEqualTo(1);
        return result;
    }
    byte[] multipart(byte[] file,Integer requestedTotal)throws Exception {
        var output=new java.io.ByteArrayOutputStream();
        output.write(("--"+BOUNDARY+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"boundary.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));output.write(file);
        byte[] tail=("\r\n--"+BOUNDARY+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(requestedTotal!=null){
            output.write(("\r\n--"+BOUNDARY+"\r\nContent-Disposition: form-data; name=\"padding\"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            int padding=requestedTotal-output.size()-tail.length;assertThat(padding).isGreaterThanOrEqualTo(0);
            byte[] data=new byte[padding];Arrays.fill(data,(byte)'a');output.write(data);
        }
        output.write(tail);return output.toByteArray();
    }
    JsonNode send(String name,String token,byte[] file,Integer total,int expected)throws Exception {
        byte[] body=multipart(file,total);
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media"))
                .timeout(Duration.ofSeconds(30)).header("Authorization","Bearer "+token)
                .header("Content-Type","multipart/form-data; boundary="+BOUNDARY).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());
        var json=JSON.readTree(response.body());
        observations.add(Map.of("case",name,"status",response.statusCode(),"fileBytes",file.length,"requestBytes",body.length,"errorCode",json.path("code").asText()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);
        assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","java.io.","org.apache.");
        if(expected==422){assertThat(json.path("code").asText()).isEqualTo("ERR-007");assertThat(json.path("data").isMissingNode()||json.path("data").isNull()).isTrue();}
        return json;
    }
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
    String login()throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","multipart_boundary","password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body()).path("data").path("accessToken").asText();
    }
}
