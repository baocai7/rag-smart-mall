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
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.deployment.elasticsearch-index-prefix=creation-search-http-it",
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2", "smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.max-retries=0",
        "smart-mall.embedding.request-timeout=2s", "spring.elasticsearch.socket-timeout=3s", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductCreationSearchHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final java.util.concurrent.atomic.AtomicInteger MODEL_CALLS=new java.util.concurrent.atomic.AtomicInteger();
    static final java.util.concurrent.ExecutorService MODEL_THREADS=java.util.concurrent.Executors.newCachedThreadPool();
    static final com.sun.net.httpserver.HttpServer MODEL=model();
    static final String PASSWORD = "SyntheticDashboard123!";
    static final String ACCESS="synthetic-created-search-access",SECRET="synthetic-created-search-secret",BUCKET="synthetic-created-search";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(name->false)
            .withDatabaseName("product_creation_search_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> MINIO=new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
            .withImagePullPolicy(name->false).withEnv("MINIO_ROOT_USER",ACCESS).withEnv("MINIO_ROOT_PASSWORD",SECRET).withCommand("server","/data").withExposedPorts(9000)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/minio/health/ready").forStatusCode(200));
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withImagePullPolicy(name->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(org.testcontainers.containers.wait.strategy.Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.infrastructure.minio.endpoint",()->"http://"+MINIO.getHost()+":"+MINIO.getMappedPort(9000));
        r.add("smart-mall.infrastructure.minio.access-key",()->ACCESS);r.add("smart-mall.infrastructure.minio.secret-key",()->SECRET);r.add("smart-mall.infrastructure.minio.bucket",()->BUCKET);
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired io.minio.MinioClient minio;
    @Autowired com.example.smartmall.search.application.ProductOutboxLeaseService leases;
    @Autowired com.example.smartmall.search.application.ProductOutboxWorkerService worker;
    @Autowired com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner indexes;
    @Autowired co.elastic.clients.elasticsearch.ElasticsearchClient es;
    @Autowired com.example.smartmall.shared.model.ModelCallBudgetStatusPort budget;


    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();
    final List<Map<String,Object>> projections=new ArrayList<>();
    @AfterAll static void closeModel(){MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    @Test @Timeout(180)
    void actualCreatedProductMediaAndSkuReachVerifiedSearchAliasAndOffSaleFiltering()throws Exception {
        minio.makeBucket(io.minio.MakeBucketArgs.builder().bucket(BUCKET).build());
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (943001,'media_journey_1',?,'Synthetic created search','ACTIVE')",passwords.encode(PASSWORD));
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 943001,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (943101,'CREATED-SEARCH-C','Synthetic leaf')");
        String operator=login(1);byte[] png=png();
        var product=json("create-product-through-http","POST","/admin/products",operator,Map.of("productNo","CREATED-SEARCH-P1","categoryId",943101,"title","CreatedSearch synthetic headphones","description","Synthetic searchable text","servicePolicy","Synthetic policy"),201);String id=product.path("id").asText();
        var uploaded=upload("real-multipart-cover-upload",operator,"cover.png","image/png",png,201);String file=uploaded.path("fileId").asText();assertThat(uploaded.path("sha256").asText()).isEqualTo(hash(png));
        var media=json("bind-uploaded-main-image","POST","/admin/products/"+id+"/media",operator,Map.of("fileId",file,"mediaType","IMAGE","main",true,"sort",0,"productVersion",0),201);assertThat(media.path("mysqlVersion").asLong()).isEqualTo(1);
        var sku=json("create-sku-through-http","POST","/admin/products/"+id+"/skus",operator,Map.of("skuCode","CREATED-SEARCH-S1","specs",List.of(),"salePrice","99.00","weightGrams",100,"enabled",true,"sort",0,"productVersion",1),201);assertThat(sku.path("mysqlVersion").asLong()).isEqualTo(2);String skuId=sku.path("skus").get(0).path("id").asText();
        json("submit-created-product-for-review","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","PENDING_REVIEW","version",2),200);
        search("no-alias-before-projection",503);
        project("review-tombstone",id,3,0);assertThat(source(id).get("status")).isEqualTo("OFF_SALE");
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isFalse();search("review-worker-did-not-publish-alias",503);
        json("publish-created-product","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","ON_SALE","version",3),200);
        search("mysql-on-sale-without-published-alias",503);
        project("on-sale-full-document",id,4,1);var indexed=source(id);assertThat(indexed.get("productNo")).isEqualTo("CREATED-SEARCH-P1");assertThat(indexed.get("title")).isEqualTo("CreatedSearch synthetic headphones");assertThat(indexed.get("status")).isEqualTo("ON_SALE");
        assertThat(new java.math.BigDecimal(indexed.get("priceMin").toString())).isEqualByComparingTo("99.00");
        assertThat((List<?>)indexed.get("embedding")).hasSize(2);assertThat(((List<?>)indexed.get("skuSummaries"))).hasSize(1);assertThat(((Map<?,?>)((List<?>)indexed.get("skuSummaries")).getFirst()).get("skuId")).isEqualTo(skuId);
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isFalse();search("complete-worker-snapshot-still-no-read-alias",503);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status<>'PUBLISHED'",Integer.class)).isZero();
        // Explicit isolated deployment fixture after read-back, not automatic scheduler publication.
        indexes.switchReadAlias(null);
        var found=search("created-product-search-visible",200);assertThat(found.path("items").size()).isEqualTo(1);var card=found.path("items").get(0);assertThat(card.path("id").asText()).isEqualTo(id);assertThat(card.path("defaultSkuId").asText()).isEmpty();assertThat(card.path("stockAvailable").asBoolean()).isFalse();assertThat(card.path("price").asText()).isEqualTo("99.00");assertThat(card.path("cover").asText()).isEqualTo("/api/v1/files/"+file+"/content");
        var cover=file("search-card-real-media-redirect","/files/"+file+"/content",null,307);signedBytes("search-card-signed-image-bytes",cover,png);
        var publicDetail=json("current-public-detail","GET","/products/"+id,null,null,200);assertThat(publicDetail.path("skus").get(0).path("id").asText()).isEqualTo(skuId);
        json("take-created-product-off-sale","PATCH","/admin/products/"+id+"/status",operator,Map.of("status","OFF_SALE","version",4),200);
        assertThat(source(id).get("status")).isEqualTo("ON_SALE");var stale=search("off-sale-hidden-before-es-catches-up",200);assertThat(stale.path("items").size()).isZero();assertThat(stale.path("indexStale").asBoolean()).isTrue();
        file("new-public-cover-denied-immediately","/files/"+file+"/content",null,404);
        project("off-sale-tombstone",id,5,1);assertThat(source(id).get("status")).isEqualTo("OFF_SALE");assertThat(search("off-sale-alias-result-empty",200).path("total").asLong()).isZero();
        var detail=json("final-admin-product-state","GET","/admin/products/"+id,operator,null,200);assertThat(detail.path("status").asText()).isEqualTo("OFF_SALE");assertThat(detail.path("esVersion").asLong()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status='PUBLISHED'",Integer.class)).isEqualTo(3);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='SUCCEEDED'",Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product_media WHERE product_id=?",Integer.class,Long.parseLong(id))).isEqualTo(1);
        assertThat(budget.snapshot().embeddingUsed()).isEqualTo(1);assertThat(budget.snapshot().chatUsed()).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.product-creation-search-output","target/gates/product-creation-search.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"projections",projections,"facts",Map.of("finalMysqlVersion",5,"finalSearchVersion",5,"publishedOutbox",3,"succeededIndexJobs",3,"embeddingHttpCalls",MODEL_CALLS.get(),"embeddingBudgetUsed",1,"chatBudgetUsed",0,"offSaleFilteredBeforeProjection",true,"uploadedMediaActive",1,"aliasPublication","EXPLICIT_ISOLATED_FIXTURE"),"scope","Actual login/product/media/SKU/status/search/file HTTP, production lease/worker/assembler, local synthetic Embedding HTTP, real MySQL/Redis/MinIO/ES-IK","limitations","Worker and alias publication explicitly invoked; synthetic 2D vector and namespace, no production provider/formal data, semantic ranking quality, UI or scheduler/multi-process acceptance"));
    }
    void project(String phase,String id,int version,int expectedModelCalls)throws Exception {
        var claims=leases.claim("created-search-worker",10);assertThat(claims).hasSize(1);
        for(var claim:claims)assertThat(worker.process(claim,"created-search-worker").status()).isEqualTo(com.example.smartmall.search.application.ProductOutboxWorkerService.Status.CONFIRMED);
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Long.class,Long.parseLong(id))).isEqualTo((long)version);assertThat(((Number)source(id).get("version")).longValue()).isEqualTo(version);assertThat(MODEL_CALLS.get()).isEqualTo(expectedModelCalls);
        projections.add(Map.of("phase",phase,"version",version,"embeddingHttpCalls",MODEL_CALLS.get(),"processedClaims",claims.size()));
    }
    Map<String,Object> source(String id)throws Exception{return es.get(r->r.index(indexes.configuredContract().physicalIndexName()).id(id),Map.class).source();}
    JsonNode search(String name,int expected)throws Exception {return json(name,"GET","/search/products?q=CreatedSearch&mode=bm25",null,null,expected);}
    private static com.sun.net.httpserver.HttpServer model() {
        try {
            var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
            server.createContext("/v1/embeddings",exchange->{try(exchange){MODEL_CALLS.incrementAndGet();var input=JSON.readTree(exchange.getRequestBody()).path("input");var items=new ArrayList<Map<String,Object>>();for(int n=0;n<input.size();n++)items.add(Map.of("index",n,"embedding",List.of(0.9,0.1)));byte[] bytes=JSON.writeValueAsBytes(Map.of("data",items));exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);}});server.start();return server;
        } catch(Exception ex){throw new ExceptionInInitializerError(ex);}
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
