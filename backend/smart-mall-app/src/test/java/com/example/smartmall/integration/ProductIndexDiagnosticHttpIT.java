package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.VersionType;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "spring.main.banner-mode=off","logging.level.root=WARN","springdoc.api-docs.enabled=true","smart-mall.search.product-cleanup.enabled=false",
 "smart-mall.search.product-rebuild.enabled=false","smart-mall.search.product-worker.enabled=false",
 "smart-mall.knowledge.index-worker.enabled=false","smart-mall.rag.recovery.enabled=false",
 "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=index-diagnostic-http-it",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class ProductIndexDiagnosticHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PREFIX="index-diagnostic-http-it",PASSWORD="SyntheticDiagnostic123!";
    static final long PRODUCT=996200;
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("product_diagnostic_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withImagePullPolicy(n->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired ProductSearchIndexProvisioner indexes;
    @Autowired ElasticsearchClient es;
    @Autowired org.springframework.context.ApplicationContext context;
    @MockitoSpyBean ElasticsearchProductIndexMetadataReader metadata;
    final HttpClient http=HttpClient.newHttpClient();
    final List<Map<String,Object>> requests=new ArrayList<>();
    final Map<String,Object> facts=new LinkedHashMap<>();
    final AtomicInteger remoteReads=new AtomicInteger();
    boolean completed;

    @Test void operatorAndAdminCanCompareLiveVersionsWithoutGrantingMaintenanceActions()throws Exception {
        seed();
        String admin=login("diagnostic_admin"),operator=login("diagnostic_operator"),customer=login("diagnostic_customer");
        int auditBefore=jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log",Integer.class);
        var one=indexes.provisionVersion(1);indexes.switchReadAlias(null);
        var three=indexes.provisionVersion(3);
        write(one,PRODUCT,4,5,"ON_SALE",Long.toString(PRODUCT));
        write(one,996202,4,5,"OFF_SALE","996202");
        write(one,996204,4,5,"ON_SALE","other-source-id");
        write(one,996205,4,9,"ON_SALE","996205");
        write(one,996206,3,4,"ON_SALE","996206");
        write(one,996207,5,6,"ON_SALE","996207");
        write(one,996208,4,5,"ON_SALE","996208");
        write(three,PRODUCT,4,5,"ON_SALE",Long.toString(PRODUCT));
        doAnswer(this::readMetadata).when(metadata).read(any(),anyLong());

        diagnostic("anonymous",PRODUCT,null,401);
        diagnostic("wrong-role-with-both-grants",PRODUCT,customer,403);
        var current=diagnostic("operator-current-live-version",PRODUCT,operator,200);
        assertThat(current.path("businessVersion").asText()).isEqualTo("4");
        assertThat(current.path("confirmedProjectionVersion").asText()).isEqualTo("2");
        assertThat(current.path("esSourceVersion").asText()).isEqualTo("4");
        assertThat(current.path("esExternalVersion").asText()).isEqualTo("5");
        assertThat(current.path("lastIncrementalSuccessAt").asText()).startsWith("2026-10-27T01:02:03");
        assertThat(current.path("comparison").asText()).isEqualTo("VERSION_MATCH");
        assertThat(diagnostic("admin-current",PRODUCT,admin,200).path("comparison").asText()).isEqualTo("VERSION_MATCH");
        call("scope-query","GET",path(PRODUCT)+"?namespace=other",operator,400);
        call("duplicate-query","GET",path(PRODUCT)+"?limit=1&limit=1",operator,400);
        call("noncanonical-id","GET","/admin/catalog/products/0996200/index-diagnostic",operator,400);
        diagnostic("missing-sql-product",999999,operator,404);
        check("missing-document",996201,operator,"MISSING_DOCUMENT");
        check("tombstone-current",996202,operator,"VERSION_MATCH");
        assertThat(diagnostic("draft-absent",996203,operator,200).path("comparison").asText()).isEqualTo("ABSENT_NOT_INDEXABLE");
        check("malformed-document",996204,operator,"INVALID_DOCUMENT");
        check("external-version-conflict",996205,operator,"VERSION_CONFLICT");
        check("es-behind",996206,operator,"ES_BEHIND");
        check("es-ahead",996207,operator,"ES_AHEAD");
        check("off-sale-live-document",996208,operator,"STATE_MISMATCH");

        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='index-job:manage'");
        try { diagnostic("warm-jwt-permission-revoked",PRODUCT,operator,403); }
        finally { jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='index-job:manage' WHERE r.role_code='PRODUCT_OPERATOR'"); }
        doAnswer(inv->{var result=readMetadata(inv);jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");return result;})
                .when(metadata).read(any(),anyLong());
        try { diagnostic("role-revoked-after-es-read",PRODUCT,operator,403); }
        finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");doAnswer(this::readMetadata).when(metadata).read(any(),anyLong()); }
        doAnswer(inv->{var result=readMetadata(inv);jdbc.update("UPDATE mall_product SET version=5 WHERE id=?",PRODUCT);return result;})
                .when(metadata).read(any(),anyLong());
        try { diagnostic("product-changed-after-es-read",PRODUCT,operator,409); }
        finally { jdbc.update("UPDATE mall_product SET version=4 WHERE id=?",PRODUCT);doAnswer(this::readMetadata).when(metadata).read(any(),anyLong()); }
        doAnswer(inv->{var result=readMetadata(inv);switchAlias(one,three);return result;}).when(metadata).read(any(),anyLong());
        try { diagnostic("alias-changed-after-es-read",PRODUCT,operator,409); }
        finally { switchAlias(three,one);doAnswer(this::readMetadata).when(metadata).read(any(),anyLong()); }

        jdbc.update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,revision,updated_at) VALUES (?,3,3,2,5,UTC_TIMESTAMP(3))",PREFIX);
        diagnostic("sql-route-alias-disagreement",PRODUCT,operator,409);
        switchAlias(one,three);
        var routed=diagnostic("persisted-generation-three",PRODUCT,operator,200);
        assertThat(routed.path("activeGeneration").asInt()).isEqualTo(3);
        assertThat(routed.path("routingRevision").asLong()).isEqualTo(5);
        assertThat(routed.path("physicalIndex").asText()).isEqualTo(three.physicalIndexName());
        assertThat(routed.path("comparison").asText()).isEqualTo("VERSION_MATCH");
        es.indices().close(r->r.index(three.physicalIndexName()));
        try { diagnostic("closed-active-index-unavailable",PRODUCT,operator,503); }
        finally { es.indices().open(r->r.index(three.physicalIndexName())); }
        check("dependency-restored",PRODUCT,operator,"VERSION_MATCH");
        var api=call("openapi","GET","/v3/api-docs/admin",null,200);
        assertThat(api.path("paths").has("/api/v1/admin/catalog/products/{productId}/index-diagnostic")).isTrue();
        assertThat(api.path("components").path("schemas").has("ProductIndexDiagnostic")).isTrue();
        assertThat(context.getBeansOfType(ProductCleanupExecutor.class)).isEmpty();
        assertThat(context.getBeansOfType(ProductRebuildExecutor.class)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log",Integer.class)).isEqualTo(auditBefore);
        assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=?",Long.class,PRODUCT)).isEqualTo(2);
        for(var target:List.of(one,three))assertThat(es.indices().exists(r->r.index(target.physicalIndexName())).value()).isTrue();
        facts.putAll(Map.of("activeGeneration",3,"businessVersion",4,"confirmedProjectionVersion",2,"esSourceVersion",4,
                "esExternalVersion",5,"metadataPortReadsOutsideSqlTransaction",remoteReads.get(),"modelProvidersConfigured",false,
                "outboxWrites",0,"maintenanceIntents",0,"diagnosticAuditWrites",0));
        facts.put("fixtures",List.of("synthetic users/catalog and successful incremental history","explicit metadata-only documents, not a search quality dataset",
                "role/grant revoke-restore and catalog-version mutation after read","read alias1-to3 switch barriers and persisted route3",
                "close/reopen exact isolated generation3; no index deletion","all workers disabled, model endpoints blank"));
        completed=true;
    }

    Object readMetadata(org.mockito.invocation.InvocationOnMock inv)throws Throwable {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();remoteReads.incrementAndGet();
        return inv.callRealMethod();
    }
    void seed() {
        String hash=encoder.encode(PASSWORD);
        for(var item:Map.of(996001L,"diagnostic_admin",996002L,"diagnostic_operator",996003L,"diagnostic_customer").entrySet())
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic diagnostic','ACTIVE')",item.getKey(),item.getValue(),hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996002,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 996003,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (996010,'DIAGNOSTIC_FIXTURE','Synthetic wrong role','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (996003,996010)");
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 996010,id FROM sys_permission WHERE permission_code IN ('catalog:manage','index-job:manage')");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (996100,'DIAGNOSTIC','Synthetic category')");
        for(int n=0;n<9;n++) {
            long id=PRODUCT+n;String status=n==2||n==8?"OFF_SALE":n==3?"DRAFT":"ON_SALE";
            jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,search_version,created_by,updated_by) VALUES (?,?,996100,'Synthetic product',?,?,?,996001,996001)",id,"DIAG-"+n,status,n==3?0:4,n==0?2:n==3?0:4);
            jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT(),UNHEX(REPEAT('ab',32)),10,'ENABLED')",996300+n,id,"DIAG-SKU-"+n);
        }
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,stage,status,progress_percent,target_version,started_at,finished_at) VALUES (996400,'DIAG-SUCCESS',UNHEX(REPEAT('ac',32)),'PRODUCT_UPSERT',996200,'DONE','SUCCEEDED',100,2,'2026-10-27 01:02:00','2026-10-27 01:02:03')");
    }
    void write(ProductSearchIndexContract index,long id,long version,long external,String status,String sourceId)throws Exception {
        es.index(r->r.index(index.physicalIndexName()).id(Long.toString(id)).version(external).versionType(VersionType.External)
                .document(Map.of("productId",sourceId,"version",version,"status",status)));
    }
    void switchAlias(ProductSearchIndexContract from,ProductSearchIndexContract to)throws Exception {
        es.indices().updateAliases(r->r.actions(a->a.remove(v->v.index(from.physicalIndexName()).alias(from.readAlias()).mustExist(true)))
                .actions(a->a.add(v->v.index(to.physicalIndexName()).alias(to.readAlias()).isWriteIndex(false)
                        .filter(q->q.term(t->t.field("status").value("ON_SALE"))))));
    }
    String login(String account)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login"))
                .header("Origin","http://localhost:5173").header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","login","status",response.statusCode()));
        assertThat(response.statusCode()).isEqualTo(200);return JSON.readTree(response.body()).path("data").path("accessToken").asText();
    }
    String path(long id) {return "/admin/catalog/products/"+id+"/index-diagnostic";}
    JsonNode diagnostic(String name,long id,String token,int expected)throws Exception {return call(name,"GET",path(id),token,expected).path("data");}
    void check(String name,long id,String token,String comparison)throws Exception {assertThat(diagnostic(name,id,token,200).path("comparison").asText()).isEqualTo(comparison);}
    JsonNode call(String name,String method,String path,String token,int expected)throws Exception {
        String uri="http://127.0.0.1:"+port+(path.startsWith("/v3/")?"":"/api/v1")+path;
        var builder=HttpRequest.newBuilder(URI.create(uri)).timeout(Duration.ofSeconds(20));
        if(token!=null)builder.header("Authorization","Bearer "+token);
        var response=http.send(builder.method(method,HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(expected);
        if(expected==200&&!path.startsWith("/v3/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        if(expected==503)assertThat(response.body()).doesNotContain("index_closed_exception","stack_trace","SyntheticDiagnostic");
        return JSON.readTree(response.body());
    }
    @AfterEach void save()throws Exception {
        var p=Path.of("target/gates/product-index-diagnostic-http.json");Files.createDirectories(p.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual JWT/SQL/ES point diagnostic of current read-generation document metadata; no models or mutation from diagnostic endpoint",
                "limitations","Synthetic catalog/metadata documents and explicit SQL/alias barriers; version equality is not content/vector/search quality or a distributed snapshot. Last incremental success is history across generations, not last publication time."));
    }
}
