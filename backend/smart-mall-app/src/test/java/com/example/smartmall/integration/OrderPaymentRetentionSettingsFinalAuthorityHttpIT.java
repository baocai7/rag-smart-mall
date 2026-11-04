package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.trade.application.OrderTimeoutJob;
import com.example.smartmall.trade.infrastructure.JdbcOrderLifecycleRepository;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.sql.Timestamp;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real governance HTTP and scheduled consumer/row-lock/release SQL; orders are explicit synthetic fixtures. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@Import(OrderPaymentRetentionSettingsFinalAuthorityHttpIT.FixedTime.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2","spring.datasource.hikari.minimum-idle=1","spring.datasource.hikari.connection-timeout=300",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.trade.order-timeout.enabled=true","smart-mall.trade.order-timeout.initial-delay-ms=3600000","smart-mall.trade.order-timeout.pending-payment-timeout=30m",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173","smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=","smart-mall.chat.base-url=","smart-mall.chat.api-key=","smart-mall.embedding.base-url=","smart-mall.embedding.api-key=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class OrderPaymentRetentionSettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final Instant NOW=Instant.now().truncatedTo(ChronoUnit.MILLIS);
    static final String PASSWORD="SyntheticOrderRetentionFence123!",KEY="trade.pending-payment-retention",TARGET="ORDER_PAYMENT_RETENTION_SETTINGS",SETTINGS="/admin/platform/order-payment-retention-settings";
    @TestConfiguration(proxyBeanMethods=false) static class FixedTime {
        @Bean @Primary Clock retentionActorFinalAuthorityTestClock(){return Clock.fixed(NOW,ZoneOffset.UTC);}
    }
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("order_payment_retention_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired AccessTokenIssuer issuer;
    @Autowired OrderTimeoutJob job;
    @MockitoSpyBean JdbcOrderLifecycleRepository lifecycleRepository;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    final AtomicBoolean holdSelection=new AtomicBoolean();final AtomicInteger selections=new AtomicInteger();
    final CountDownLatch selected=new CountDownLatch(1),release=new CountDownLatch(1);
    boolean completed;

    @Test @Timeout(150)
    void publicationControlsNextScanWithStableBatchCutoffAndAtomicInventoryRelease()throws Exception {
        seed();String admin=login(1),customer=login(2),operator=login(3),otherAdmin=login(4);
        doAnswer(inv->{Object result=inv.callRealMethod();selections.incrementAndGet();if(holdSelection.compareAndSet(true,false)){
            assertThat((Instant)inv.getArgument(0)).isEqualTo(NOW.minus(Duration.ofMinutes(5)));selected.countDown();assertThat(release.await(8,TimeUnit.SECONDS)).isTrue();}return result;
        }).when(lifecycleRepository).findExpiredPendingOrderIds(any(),anyInt());
        call("anonymous-read","GET",SETTINGS,null,null,401);call("customer-read","GET",SETTINGS,customer,null,403);call("operator-publish","POST",SETTINGS,operator,body(0,5),403);
        String forged=issuer.issue(999002,"synthetic-high-claim",List.of("PLATFORM_ADMIN")).value();call("signed-high-claim-denied","POST",SETTINGS,forged,body(0,5),403);
        var initial=data(call("deployment-default","GET",SETTINGS,admin,null,200));assertThat(initial.path("effective").path("version").asInt()).isZero();assertThat(initial.path("effective").path("limits").path("orderRetentionMinutes").asInt()).isEqualTo(30);
        order(1,Duration.ofMinutes(31),false);order(2,Duration.ofMinutes(29),false);order(3,Duration.ofMinutes(61),true);
        job.cancelExpiredOrders();status(1,"CANCELLED");status(2,"PENDING_PAYMENT");status(3,"PAID");assertThat(releases()).isEqualTo(1);
        publish(admin,0,120);order(4,Duration.ofMinutes(119),false);order(5,Duration.ofMinutes(120),false);order(6,Duration.ofMinutes(120).minusMillis(1),false);order(7,Duration.ofMinutes(121),false);
        job.cancelExpiredOrders();status(2,"PENDING_PAYMENT");status(4,"PENDING_PAYMENT");status(5,"CANCELLED");status(6,"PENDING_PAYMENT");status(7,"CANCELLED");assertThat(releases()).isEqualTo(3);
        publish(admin,1,5);status(4,"PENDING_PAYMENT");status(6,"PENDING_PAYMENT");assertThat(releases()).isEqualTo(3);
        job.cancelExpiredOrders();for(int n:new int[]{2,4,6})status(n,"CANCELLED");status(3,"PAID");assertThat(releases()).isEqualTo(6);
        var unchanged=businessSnapshot();job.cancelExpiredOrders();assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(unchanged);
        order(8,Duration.ofMinutes(6),false);order(9,Duration.ofMinutes(6),false);holdSelection.set(true);
        var worker=Executors.newSingleThreadExecutor();try{
            var batch=worker.submit(job::cancelExpiredOrders);assertThat(selected.await(8,TimeUnit.SECONDS)).isTrue();
            try{publish(admin,2,120);}finally{release.countDown();}batch.get(10,TimeUnit.SECONDS);
        }finally{release.countDown();worker.shutdownNow();}
        status(8,"CANCELLED");status(9,"CANCELLED");assertThat(releases()).isEqualTo(8);
        order(10,Duration.ofMinutes(6),false);job.cancelExpiredOrders();status(10,"PENDING_PAYMENT");
        order(11,Duration.ofMinutes(121),false);var before=businessSnapshot();int beforeSelections=selections.get();
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('orderRetentionMinutes',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        call("corrupt-active-withholds-management-read","GET",SETTINGS,admin,null,503);
        assertThatThrownBy(job::cancelExpiredOrders).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
        assertThat(selections).hasValue(beforeSelections);assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(before);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('orderRetentionMinutes',120) WHERE config_key=? AND status='ACTIVE'",KEY);
        try(var one=jdbc.getDataSource().getConnection();var two=jdbc.getDataSource().getConnection()){
            assertThatThrownBy(job::cancelExpiredOrders).isInstanceOf(RuntimeException.class);
        }
        assertThat(selections).hasValue(beforeSelections);assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(before);
        job.cancelExpiredOrders();status(11,"CANCELLED");status(10,"PENDING_PAYMENT");status(3,"PAID");assertThat(releases()).isEqualTo(9);
        call("unknown-query","GET",SETTINGS+"?key=other",admin,null,400);
        for(Object invalid:List.of(Map.of(),Map.of("confirmed",false,"expectedVersion",3,"orderRetentionMinutes",30),Map.of("confirmed","true","expectedVersion",3,"orderRetentionMinutes",30),body(3,4),body(3,121),Map.of("confirmed",true,"expectedVersion",3,"orderRetentionMinutes",30.0),Map.of("confirmed",true,"expectedVersion",3,"orderRetentionMinutes","30"),Map.of("confirmed",true,"expectedVersion",3,"orderRetentionMinutes",30,"key","other")))call("strict-body-"+requests.size(),"POST",SETTINGS,admin,invalid,400);
        raw("duplicate-json",admin,"{\"confirmed\":true,\"expectedVersion\":3,\"orderRetentionMinutes\":30,\"orderRetentionMinutes\":60}",400);raw("trailing-json",admin,"{\"confirmed\":true,\"expectedVersion\":3,\"orderRetentionMinutes\":30} {}",400);
        call("stale-version","POST",SETTINGS,admin,body(2,30),409);
        var a=http.sendAsync(build("POST",SETTINGS,admin,body(3,30)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build("POST",SETTINGS,otherAdmin,body(3,60)),HttpResponse.BodyHandlers.ofString());
        var ra=a.get(8,TimeUnit.SECONDS);var rb=b.get(8,TimeUnit.SECONDS);requests.add(Map.of("case","concurrent-publication-a","status",ra.statusCode()));requests.add(Map.of("case","concurrent-publication-b","status",rb.statusCode()));assertThat(List.of(ra.statusCode(),rb.statusCode())).containsExactlyInAnyOrder(200,409);
        var governance=governanceSnapshot();jdbc.update("UPDATE synthetic_retention_fault SET enabled=1 WHERE id=1");call("audit-rejection-full-rollback","POST",SETTINGS,admin,body(4,15),503);assertThat(governanceSnapshot()).usingRecursiveComparison().isEqualTo(governance);jdbc.update("UPDATE synthetic_retention_fault SET enabled=0 WHERE id=1");
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 999001)).isEqualTo(1);
        try{call("same-jwt-actor-role-revoked-read","GET",SETTINGS,admin,null,403);call("same-jwt-actor-role-revoked-publish","POST",SETTINGS,admin,body(4,15),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 999001);}
        for(int expected=4;expected<24;expected++)publish(admin,expected,5+expected%116);
        var last=data(call("bounded-history-final","GET",SETTINGS,admin,null,200));assertThat(last.path("history").size()).isEqualTo(20);assertThat(last.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(last.path("history").get(19).path("version").asInt()).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY)).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type=?",Integer.class,TARGET)).isEqualTo(24);
        assertThat(jdbc.queryForObject("SELECT reserved_qty FROM mall_inventory WHERE id=999105",Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE actor_type='SYSTEM' AND actor_user_id IS NULL AND reason='Payment timeout'",Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type='RELEASE' AND actor_user_id IS NULL",Integer.class)).isEqualTo(9);
        var done=businessSnapshot();job.cancelExpiredOrders();assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(done);
        facts.put("fixtureOrders",11);facts.put("cancelledOrders",9);facts.put("paidOrdersPreserved",1);facts.put("pendingOrdersPreserved",1);facts.put("releaseRows",9);facts.put("reservedQuantity",4);facts.put("versions",24);facts.put("auditRows",24);facts.put("history",20);facts.put("exactBoundaryCancelled",true);facts.put("oneMillisecondInsideBoundaryPreservedBeforeShortening",true);facts.put("inflightBatchRetainsCapturedCutoff",true);facts.put("publicationAloneAddsCancellations",0);facts.put("invalidConfigOrDatabaseOutageAddsOrderSelections",0);facts.put("modelHttp",0);completed=true;
    }
    void order(int n,Duration age,boolean paid){long id=999200+n;
        jdbc.update("INSERT INTO mall_order(id,order_no,user_id,status,subtotal,payable_amount,paid_amount,idempotency_key,request_hash,preview_token_hash,source,paid_at,created_at) VALUES (?,?,999002,?,100,100,?,?,UNHEX(SHA2(?,256)),UNHEX(SHA2(?,256)),'WEB',?,?)",id,"RETENTION-O-"+n,paid?"PAID":"PENDING_PAYMENT",paid?100:0,"retention-"+n,"request-"+n,"preview-"+n,paid?Timestamp.from(NOW.minusSeconds(60)):null,Timestamp.from(NOW.minus(age)));
        int before=jdbc.queryForObject("SELECT reserved_qty FROM mall_inventory WHERE id=999105",Integer.class);jdbc.update("UPDATE mall_inventory SET reserved_qty=reserved_qty+2 WHERE id=999105");
        jdbc.update("INSERT INTO mall_inventory_log(id,warehouse_id,sku_id,order_id,biz_type,idempotency_key,delta_on_hand,delta_reserved,before_on_hand,after_on_hand,before_reserved,after_reserved,reason,actor_user_id,trace_id) VALUES (?,999103,999104,?,'RESERVE',?,0,2,100,100,?,?,'Synthetic retention reservation',999002,'01J00000000000000000000000')",999300+n,id,"retention-reserve-"+n,before,before+2);
    }
    void status(int n,String value){assertThat(jdbc.queryForObject("SELECT status FROM mall_order WHERE id=?",String.class,999200+n)).isEqualTo(value);}
    int releases(){return jdbc.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type='RELEASE'",Integer.class);}
    Object businessSnapshot(){return Map.of("orders",jdbc.queryForList("SELECT * FROM mall_order ORDER BY id"),"inventory",jdbc.queryForList("SELECT * FROM mall_inventory ORDER BY id"),"logs",jdbc.queryForList("SELECT * FROM mall_inventory_log ORDER BY id"),"status",jdbc.queryForList("SELECT * FROM mall_order_status_log ORDER BY id"));}
    Object governanceSnapshot(){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",KEY),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type=? ORDER BY id",TARGET));}
    Map<String,Object> body(int version,int minutes){return Map.of("confirmed",true,"expectedVersion",version,"orderRetentionMinutes",minutes);}
    void publish(String admin,int version,int minutes)throws Exception{var response=call("publish-v"+(version+1),"POST",SETTINGS,admin,body(version,minutes),200);assertThat(data(response).path("version").asInt()).isEqualTo(version+1);var audit=jdbc.queryForMap("SELECT actor_user_id,trace_id FROM sys_audit_log WHERE target_type=? ORDER BY created_at DESC,id DESC LIMIT 1",TARGET);assertThat(audit.get("actor_user_id").toString()).isEqualTo("999001");assertThat(audit.get("trace_id")).isEqualTo(JSON.readTree(response.body()).path("traceId").asText());}
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,Map.of("account","retention_settings_"+n,"password",PASSWORD),200)).path("accessToken").asText();}
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    HttpRequest build(String method,String path,String token,Object body)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15)).header("Origin","http://localhost:5173");if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int expected)throws Exception{var r=http.send(build(method,path,token,body),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(expected);if(expected==200)assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return r;}
    void raw(String name,String token,String body,int expected)throws Exception{var r=http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+SETTINGS)).header("Origin","http://localhost:5173").header("Authorization","Bearer "+token).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(expected);}
    void seed(){
        for(int n=1;n<=4;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic retention','ACTIVE')",999000+n,"retention_settings_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",999000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));}
        jdbc.update("INSERT INTO mall_category(id,category_code,name,level,path,status) VALUES (999101,'RETENTION-CAT','Synthetic retention',1,'/999101/','ENABLED')");jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by) VALUES (999102,'RETENTION-P',999101,'Synthetic retention','ON_SALE',999001,999001)");jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (999104,999102,'RETENTION-S',JSON_OBJECT(),UNHEX(SHA2('{}',256)),100,'ENABLED')");jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (999103,'RETENTION-W','Synthetic retention','ENABLED')");jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (999105,999103,999104,100,0)");
        jdbc.execute("CREATE TABLE synthetic_retention_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_retention_fault VALUES (1,0)");jdbc.execute("CREATE TRIGGER synthetic_retention_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='ORDER_PAYMENT_RETENTION_SETTINGS' AND (SELECT enabled FROM synthetic_retention_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic retention audit rejected'; END IF; END");
    }
    @AfterEach void archive()throws Exception{release.countDown();var out=Path.of("target/gates/order-payment-retention-settings-actor-final-authority-http.json");Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Real current-RBAC/governance HTTP and actual OrderTimeoutJob/MySQL row locks/inventory release. Fixed clock; explicit order/reservation fixtures. Repository spy delegates real SQL and only holds a batch after selection.","limitations","Scheduler method invoked directly with automatic initial delay held. New scenario does not create orders through checkout or prove wall-clock scheduling/multi-instance/capacity/UI; existing lifecycle/shopping regressions are separate. No external provider or production DB."));}
}
