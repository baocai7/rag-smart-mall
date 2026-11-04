package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=product-job-retry-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class ProductIndexJobRetryHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/catalog/index-jobs";
    static final long JOB=998300,EVENT=998400,PRODUCT=998200;
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("product_job_retry_http_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired ModelCallBudgetStatusPort budget;
    @MockitoSpyBean JdbcProductIndexJobRepository repository;
    @MockitoSpyBean ElasticsearchProductIndexStore indexStore;
    final HttpClient http=HttpClient.newHttpClient();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    boolean completed;

    @Test void currentPermissionAndAuditFenceTheAtomicLegacyRetry()throws Exception {
        seed();
        String admin=login("job_retry_admin"),operator=login("job_retry_operator"),customer=login("job_retry_customer");
        call("anonymous-list","GET",BASE,null,401);call("wrong-role-list","GET",BASE,customer,403);
        var page=data(call("operator-list","GET",BASE,operator,200));assertThat(page.path("total").asInt()).isEqualTo(7);
        data(call("operator-detail","GET",BASE+"/"+JOB,operator,200));
        data(call("admin-list","GET",BASE,admin,200));
        var initial=state(0);
        revoke();
        try {
            call("warm-jwt-list-revoked","GET",BASE,operator,403);
            call("warm-jwt-detail-revoked","GET",BASE+"/"+JOB,operator,403);
            retry("warm-jwt-retry-revoked",0,operator,403);
            assertThat(state(0)).isEqualTo(initial);assertThat(audits(0)).isZero();
        } finally {restore();}
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()) {
            assertThat(a.isValid(1)).isTrue();assertThat(b.isValid(1)).isTrue();
            call("warm-rbac-sql-unavailable","GET",BASE,operator,503);
        }
        call("sql-restored-list","GET",BASE,operator,200);
        var revokeAfterList=new AtomicBoolean();
        doAnswer(inv->{Object result=inv.callRealMethod();
            if(revokeAfterList.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            return result;}).when(repository).findPage(any());
        revokeAfterList.set(true);
        try {call("permission-revoked-after-product-index-job-list","GET",BASE,operator,403);}
        finally {restore();doCallRealMethod().when(repository).findPage(any());}
        var revokeAfterDetail=new AtomicBoolean();
        doAnswer(inv->{Object result=inv.callRealMethod();
            if(revokeAfterDetail.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            return result;}).when(repository).findDetail(anyLong());
        revokeAfterDetail.set(true);
        try {call("permission-revoked-after-product-index-job-detail","GET",BASE+"/"+JOB,operator,403);}
        finally {restore();}
        revokeAfterDetail.set(true);
        try {call("permission-revoked-after-missing-product-index-job-detail","GET",BASE+"/9999999",operator,403);}
        finally {restore();doCallRealMethod().when(repository).findDetail(anyLong());}
        call("non-product-hidden","GET",BASE+"/"+(JOB+7),operator,404);
        retry("non-product-retry-notfound",7,operator,404);
        call("missing-detail","GET",BASE+"/9999999",operator,404);
        call("missing-retry","POST",BASE+"/9999999/retry",operator,404);
        retry("exhausted-no-budget-reset",3,operator,409);retry("no-outbox-conflict",4,operator,409);
        var mismatch=state(5);retry("mismatched-outbox-conflict",5,operator,409);assertThat(state(5)).isEqualTo(mismatch);
        assertThat(audits(3)+audits(4)+audits(5)+audits(7)).isZero();

        var auditInitial=state(1);
        jdbc.execute("CREATE TRIGGER reject_product_retry_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED' AND NEW.target_id='998301' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic retry audit rejection'; END IF; END");
        try {retry("audit-failure-rolls-back-both-queues",1,operator,503);assertThat(state(1)).isEqualTo(auditInitial);assertThat(audits(1)).isZero();}
        finally {jdbc.execute("DROP TRIGGER reject_product_retry_audit");}
        var auditSuccess=retry("retry-after-audit-restored",1,operator,202);accepted(1,auditSuccess,2,"PRODUCT_OPERATOR");
        retry("accepted-retry-repeat-conflicts",1,operator,409);assertThat(audits(1)).isEqualTo(1);

        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->retry("concurrent-a",0,operator,202,409));
            var b=pool.submit(()->retry("concurrent-b",0,operator,202,409));
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(202,409);
            accepted(0,first.statusCode()==202?first:second,2,"PRODUCT_OPERATOR");
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}

        var revokedInitial=state(2);var once=new AtomicBoolean(true);
        doAnswer(inv->{Object result=inv.callRealMethod();long id=inv.getArgument(0);
            if(id==JOB+2&&Boolean.TRUE.equals(result)&&once.compareAndSet(true,false))
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            return result;}).when(repository).scheduleRetry(anyLong(),anyInt(),any());
        try {
            retry("grant-revoked-after-queue-update",2,operator,403);
            assertThat(state(2)).isEqualTo(revokedInitial);assertThat(audits(2)).isZero();
        } finally {restore();doCallRealMethod().when(repository).scheduleRetry(anyLong(),anyInt(),any());}
        accepted(2,retry("grant-restored-retry",2,operator,202),2,"PRODUCT_OPERATOR");
        accepted(6,retry("admin-delete-task-retry",6,admin,202),1,"PLATFORM_ADMIN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(4);
        String auditPath="/admin/platform/audit-logs?actionCode=PRODUCT_INDEX_JOB_RETRY_REQUESTED&targetType=PRODUCT_INDEX_JOB&limit=20";
        var visibleAudits=data(call("administrator-audit-query","GET",auditPath,admin,200));
        assertThat(visibleAudits.path("items").size()).isEqualTo(4);
        for(var row:visibleAudits.path("items")){
            assertThat(row.path("actionCode").asText()).isEqualTo("PRODUCT_INDEX_JOB_RETRY_REQUESTED");
            assertThat(row.path("targetType").asText()).isEqualTo("PRODUCT_INDEX_JOB");
            assertThat(JSON.readTree(row.path("after").asText()).path("status").asText()).isEqualTo("RETRY_WAIT");
        }
        call("operator-audit-query-denied","GET",auditPath,operator,403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='RETRY_WAIT'",Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE status='RETRY_WAIT'",Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB+3)).isEqualTo(3);
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).isEmpty();
        assertThat(context.getBeansOfType(ProductOutboxJobExecutor.class)).isEmpty();
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        verify(indexStore,never()).upsert(any(),any());verify(indexStore,never()).delete(any(),anyString(),anyLong());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup",Integer.class)).isZero();
        facts.putAll(Map.of("retryAuditRows",4,"queuedProductJobs",4,"queuedOutboxEvents",4,"concurrentAccepted",1,
                "concurrentConflicts",1,"postUpdateRevocationRolledBack",true,"exhaustedRetryCount",3,
                "embeddingBudgetAttempts",0,"chatBudgetAttempts",0,"indexWritePortCalls",0));
        facts.put("queueCounters",Map.of("998300",2,"998301",2,"998302",2,"998306",1));
        facts.put("fixtures",List.of("synthetic failed job/outbox pairs and wrong-scope rows","real JWT, custom wrong-role user with both grants",
                "SQL role grant revoke/restore including separate-thread committed revoke after queue writes",
                "audit rejection trigger creation/removal","both Hikari connections deliberately held; no existing business connections touched",
                "all workers disabled, model endpoints blank, ES loopback port1 and no index writes"));
        completed=true;
    }

    void accepted(int n,HttpResponse<String> response,int count,String role)throws Exception {
        var root=JSON.readTree(response.body());var value=root.path("data");long id=JOB+n;
        assertThat(value.path("status").asText()).isEqualTo("RETRY_WAIT");assertThat(value.path("jobId").asText()).isEqualTo(Long.toString(id));
        var next=LocalDateTime.parse(value.path("nextRetryAt").asText());
        assertThat(jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,id)).isEqualTo(next);
        assertThat(jdbc.queryForObject("SELECT next_attempt_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,EVENT+n)).isEqualTo(next);
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,id)).isEqualTo(count);
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id=?",Integer.class,EVENT+n)).isEqualTo(count);
        var audit=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.nextRetryAt')) AS next_at,JSON_EXTRACT(after_json,'$.retryCount') AS retry_count FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Long.toString(id));
        assertThat(audit.get("actor_role_code")).isEqualTo(role);assertThat(audit.get("trace_id")).isEqualTo(root.path("traceId").asText());
        assertThat(audit.get("next_at")).isEqualTo(next.toString());assertThat(audit.get("retry_count").toString()).isEqualTo(Integer.toString(count));
        assertThat(audits(n)).isEqualTo(1);
    }
    List<Map<String,Object>> state(int n) {
        return jdbc.queryForList("SELECT j.status,j.retry_count,j.next_retry_at,j.error_code,j.finished_at,e.status AS event_status,e.retry_count AS event_retry,e.next_attempt_at,e.last_error FROM ops_index_job j LEFT JOIN ops_outbox_event e ON e.id=j.outbox_event_id WHERE j.id=?",JOB+n);
    }
    int audits(int n){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Integer.class,Long.toString(JOB+n));}
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='index-job:manage'");}
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='index-job:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    void seed() {
        String hash=encoder.encode(PASSWORD);
        for(var row:Map.of(998001L,"job_retry_admin",998002L,"job_retry_operator",998003L,"job_retry_customer").entrySet())
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic job retry','ACTIVE')",row.getKey(),row.getValue(),hash);
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998002,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998003,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (998010,'RETRY_WRONG_ROLE','Synthetic wrong role','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (998003,998010)");
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 998010,id FROM sys_permission WHERE permission_code IN ('catalog:manage','index-job:manage')");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (998100,'JOB-RETRY','Synthetic retry category')");
        for(int n=0;n<7;n++) {
            jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (?,?,998100,'Synthetic retry product',?,4,998001,998001)",PRODUCT+n,"JOB-RETRY-"+n,n==6?"OFF_SALE":"ON_SALE");
            String type=n==6?"PRODUCT_DELETE":"PRODUCT_UPSERT";int retry=n==3?3:n==6?0:1;
            if(n!=4)jdbc.update("INSERT INTO ops_outbox_event(id,event_id,aggregate_type,aggregate_id,aggregate_version,event_type,payload_json,status,retry_count,last_error) VALUES (?,?,'PRODUCT',?,4,?,JSON_OBJECT(),'DEAD',?,'synthetic prior error')",
                    EVENT+n,String.format("%026d",EVENT+n),n==5?PRODUCT+6:PRODUCT+n,type,retry);
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,outbox_event_id,stage,status,progress_percent,retry_count,max_retry,target_version,error_code,finished_at) VALUES (?,?,UNHEX(LPAD(HEX(?),64,'0')),?,?,?,'WRITE_ES','FAILED',70,?,3,4,'INDEX_UNAVAILABLE',UTC_TIMESTAMP(3))",
                    JOB+n,"PI-RETRY-"+n,JOB+n,type,PRODUCT+n,n==4?null:EVENT+n,retry);
        }
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,stage,status,retry_count,max_retry) VALUES (?,'PI-RETRY-FULL',UNHEX(LPAD(HEX(?),64,'0')),'FULL_REBUILD','DONE','FAILED',1,3)",JOB+7,JOB+7);
    }
    String login(String account)throws Exception {
        var request=HttpRequest.newBuilder(uri("/auth/login")).header("Origin","http://localhost:5173").header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();
        var result=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","login","status",result.statusCode()));
        assertThat(result.statusCode()).isEqualTo(200);return data(result).path("accessToken").asText();
    }
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> retry(String name,int n,String token,int... expected)throws Exception{return call(name,"POST",BASE+"/"+(JOB+n)+"/retry",token,expected);}
    HttpResponse<String> call(String name,String method,String path,String token,int... expected)throws Exception {
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        if(method.equals("POST"))request.header("Origin","http://localhost:5173");
        var result=http.send(request.method(method,HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",result.statusCode()));assertThat(result.statusCode()).as(name+" "+result.body()).isIn(Arrays.stream(expected).boxed().toList());
        if(result.statusCode()<300&&path.startsWith(BASE))assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain(PASSWORD,"password_hash","jdbc:","SIGNAL SQLSTATE","synthetic retry audit rejection","leaseToken");
        return result;
    }
    @AfterEach void save()throws Exception {
        var p=Path.of("target/gates/product-index-job-retry-http.json");Files.createDirectories(p.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual JWT current-role/grant checks, legacy retry job/outbox/audit atomicity, concurrent CAS and current grant after queue writes",
                "limitations","Synthetic failed pairs, grant and audit-trigger faults, deliberate local pool exhaustion; workers disabled so accepted means queued, not completed indexing or model calls."));
    }
}
