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
class ProductMediaFormatsHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-formats";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("product_media_formats_it").withUsername("test").withPassword("synthetic-test");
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

    record Sample(String name,String filename,String mime,String declaredMime,byte[] bytes) {}

    @Test @Timeout(150)
    void syntheticRealFormatsAreStoredExactlyAndSignatureMismatchesHaveNoPersistence() throws Exception {
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (945001,'media_formats',?,'Synthetic formats','ACTIVE')",passwords.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 945001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        String token=login();
        var jpeg=com.example.smartmall.test.SyntheticProductMediaFormats.jpeg();
        var webp=com.example.smartmall.test.SyntheticProductMediaFormats.webp();
        var pdf=com.example.smartmall.test.SyntheticProductMediaFormats.pdf();
        var mp4=com.example.smartmall.test.SyntheticProductMediaFormats.mp4();
        var samples=List.of(new Sample("jpeg-jpg","fixture.jpg","image/jpeg","image/jpeg",jpeg),
                new Sample("jpeg-normalized","fixture.JPEG","image/jpeg","IMAGE/JPEG; charset=binary",jpeg),
                new Sample("webp","fixture.webp","image/webp","image/webp",webp),
                new Sample("pdf","fixture.pdf","application/pdf","application/pdf",pdf),
                new Sample("mp4","fixture.mp4","video/mp4","video/mp4",mp4));
        try {
            for(var sample:samples)accept(sample,token);
            assertCounts(5);
            // Each distinctive format, independent of the already covered PNG size/auth contracts.
            var unique=List.of(samples.get(0),samples.get(2),samples.get(3),samples.get(4));
            for(int i=0;i<unique.size();i++) {
                var sample=unique.get(i);byte[] corrupt=sample.bytes().clone();Arrays.fill(corrupt,0,Math.min(16,corrupt.length),(byte)0);
                reject(sample.name()+"-unrecognized-header",sample.filename(),sample.declaredMime(),corrupt,token);
                reject(sample.name()+"-declared-mime-mismatch",sample.filename(),"application/octet-stream",sample.bytes(),token);
                reject(sample.name()+"-other-recognized-format",sample.filename(),sample.declaredMime(),unique.get((i+1)%unique.size()).bytes(),token);
            }
            assertCounts(5);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product",Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isZero();
            observations.add(Map.of("case","final-persistence","scope","internal SQL/list, not application HTTP","activeFiles",5,"storedObjects",5,"nonActiveFiles",0,"products",0,"messages",0,"indexJobs",0));
        } finally {
            Path output=Path.of(System.getProperty("smartmall.gate.product-media-formats-output","target/gates/product-media-formats.json"));Files.createDirectories(output.toAbsolutePath().getParent());
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"scope","Actual login/servlet/multipart/MySQL/Redis/MinIO; owned JPEG/PDF generated+decoded in Java, WebP/MP4 generated+decoded offline and embedded in Java","limitations","Signature contract and exact storage only, not full content validation, malware scanning, type exhaustiveness, format attachment/publication, provider, UI or system acceptance","gate","NOT_EVALUATED"));
        }
    }
    void accept(Sample sample,String token)throws Exception {
        var uploaded=send(sample.name()+"-accepted",sample.filename(),sample.declaredMime(),sample.bytes(),token,201).path("data");
        assertThat(uploaded.path("status").asText()).isEqualTo("ACTIVE");assertThat(uploaded.path("contentType").asText()).isEqualTo(sample.mime());
        assertThat(uploaded.path("originalName").asText()).isEqualTo(sample.filename());assertThat(uploaded.path("sizeBytes").asLong()).isEqualTo(sample.bytes().length);assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(sample.bytes()));
        var row=jdbc.queryForMap("SELECT bucket,object_key,original_name,content_type,size_bytes,sha256,status,created_by FROM sys_file_object WHERE id=?",uploaded.path("fileId").asLong());
        assertThat(row.get("original_name")).isEqualTo(sample.filename());assertThat(row.get("status")).isEqualTo("ACTIVE");assertThat(row.get("content_type")).isEqualTo(sample.mime());assertThat(((Number)row.get("created_by")).longValue()).isEqualTo(945001L);
        assertThat(((Number)row.get("size_bytes")).longValue()).isEqualTo(sample.bytes().length);assertThat(java.util.HexFormat.of().formatHex((byte[])row.get("sha256"))).isEqualTo(hash(sample.bytes()));
        assertThat((String)row.get("object_key")).endsWith(sample.filename().substring(sample.filename().lastIndexOf('.')).toLowerCase(Locale.ROOT));
        var stat=minio.statObject(io.minio.StatObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build());assertThat(stat.contentType()).isEqualTo(sample.mime());assertThat(stat.size()).isEqualTo(sample.bytes().length);
        try(var stream=minio.getObject(io.minio.GetObjectArgs.builder().bucket((String)row.get("bucket")).object((String)row.get("object_key")).build())) {
            byte[] actual=stream.readAllBytes();assertThat(actual).isEqualTo(sample.bytes());observations.add(Map.of("case",sample.name()+"-storage-get","scope","direct synthetic MinIO GET, not application HTTP","status",200,"sizeBytes",actual.length,"sha256",hash(actual),"contentType",stat.contentType()));
        }
    }
    void reject(String name,String filename,String mime,byte[] bytes,String token)throws Exception {
        var error=send(name,filename,mime,bytes,token,422);assertThat(error.path("code").asText()).isEqualTo("ERR-007");assertCounts(5);
    }
    void assertCounts(int expected)throws Exception {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isEqualTo(expected);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status<>'ACTIVE'",Integer.class)).isZero();
        int count=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).recursive(true).build())){assertThat(object.get().isDir()).isFalse();count++;}assertThat(count).isEqualTo(expected);
    }
    JsonNode send(String name,String filename,String mime,byte[] bytes,String token,int expected)throws Exception {
        String boundary="SyntheticFormatsBoundary";var out=new java.io.ByteArrayOutputStream();out.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));out.write(bytes);out.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Content-Type","multipart/form-data; boundary="+boundary).header("Authorization","Bearer "+token).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());var json=JSON.readTree(response.body());observations.add(Map.of("case",name,"status",response.statusCode(),"errorCode",json.path("code").asText(),"sizeBytes",bytes.length));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","java.io.");return json;
    }
    String login()throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","media_formats","password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return JSON.readTree(response.body()).path("data").path("accessToken").asText();
    }
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
}
