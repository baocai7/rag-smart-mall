package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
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
class ProductMediaJourneyHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String ACCESS="synthetic-media-access",SECRET="synthetic-media-secret",BUCKET="synthetic-media-journey";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("product_media_journey_it").withUsername("test").withPassword("synthetic-test");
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

    @Test @Timeout(150)
    void productAndPrivateMediaAreCreatedThroughHttpAndPublicationControlsNewPublicUrls() throws Exception {
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        String[] roles={"PRODUCT_OPERATOR","CUSTOMER","CUSTOMER_SERVICE"};
        for(int n=1;n<=3;n++) {
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic media journey','ACTIVE')",942000+n,"media_journey_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",942000+n,roles[n-1]);
        }
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (942101,'MEDIA-JOURNEY-C','Synthetic leaf')");
        String operator=login(1),customer=login(2),support=login(3);byte[] png=png();
        Map<String,Object> create=Map.of("productNo","MEDIA-JOURNEY-P1","categoryId",942101,"title","Synthetic media product","description","Synthetic plain text","servicePolicy","Synthetic policy");
        json("create-anonymous","POST","/admin/products",null,create,401);json("create-customer-denied","POST","/admin/products",customer,create,403);
        var product=json("create-draft-through-http","POST","/admin/products",operator,create,201);String id=product.path("id").asText();assertThat(product.path("status").asText()).isEqualTo("DRAFT");assertThat(product.path("mysqlVersion").asLong()).isZero();
        json("duplicate-number-conflict","POST","/admin/products",operator,create,409);
        json("draft-not-public","GET","/products/"+id,null,null,404);
        upload("upload-anonymous",null,"cover.png","image/png",png,401);upload("upload-customer-denied",customer,"cover.png","image/png",png,403);upload("upload-support-denied",support,"cover.png","image/png",png,403);
        upload("mime-extension-mismatch",operator,"cover.jpg","image/png",png,422);upload("invalid-content-signature",operator,"cover.png","image/png","not-a-png".getBytes(java.nio.charset.StandardCharsets.UTF_8),422);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object",Integer.class)).isZero();
        var docker=org.testcontainers.DockerClientFactory.instance().client();docker.pauseContainerCmd(MINIO.getContainerId()).exec();
        try {upload("storage-outage-is-503",operator,"cover.png","image/png",png,503);}finally {docker.unpauseContainerCmd(MINIO.getContainerId()).exec();}
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(1);
        assertThat(minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build()).iterator().hasNext()).isFalse();
        var uploaded=upload("storage-recovered-upload-active",operator,"cover.png","image/png",png,201);String file=uploaded.path("fileId").asText();
        assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(png));assertThat(uploaded.path("sizeBytes").asLong()).isEqualTo(png.length);assertThat(uploaded.path("status").asText()).isEqualTo("ACTIVE");
        file("active-but-unbound-is-not-previewable","/admin/files/"+file+"/content",operator,404);
        Map<String,Object> media=Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"altText","Synthetic cover","productVersion",0);
        json("binding-customer-denied","POST","/admin/products/"+id+"/media",customer,media,403);
        var bound=json("bind-real-upload-as-main","POST","/admin/products/"+id+"/media",operator,media,201);assertThat(bound.path("mysqlVersion").asLong()).isEqualTo(1);assertThat(bound.path("media").get(0).path("fileId").asText()).isEqualTo(file);
        json("stale-media-version-conflict","POST","/admin/products/"+id+"/media",operator,media,409);
        var duplicate=new HashMap<>(media);duplicate.put("productVersion",1);json("duplicate-file-binding-conflict","POST","/admin/products/"+id+"/media",operator,duplicate,409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product_media WHERE product_id=?",Integer.class,Long.parseLong(id))).isEqualTo(1);
        file("managed-preview-needs-auth","/admin/files/"+file+"/content",null,401);file("managed-preview-customer-denied","/admin/files/"+file+"/content",customer,403);
        var managed=file("managed-preview-real-bytes","/admin/files/"+file+"/content",operator,307);signedBytes("managed-signed-object",managed,png);
        file("draft-media-not-public","/files/"+file+"/content",null,404);
        Map<String,Object> sku=Map.of("skuCode","MEDIA-JOURNEY-S1","specs",List.of(),"salePrice","99.00","marketPrice","109.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1);
        var withSku=json("create-sku-through-http","POST","/admin/products/"+id+"/skus",operator,sku,201);assertThat(withSku.path("mysqlVersion").asLong()).isEqualTo(2);assertThat(withSku.path("skus").size()).isEqualTo(1);
        var pending=json("submit-for-review","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","PENDING_REVIEW","version",2),200);assertThat(pending.path("product").path("status").asText()).isEqualTo("PENDING_REVIEW");
        file("review-media-still-not-public","/files/"+file+"/content",null,404);
        json("publish-stale-version-conflict","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","ON_SALE","version",2),409);
        var published=json("publish-with-real-main-image-and-sku","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","ON_SALE","version",3),200);assertThat(published.path("product").path("mysqlVersion").asLong()).isEqualTo(4);
        var detail=json("public-product-real-media-link","GET","/products/"+id,null,null,200);assertThat(detail.path("images").get(0).asText()).isEqualTo("/api/v1/files/"+file+"/content");assertThat(detail.path("skus").get(0).path("price").asText()).isEqualTo("99.00");
        var publicUrl=file("on-sale-public-file-redirect","/files/"+file+"/content",null,307);signedBytes("public-signed-object",publicUrl,png);
        json("take-off-sale","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","OFF_SALE","version",4),200);
        json("off-sale-product-not-public","GET","/products/"+id,null,null,404);file("off-sale-new-public-url-denied","/files/"+file+"/content",null,404);
        signedBytes("previously-issued-url-remains-valid-within-ttl",publicUrl,png);
        file("off-sale-managed-preview-remains-authorized","/admin/files/"+file+"/content",operator,307);
        var finalDetail=json("final-managed-product","GET","/admin/products/"+id,operator,null,200);assertThat(finalDetail.path("status").asText()).isEqualTo("OFF_SALE");assertThat(finalDetail.path("mysqlVersion").asLong()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product WHERE product_no='MEDIA-JOURNEY-P1'",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='FAILED'",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND aggregate_id=?",Integer.class,Long.parseLong(id))).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job",Integer.class)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        int objects=0;for(var object:minio.listObjects(io.minio.ListObjectsArgs.builder().bucket(BUCKET).build())){object.get();objects++;}assertThat(objects).isEqualTo(1);
        Path output=Path.of(System.getProperty("smartmall.gate.product-media-journey-output","target/gates/product-media-journey.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"facts",Map.of("productRows",1,"activeFileRows",1,"failedFileRows",1,"mediaLinks",1,"skuRows",1,"storedObjects",1,"outboxRows",3,"finalProductVersion",5,"pngSha256",hash(png),"previouslySignedUrlStillValid",true),"scope","Actual login/HTTP/multipart/MySQL/Redis/MinIO; product/media/SKU/status mutations all through API, only category/identity/bucket seeded","limitations","Synthetic PNG and isolated storage, no ES/Embedding/index worker, no formal data/provider, multi-process cleanup, expiry waiting, UI or full system acceptance; signed URLs are not revoked by off-sale until expiry"));
    }
    byte[] png()throws Exception {var image=new java.awt.image.BufferedImage(1,1,java.awt.image.BufferedImage.TYPE_INT_RGB);image.setRGB(0,0,0x336699);var bytes=new java.io.ByteArrayOutputStream();assertThat(javax.imageio.ImageIO.write(image,"png",bytes)).isTrue();return bytes.toByteArray();}
    String hash(byte[] bytes)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
    String login(int n)throws Exception {return json("login-"+n,"POST","/auth/login",null,Map.of("account","media_journey_"+n,"password",PASSWORD),200).path("accessToken").asText();}
    JsonNode json(String name,String method,String path,String token,Object body,int expected)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));if(token!=null)req.header("Authorization","Bearer "+token);if(body!=null)req.header("Content-Type","application/json");
        var response=http.send(req.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"objectKey","jdbc:","private-key","password_hash");return JSON.readTree(response.body()).path("data");
    }
    JsonNode upload(String name,String token,String filename,String mime,byte[] bytes,int expected)throws Exception {
        String boundary="SyntheticMediaJourneyBoundary";var data=new java.io.ByteArrayOutputStream();data.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+filename+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));data.write(bytes);data.write(("\r\n--"+boundary+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/files/product-media")).timeout(Duration.ofSeconds(20)).header("Content-Type","multipart/form-data; boundary="+boundary);if(token!=null)req.header("Authorization","Bearer "+token);
        var response=http.send(req.POST(HttpRequest.BodyPublishers.ofByteArray(data.toByteArray())).build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);assertThat(response.body()).doesNotContain(ACCESS,SECRET,BUCKET,"jdbc:","objectKey");return JSON.readTree(response.body()).path("data");
    }
    HttpResponse<byte[]> file(String name,String path,String token,int expected)throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));if(token!=null)req.header("Authorization","Bearer "+token);
        var response=http.send(req.GET().build(),HttpResponse.BodyHandlers.ofByteArray());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(expected);if(expected==307)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return response;
    }
    void signedBytes(String name,HttpResponse<byte[]> redirect,byte[] expected)throws Exception {
        URI uri=URI.create(redirect.headers().firstValue("Location").orElseThrow());assertThat(uri.getHost()).isEqualTo(MINIO.getHost());assertThat(uri.getPort()).isEqualTo(MINIO.getMappedPort(9000));
        var response=http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());observations.add(Map.of("case",name,"status",response.statusCode(),"scope","synthetic MinIO signed GET; no URL recorded"));assertThat(response.statusCode()).as(name).isEqualTo(200);assertThat(response.body()).isEqualTo(expected);
    }
}
