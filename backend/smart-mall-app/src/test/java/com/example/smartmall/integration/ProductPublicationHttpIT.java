package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.search.application.ProductOutboxLeaseService;
import com.example.smartmall.search.application.ProductOutboxWorkerService;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.test.TestAccessTokens;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.testcontainers.containers.*;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real HTTP/JWT/MySQL/Redis/ES and local synthetic embedding HTTP; production worker invoked explicitly. */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=publication-http-it",
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2", "smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.max-retries=0",
        "smart-mall.embedding.request-timeout=2s", "spring.elasticsearch.socket-timeout=1s",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class ProductPublicationHttpIT {
    private static final long OPERATOR=923001,CUSTOMER=923002,CATEGORY=923003,PRODUCT=923004,SKU=923005,FILE=923006;
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final AtomicInteger EMBEDDING_CALLS=new AtomicInteger();
    private static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();
    private static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("smart_mall_publication_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApplicationContext context;
    @Autowired ProductOutboxLeaseService leases;
    @Autowired ProductOutboxWorkerService worker;
    @Autowired ProductSearchIndexProvisioner indexes;
    @Autowired ElasticsearchClient es;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();
    String operator,customer;
    @AfterAll static void closeModel(){MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    @Test @Timeout(120)
    void publishesCurrentCatalogThenHidesOffSaleAndRecoversProjectionAfterEsOutage()throws Exception{
        fixtures();
        change("anonymous-status-denied","PENDING_REVIEW",0,null,401);
        change("customer-status-denied","PENDING_REVIEW",0,customer,403);
        change("submit-review","PENDING_REVIEW",0,operator,200);
        change("stale-version-denied","ON_SALE",0,operator,409);
        change("on-sale","ON_SALE",1,operator,200);
        json("mysql-detail-before-index","GET","/products/"+PRODUCT,null,null,200);
        json("missing-alias-search-unavailable","GET","/search/products?q=Publication&mode=bm25",null,null,503);
        var first=leases.claim("publication-worker",10);assertThat(first).hasSize(2);
        for(var claim:first)assertThat(worker.process(claim,"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        assertThat(version("search_version")).isEqualTo(2);
        String physical=indexes.configuredContract().physicalIndexName();
        var source=es.get(r->r.index(physical).id(Long.toString(PRODUCT)),Map.class).source();
        assertThat(source.get("status")).isEqualTo("ON_SALE");assertThat(((Number)source.get("version")).longValue()).isEqualTo(2);
        assertThat(EMBEDDING_CALLS.get()).isPositive();
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isFalse();
        json("worker-did-not-publish-alias","GET","/search/products?q=Publication&mode=bm25",null,null,503);
        // Deployment action is explicit and follows read-back of the complete synthetic snapshot.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status<>'PUBLISHED'",Integer.class)).isZero();
        indexes.switchReadAlias(null);
        var found=search("published-search");assertThat(found.path("items").size()).isEqualTo(1);
        assertThat(found.path("items").get(0).path("id").asText()).isEqualTo(Long.toString(PRODUCT));
        change("off-sale","OFF_SALE",2,operator,200);
        json("off-sale-detail-hidden","GET","/products/"+PRODUCT,null,null,404);
        var lag=search("stale-index-cannot-expose-off-sale");assertThat(lag.path("items").size()).isZero();assertThat(lag.path("indexStale").asBoolean()).isTrue();
        int before=EMBEDDING_CALLS.get();
        for(var claim:leases.claim("publication-worker",10))assertThat(worker.process(claim,"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        assertThat(EMBEDDING_CALLS.get()).isEqualTo(before);
        assertThat(version("search_version")).isEqualTo(3);
        assertThat(search("off-sale-search-empty").path("total").asLong()).isZero();
        change("republish-without-review-denied","ON_SALE",3,operator,422);
        change("republish-review","PENDING_REVIEW",3,operator,200);
        for(var claim:leases.claim("publication-worker",10))assertThat(worker.process(claim,"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        assertThat(version("search_version")).isEqualTo(4);
        assertThat(EMBEDDING_CALLS.get()).isEqualTo(before);
        change("republish","ON_SALE",4,operator,200);
        var interrupted=leases.claim("publication-worker",10);assertThat(interrupted).hasSize(1);
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        try{
            var outcome=worker.process(interrupted.getFirst(),"publication-worker");
            assertThat(outcome.status()).isEqualTo(ProductOutboxWorkerService.Status.FAILURE_RECORDED);
            assertThat(outcome.failure().name()).isEqualTo("INDEX_UNAVAILABLE");
            json("es-outage-search-fails-closed","GET","/search/products?q=Publication&mode=bm25",null,null,503);
            json("es-outage-mysql-detail-available","GET","/products/"+PRODUCT,null,null,200);
        }finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        assertThat(version("search_version")).isEqualTo(4);
        long event=interrupted.getFirst().outboxId();long job=interrupted.getFirst().jobId();
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id=?",String.class,event)).isEqualTo("RETRY_WAIT");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id=?",Integer.class,event)).isEqualTo(1);
        assertThat(leases.claim("publication-worker",10)).isEmpty();
        // Advance only synthetic retry timestamps, preserving the real claim/fencing transitions.
        jdbc.update("UPDATE ops_outbox_event SET next_attempt_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=?",event);
        jdbc.update("UPDATE ops_index_job SET next_retry_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=?",job);
        var retry=leases.claim("publication-worker",10);assertThat(retry).hasSize(1);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->leases.heartbeat(interrupted.getFirst(),"publication-worker")).isInstanceOf(IllegalStateException.class);
        assertThat(worker.process(retry.getFirst(),"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        assertThat(version("search_version")).isEqualTo(5);assertThat(version("version")).isEqualTo(5);
        var finalSearch=search("recovered-search");assertThat(finalSearch.path("items").size()).isEqualTo(1);
        assertThat(finalSearch.path("items").get(0).path("id").asText()).isEqualTo(Long.toString(PRODUCT));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status<>'PUBLISHED'",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status='PUBLISHED'",Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("SUCCEEDED");
        var finalSource=es.get(r->r.index(physical).id(Long.toString(PRODUCT)),Map.class).source();
        assertThat(finalSource.get("status")).isEqualTo("ON_SALE");
        assertThat(((Number)finalSource.get("version")).longValue()).isEqualTo(5);
        Path output=Path.of("target/gates/product-publication-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Actual product status HTTP/JWT/MySQL outbox, production indexing worker, real ES/IK and local synthetic embedding HTTP",
                "limitations","Prepared synthetic draft/SKU/media metadata; alias publication and worker execution explicit. No real model, media upload/download, formal index or production capacity claim",
                "requests",observations,"facts",Map.of("mysqlVersion",5,"searchVersion",5,"publishedOutbox",5,"retryCount",1,"oldLeaseRejected",true,"offSaleFilteredBeforeProjection",true,"embeddingHttpCalls",EMBEDDING_CALLS.get())));
    }
    private long version(String column){return jdbc.queryForObject("SELECT "+column+" FROM mall_product WHERE id=?",Long.class,PRODUCT);}
    private JsonNode search(String name)throws Exception{return json(name,"GET","/search/products?q=Publication&mode=bm25",null,null,200);}
    private void change(String name,String status,int version,String token,int expected)throws Exception{json(name,"PATCH","/admin/products/"+PRODUCT+"/status",token,Map.of("status",status,"version",version),expected);}
    private JsonNode json(String name,String method,String path,String token,Object body,int status)throws Exception{
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));
        if(token!=null)b.header("Authorization",token);if(body!=null)b.header("Content-Type","application/json");
        var response=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(status);
        var root=JSON.readTree(response.body());assertThat(root.path("code").asText()).isEqualTo(status<400?"0":Map.of(401,"ERR-004",403,"ERR-003",404,"ERR-005",409,"ERR-006",422,"ERR-007",503,"ERR-009").get(status));return root.path("data");
    }
    private void fixtures(){
        jdbc.update("INSERT INTO sys_user (id,username,password_hash,nickname,status) VALUES (?,'publication_operator','unused','Synthetic operator','ACTIVE'),(?,'publication_customer','unused','Synthetic customer','ACTIVE')",OPERATOR,CUSTOMER);
        jdbc.update("INSERT INTO sys_user_role (user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",OPERATOR);
        jdbc.update("INSERT INTO sys_user_role (user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER'",CUSTOMER);
        operator=TestAccessTokens.bearerWithoutRoleClaims(context,OPERATOR);customer=TestAccessTokens.bearerWithoutRoleClaims(context,CUSTOMER);
        jdbc.update("INSERT INTO mall_category (id,category_code,name,level,path,status) VALUES (?,'PUBLICATION','Synthetic category',1,'/','ENABLED')",CATEGORY);
        jdbc.update("INSERT INTO mall_product (id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (?,'PUBLICATION-P',?,'Publication synthetic headphones','DRAFT',0,?,?)",PRODUCT,CATEGORY,OPERATOR,OPERATOR);
        jdbc.update("INSERT INTO mall_sku (id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,'PUBLICATION-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),99,'ENABLED')",SKU,PRODUCT);
        jdbc.update("INSERT INTO sys_file_object (id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by) VALUES (?,'publication-it','cover.png','cover.png','image/png',8,UNHEX(SHA2('synthetic',256)),'PRODUCT_MEDIA','ACTIVE',?)",FILE,OPERATOR);
        jdbc.update("INSERT INTO mall_product_media (id,product_id,file_id,media_type,is_main) VALUES (923007,?,?,'IMAGE',1)",PRODUCT,FILE);
        jdbc.update("INSERT INTO mall_warehouse (id,warehouse_code,name,status) VALUES (923008,'PUBLICATION-W','Synthetic','ENABLED')");
        jdbc.update("INSERT INTO mall_inventory (id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (923009,923008,?,5,0)",SKU);
    }
    private static HttpServer model(){try{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        server.createContext("/v1/embeddings",exchange->{try(exchange){EMBEDDING_CALLS.incrementAndGet();var input=JSON.readTree(exchange.getRequestBody()).path("input");var items=new ArrayList<Map<String,Object>>();
            for(int i=0;i<input.size();i++)items.add(Map.of("index",i,"embedding",List.of(0.9,0.1)));
            byte[] bytes=JSON.writeValueAsBytes(Map.of("data",items));exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);}});
        server.start();return server;
    }catch(Exception failure){throw new ExceptionInInitializerError(failure);}}
}
