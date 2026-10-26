package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.search.application.GuideCandidateService;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Application integration only: production Embedding HTTP/ES/JDBC; no guide HTTP/controller claim. */
@Testcontainers
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=guide-candidates-it",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.embedding.request-timeout=1s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class GuideVectorCandidatesIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final AtomicInteger CALLS=new AtomicInteger(),MODE=new AtomicInteger();
    static final ExecutorService THREADS=Executors.newCachedThreadPool();
    static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_candidates_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired GuideCandidateService service;
    @Autowired ProductSearchIndexProvisioner indexes;
    @Autowired ElasticsearchClient es;
    final List<Map<String,Object>> checks=new ArrayList<>();
    @AfterAll static void closeModel(){MODEL.stop(0);THREADS.shutdownNow();}

    @Test @Timeout(120)
    void vectorHardFiltersRequireOneMatchingSkuAndCurrentCatalogRevalidation() throws Exception {
        fixtures();var contract=indexes.provision();var writer=new ElasticsearchProductIndexStore(es);
        for(int n=10;n<=21;n++) writer.upsert(contract,document(n));
        unavailable("unpublished-alias");
        // Explicit deployment step for a complete synthetic fixture snapshot, never performed by guide reads.
        indexes.switchReadAlias(null);
        expect("same-sku-price-spec-and-current-catalog",2,true);
        var result=service.find(criteria("black"));
        assertThat(result.candidates()).extracting(c->c.product().id()).containsExactlyInAnyOrder("926010","926021");
        assertThat(result.candidates()).allSatisfy(c->{assertThat(c.matchingPrice()).isEqualByComparingTo("100");
            assertThat(c.product().defaultSkuId()).isEqualTo(Long.toString(Long.parseLong(c.product().id())*10+2));});
        assertThat(result.windowFull()).isFalse();assertThat(result.outcome()).isEqualTo("CANDIDATES");
        var empty=service.find(criteria("green"));assertThat(empty.candidateCount()).isZero();
        assertThat(empty.outcome()).isEqualTo("NO_CANDIDATES_IN_WINDOW");checks.add(Map.of("case","hard-filter-no-matching-sku","count",0));
        jdbc.update("UPDATE mall_product SET status='OFF_SALE',version=version+1 WHERE id=926010");
        expect("off-sale-before-index-update",1,true);
        jdbc.update("UPDATE mall_product SET brand_id=926004 WHERE id=926021");
        expect("excluded-brand-before-index-update",0,true);
        jdbc.update("UPDATE mall_product SET status='ON_SALE' WHERE id=926010");
        jdbc.update("UPDATE mall_product SET brand_id=926003 WHERE id=926021");
        MODE.set(1);try{unavailable("embedding-http-503");}finally{MODE.set(0);}
        MODE.set(2);try{unavailable("embedding-dimension-mismatch");}finally{MODE.set(0);}
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        try{unavailable("es-paused-no-sql-search-fallback");}finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        expect("dependencies-recovered",2,true);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product WHERE id BETWEEN 926010 AND 926021",Integer.class)).isEqualTo(12);
        Path output=Path.of(System.getProperty("smartmall.gate.guide-output","target/gates/guide-candidates.json"));
        Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Production guide application service, real local synthetic Embedding HTTP, ES/IK published alias and MySQL current-catalog validation",
                "limitations","No guide HTTP, extraction, Redis state, multi-turn, RAG reasons, formal provider/index or UI acceptance",
                "checks",checks,"embeddingHttpCalls",CALLS.get(),"syntheticProducts",12,"finalCandidates",2,
                "candidateCountSemantics","Revalidated bounded kNN top-100 window, never a whole-catalog total"));
    }
    GuideCandidateCriteria criteria(String color){return new GuideCandidateCriteria("headphones","926001",new BigDecimal("80"),new BigDecimal("120"),"commute",Map.of("color",color),List.of("Excluded"),true);}
    void expect(String name,int count,boolean stale){var result=service.find(criteria("black"));assertThat(result.candidateCount()).as(name).isEqualTo(count);assertThat(result.indexStale()).as(name).isEqualTo(stale);checks.add(Map.of("case",name,"count",count,"indexStale",stale));}
    void unavailable(String name){assertThatThrownBy(()->service.find(criteria("black"))).as(name).isInstanceOf(ProductSearchUnavailableException.class).hasMessage("Product search is temporarily unavailable.");checks.add(Map.of("case",name,"result","DEPENDENCY_UNAVAILABLE"));}
    void fixtures(){
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (926000,'guide_synthetic','unused','Synthetic','ACTIVE')");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (926001,'GUIDE-C','Synthetic'),(926002,'GUIDE-OTHER','Synthetic other')");
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (926003,'GUIDE-ALLOW','Allowed'),(926004,'GUIDE-EXCLUDE','Excluded')");
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (926005,'GUIDE-W','Synthetic','ENABLED'),(926006,'GUIDE-OFF','Synthetic disabled','DISABLED')");
        for(int n=10;n<=21;n++){
            long id=926000+n;
            jdbc.update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,created_by,updated_by,deleted_at) VALUES (?,?,?,?,?,?,926000,926000,?)",id,"GUIDE-P-"+n,n==13?926002:926001,n==12||n==17?926004:926003,"Synthetic headphones",n==14?"DRAFT":"ON_SALE",n==20?java.sql.Timestamp.valueOf("2026-01-01 00:00:00"):null);
            sku(id,1,n==10||n==21?50:100,"white",false);
            sku(id,2,n==11||n==15?150:100,n==16?"white":"black",n==19);
            long warehouse=n==18?926006:926005;
            jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (?,?,?,?,0)",id*10+3,warehouse,id*10+2,5);
        }
    }
    void sku(long product,int suffix,int price,String color,boolean disabled){
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT('color',?),UNHEX(SHA2(?,256)),?,?)",product*10+suffix,product,"GUIDE-S-"+product+"-"+suffix,color,"spec-"+suffix,price,disabled?"DISABLED":"ENABLED");
    }
    ProductIndexDocument document(int n){
        String id=""+(926000+n);BigDecimal first=new BigDecimal(n==10||n==21?"50":"100"),second=new BigDecimal(n==11?"150":"100");
        return new ProductIndexDocument(id,"GUIDE-P-"+n,"Synthetic headphones","",List.of(),"Synthetic",n==12?"926004":"926003",n==12?"Excluded":"Allowed",n==13?"926002":"926001",List.of(n==13?"926002":"926001"),List.of(),
                List.of(new ProductIndexDocument.SkuSummary(""+((926000+n)*10+1),"first",first,Map.of("color","white")),new ProductIndexDocument.SkuSummary(""+((926000+n)*10+2),"second",second,Map.of("color","black"))),first.min(second),first.max(second),true,"ON_SALE",0,LocalDateTime.of(2026,10,24,0,0),List.of(1.0,n/100.0));
    }
    static HttpServer model(){try{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/embeddings",exchange->{try(exchange){exchange.getRequestBody().readAllBytes();CALLS.incrementAndGet();
            byte[] body=JSON.writeValueAsBytes(MODE.get()==1?Map.of("error",Map.of("message","synthetic unavailable")):Map.of("data",List.of(Map.of("index",0,"embedding",MODE.get()==2?List.of(1.0,0.0,0.0):List.of(1.0,0.0)))));
            exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(MODE.get()==1?503:200,body.length);exchange.getResponseBody().write(body);}});
        server.setExecutor(THREADS);server.start();return server;
    }catch(Exception e){throw new ExceptionInInitializerError(e);}}
}
