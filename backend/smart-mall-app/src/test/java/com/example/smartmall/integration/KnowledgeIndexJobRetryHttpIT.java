package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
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
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-job-retry-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class KnowledgeIndexJobRetryHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/knowledge/jobs";
    static final long JOB=997300,SOURCE=997100,VERSION=997200;
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_job_retry_http_it").withUsername("test").withPassword("synthetic-test")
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
    @MockitoSpyBean JdbcKnowledgeIndexJobRepository repository;
    final HttpClient http=HttpClient.newHttpClient();
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    boolean completed;

    @Test void currentAuthorityLifecycleAndAuditFenceTheKnowledgeRetry() throws Exception {
        seed();
        String admin=login("knowledge_retry_admin"),operator=login("knowledge_retry_operator"),
                faq=login("knowledge_retry_faq"),service=login("knowledge_retry_service"),customer=login("knowledge_retry_customer");
        call("anonymous-list","GET",BASE,null,401);
        call("faq-only-cannot-manage-knowledge-jobs","GET",BASE,faq,403);
        call("wrong-role-with-knowledge-grant","GET",BASE,customer,403);
        assertThat(data(call("operator-list","GET",BASE,operator,200)).path("total").asInt()).isEqualTo(9);
        var detail=data(call("fixed-error-summary","GET",BASE+"/"+JOB,operator,200));
        assertThat(detail.path("errorMessage").asText()).isEqualTo("Knowledge document could not be parsed.");
        var initial=state(0);
        revoke();
        try {
            call("warm-jwt-list-revoked","GET",BASE,operator,403);
            call("warm-jwt-detail-revoked","GET",BASE+"/"+JOB,operator,403);
            retry("warm-jwt-retry-revoked",0,operator,403);
            assertThat(state(0)).isEqualTo(initial);assertThat(audits(0)).isZero();
        } finally {restore();}
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=997002");
        try {call("warm-jwt-disabled-user","GET",BASE,operator,403);}
        finally {jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=997002");}
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");
        try {call("warm-jwt-disabled-role","GET",BASE,operator,403);}
        finally {jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");}
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()) {
            assertThat(a.isValid(1)).isTrue();assertThat(b.isValid(1)).isTrue();
            call("authorization-database-unavailable","GET",BASE,operator,503);
        }
        call("database-restored-list","GET",BASE,operator,200);
        for(String id:List.of("0","-1","9223372036854775808","18446744073709551615")) {
            call("invalid-version-id-"+id,"GET",BASE+"?versionId="+id,operator,400);
            call("invalid-job-id-"+id,"GET",BASE+"/"+id,operator,400);
            call("invalid-retry-id-"+id,"POST",BASE+"/"+id+"/retry",operator,400);
        }
        call("non-knowledge-hidden","GET",BASE+"/"+(JOB+10),operator,404);
        retry("non-knowledge-retry-notfound",10,operator,404);
        call("missing-detail","GET",BASE+"/9999999",operator,404);
        call("missing-retry","POST",BASE+"/9999999/retry",operator,404);
        call("deleted-source-hidden","GET",BASE+"/"+(JOB+7),operator,404);
        retry("deleted-source-retry-notfound",7,operator,404);
        for(int n:List.of(4,5,6,8)) {
            var before=state(n);retry("lifecycle-or-budget-denied-"+n,n,operator,409);
            assertThat(state(n)).isEqualTo(before);assertThat(audits(n)).isZero();
        }
        var auditInitial=state(1);
        jdbc.execute("CREATE TRIGGER reject_knowledge_retry_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED' AND NEW.target_id='997301' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic retry audit rejection'; END IF; END");
        try {retry("audit-failure-rolls-back-queue",1,operator,503);assertThat(state(1)).isEqualTo(auditInitial);assertThat(audits(1)).isZero();}
        finally {jdbc.execute("DROP TRIGGER reject_knowledge_retry_audit");}
        accepted(1,retry("retry-after-audit-restored",1,operator,202),"PRODUCT_OPERATOR");
        retry("accepted-retry-repeat-conflicts",1,operator,409);assertThat(audits(1)).isEqualTo(1);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->retry("concurrent-a",0,operator,202,409));
            var b=pool.submit(()->retry("concurrent-b",0,operator,202,409));
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(202,409);
            accepted(0,first.statusCode()==202?first:second,"PRODUCT_OPERATOR");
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
        accepted(2,retry("grant-restored-retry",2,operator,202),"PRODUCT_OPERATOR");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role_permission rp ON rp.role_id=ur.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE ur.user_id=997004 AND p.permission_code IN ('catalog:manage','index-job:manage')",Integer.class)).isZero();
        accepted(3,retry("explicit-knowledge-grant-customer-service-retry",3,service,202),"CUSTOMER_SERVICE");
        accepted(9,retry("administrator-retry",9,admin,202),"PLATFORM_ADMIN");
        String auditPath="/admin/platform/audit-logs?actionCode=KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED&targetType=KNOWLEDGE_INDEX_JOB&limit=20";
        var visibleAudits=data(call("administrator-audit-query","GET",auditPath,admin,200));
        assertThat(visibleAudits.path("items").size()).isEqualTo(5);
        for(var row:visibleAudits.path("items")){
            assertThat(row.path("actionCode").asText()).isEqualTo("KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED");
            assertThat(row.path("targetType").asText()).isEqualTo("KNOWLEDGE_INDEX_JOB");
        }
        call("service-audit-query-denied","GET",auditPath,service,403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='RETRY_WAIT'",Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE status='FAILED'",Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,VERSION+5)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB+4)).isEqualTo(3);
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();
        verify(repository,never()).claimBatch(anyString(),anyInt(),any(),any());
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        for(String table:List.of("ai_knowledge_chunk","ops_outbox_event","ops_product_index_rebuild","ops_product_index_cleanup"))
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).as(table).isZero();
        facts.putAll(Map.of("retryAuditRows",5,"queuedKnowledgeJobs",5,"concurrentAccepted",1,"concurrentConflicts",1,
                "postUpdateRevocationRolledBack",true,"sourceVersionLifecyclePreserved",true,"exhaustedRetryCount",3,
                "embeddingBudgetAttempts",0,"chatBudgetAttempts",0,"knowledgeChunkRows",0));
        facts.put("authorization","ACTIVE user plus ACTIVE CUSTOMER_SERVICE/PRODUCT_OPERATOR/PLATFORM_ADMIN role and current knowledge:manage; FAQ-only and wrong role denied; explicit CS grant needs no product permissions");
        facts.put("fixtures",List.of("synthetic inline knowledge versions and failed jobs","real JWT warmed before role/grant revocation",
                "separate-thread committed grant revoke after queue update","audit rejection trigger creation/removal",
                "local two-connection Hikari pool exhausted then restored","all workers disabled and model endpoints blank"));
        completed=true;
    }

    void accepted(int n,HttpResponse<String> response,String role)throws Exception {
        var root=JSON.readTree(response.body());var value=root.path("data");long id=JOB+n;
        assertThat(value.path("status").asText()).isEqualTo("RETRY_WAIT");assertThat(value.path("jobId").asText()).isEqualTo(Long.toString(id));
        var next=LocalDateTime.parse(value.path("nextRetryAt").asText());
        assertThat(jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,id)).isEqualTo(next);
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,id)).isEqualTo(2);
        var cleared=jdbc.queryForMap("SELECT error_code,error_message,finished_at,lease_owner,lease_until,heartbeat_at FROM ops_index_job WHERE id=?",id);
        assertThat(cleared.values()).containsOnlyNulls();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,VERSION+n)).isEqualTo("FAILED");
        var audit=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.nextRetryAt')) AS next_at,JSON_EXTRACT(after_json,'$.retryCount') AS retry_count FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Long.toString(id));
        assertThat(audit.get("actor_role_code")).isEqualTo(role);assertThat(audit.get("trace_id")).isEqualTo(root.path("traceId").asText());
        assertThat(audit.get("next_at")).isEqualTo(next.toString());assertThat(audit.get("retry_count").toString()).isEqualTo("2");
        assertThat(audits(n)).isEqualTo(1);
    }
    List<Map<String,Object>> state(int n) {
        return jdbc.queryForList("SELECT j.status,j.retry_count,j.next_retry_at,j.error_code,j.error_message,j.finished_at,j.lease_owner,j.lease_until,j.heartbeat_at,v.status AS version_status,v.error_code AS version_error,s.status AS source_status,s.deleted_at FROM ops_index_job j JOIN ai_knowledge_version v ON v.id=j.knowledge_version_id JOIN ai_knowledge_source s ON s.id=v.source_id WHERE j.id=?",JOB+n);
    }
    int audits(int n){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Integer.class,Long.toString(JOB+n));}
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    void seed() {
        String hash=encoder.encode(PASSWORD);
        for(var row:Map.of(997001L,"knowledge_retry_admin",997002L,"knowledge_retry_operator",997003L,"knowledge_retry_faq",997004L,"knowledge_retry_service",997005L,"knowledge_retry_customer").entrySet())
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic knowledge retry','ACTIVE')",row.getKey(),row.getValue(),hash);
        for(var row:Map.of(997001L,"PLATFORM_ADMIN",997002L,"PRODUCT_OPERATOR",997003L,"CUSTOMER_SERVICE",997004L,"CUSTOMER_SERVICE",997005L,"CUSTOMER").entrySet())
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (997010,'KNOWLEDGE_RETRY_FIXTURE','Synthetic extra grant','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (997004,997010),(997005,997010)");
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 997010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
        for(int n=0;n<10;n++) {
            jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by,deleted_at) VALUES (?,?,'FAQ','Synthetic knowledge retry',?,997001,?)",SOURCE+n,"KNOWLEDGE-RETRY-"+n,n==6?"DISABLED":"ENABLED",n==7?LocalDateTime.of(2026,10,28,0,0):null);
            jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,error_code,error_message) VALUES (?,?,1,'Synthetic reviewed content',UNHEX(SHA2(?,256)),?,'DOCUMENT_PARSE_FAILED','synthetic version failure')",VERSION+n,SOURCE+n,"knowledge-retry-"+n,n==5?"ACTIVE":"FAILED");
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,progress_percent,retry_count,max_retry,error_code,error_message,finished_at,lease_owner,lease_until,heartbeat_at) VALUES (?,?,UNHEX(LPAD(HEX(?),64,'0')),'KNOWLEDGE_INDEX',?,?,'FAILED',20,?,3,'DOCUMENT_PARSE_FAILED','private upstream storage detail',UTC_TIMESTAMP(3),'stale-worker',UTC_TIMESTAMP(3),UTC_TIMESTAMP(3))",JOB+n,"KB-RETRY-"+n,JOB+n,VERSION+n,n==8?"DONE":"PARSE",n==4?3:1);
        }
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,stage,status,retry_count,max_retry) VALUES (?,'KB-RETRY-FULL',UNHEX(LPAD(HEX(?),64,'0')),'FULL_REBUILD','DONE','FAILED',1,3)",JOB+10,JOB+10);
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
        assertThat(result.body()).doesNotContain(PASSWORD,"password_hash","jdbc:","SIGNAL SQLSTATE","synthetic retry audit rejection","leaseToken","private upstream storage detail");
        return result;
    }
    @AfterEach void save()throws Exception {
        var p=Path.of("target/gates/knowledge-index-job-retry-http.json");Files.createDirectories(p.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual JWT current-role/grant checks, knowledge retry lifecycle and audit atomicity, concurrent CAS and post-update grant revocation",
                "limitations","Synthetic failed inline versions, lifecycle/grant/audit-trigger faults and local pool exhaustion; workers disabled so accepted means queued, not indexing, publication or model calls."));
    }
}
