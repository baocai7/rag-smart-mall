package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobScheduler;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.test.KnowledgeFailureFixtures;
import com.example.smartmall.test.KnowledgeFailureFixtures.Failure;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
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
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-failure-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class KnowledgeFailureRedactionHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PASSWORD="SyntheticFailure123!",VERSIONS="/admin/knowledge/versions?sourceId=995300",JOBS="/admin/knowledge/jobs";
    static final long SOURCE=995300,VERSION=995400,JOB=995500;
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false)
            .withDatabaseName("knowledge_failure_http_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    @DynamicPropertySource static void props(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired ModelCallBudgetStatusPort budget;
    final HttpClient http=HttpClient.newHttpClient();
    final List<Map<String,Object>> requests=new ArrayList<>();
    final Map<String,Object> facts=new LinkedHashMap<>();
    final List<Failure> fixtures=new ArrayList<>();
    boolean completed;

    @Test void historicalDiagnosticsRemainInDatabaseButNeverReachVersionOrTaskResponses()throws Exception {
        fixtures.addAll(KnowledgeFailureFixtures.known());fixtures.addAll(KnowledgeFailureFixtures.unknown());
        fixtures.add(new Failure(null,null,null));fixtures.add(new Failure(null,null,null));seed();
        var versionBefore=jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id");
        var jobBefore=jdbc.queryForList("SELECT * FROM ops_index_job ORDER BY id");
        String admin=login("failure_admin"),operator=login("failure_operator"),faq=login("failure_faq"),service=login("failure_service"),customer=login("failure_customer");
        for(var row:List.of(new Object[]{"anonymous",null,401},new Object[]{"faq-only",faq,403},new Object[]{"wrong-role",customer,403})){
            String name=(String)row[0],token=(String)row[1];int status=(Integer)row[2];
            get(name+"-version-list",VERSIONS,token,status);get(name+"-job-list",JOBS,token,status);get(name+"-job-detail",JOBS+"/"+JOB,token,status);
        }
        var versions=data(get("operator-all-version-errors",VERSIONS+"&size=100",operator,200));
        assertThat(versions.path("total").asInt()).isEqualTo(fixtures.size());assertThat(versions.path("items").size()).isEqualTo(fixtures.size());
        assertVersionRows(versions.path("items"));
        assertVersionRows(data(get("explicit-service-all-version-errors",VERSIONS+"&size=100",service,200)).path("items"));
        assertVersionRows(data(get("administrator-all-version-errors",VERSIONS+"&size=100",admin,200)).path("items"));
        var pageOne=data(get("redacted-version-page-one",VERSIONS+"&page=1&size=7",operator,200));
        var pageTwo=data(get("redacted-version-page-two",VERSIONS+"&page=2&size=7",operator,200));
        assertThat(pageOne.path("total").asInt()).isEqualTo(fixtures.size());assertThat(pageTwo.path("total").asInt()).isEqualTo(fixtures.size());
        assertThat(pageOne.path("page").asInt()).isEqualTo(1);assertThat(pageTwo.path("page").asInt()).isEqualTo(2);
        assertThat(pageOne.path("items").size()).isEqualTo(7);assertThat(pageTwo.path("items").size()).isEqualTo(7);
        assertVersionRows(pageOne.path("items"));assertVersionRows(pageTwo.path("items"));
        assertThat(pageOne.path("items").get(6).path("versionNo").asInt()).isGreaterThan(pageTwo.path("items").get(0).path("versionNo").asInt());
        var failed=data(get("failed-version-filter",VERSIONS+"&status=FAILED&size=100",operator,200));
        assertThat(failed.path("total").asInt()).isEqualTo(fixtures.size()-2);assertVersionRows(failed.path("items"));
        var review=data(get("review-version-filter",VERSIONS+"&status=NEEDS_REVIEW",operator,200));
        assertThat(review.path("total").asInt()).isEqualTo(1);assertVersionRows(review.path("items"));

        var jobs=data(get("operator-all-task-errors",JOBS+"?size=100",operator,200));
        assertThat(jobs.path("total").asInt()).isEqualTo(fixtures.size());assertThat(jobs.path("items").size()).isEqualTo(fixtures.size());
        for(var row:jobs.path("items"))assertJob(row);
        assertJob(data(get("explicit-service-task-detail",JOBS+"/"+JOB,service,200)));
        assertJob(data(get("administrator-task-detail",JOBS+"/"+JOB,admin,200)));
        var byVersion=data(get("task-version-filter",JOBS+"?versionId="+VERSION,operator,200));assertThat(byVersion.path("total").asInt()).isEqualTo(1);assertJob(byVersion.path("items").get(0));
        for(int n=0;n<fixtures.size();n++)assertJob(data(get("task-detail-case-"+n,JOBS+"/"+(JOB+n),operator,200)));

        revoke();try {
            get("warm-revoked-version-list",VERSIONS,operator,403);get("warm-revoked-task-list",JOBS,operator,403);get("warm-revoked-task-detail",JOBS+"/"+JOB,operator,403);
        }finally{restore();}
        try(var first=dataSource.getConnection();var second=dataSource.getConnection()){
            assertThat(first.isValid(1)).isTrue();assertThat(second.isValid(1)).isTrue();
            get("sql-unavailable-version-list",VERSIONS,operator,503);get("sql-unavailable-task-list",JOBS,operator,503);get("sql-unavailable-task-detail",JOBS+"/"+JOB,operator,503);
        }
        assertVersionRows(data(get("restored-version-list",VERSIONS+"&size=100",operator,200)).path("items"));
        var restored=data(get("restored-task-list",JOBS+"?size=100",operator,200));for(var row:restored.path("items"))assertJob(row);
        assertJob(data(get("restored-task-detail",JOBS+"/"+JOB,operator,200)));get("missing-task-detail",JOBS+"/999999999",operator,404);
        assertThat(jdbc.queryForList("SELECT * FROM ai_knowledge_version ORDER BY id")).usingRecursiveComparison().isEqualTo(versionBefore);
        assertThat(jdbc.queryForList("SELECT * FROM ops_index_job ORDER BY id")).usingRecursiveComparison().isEqualTo(jobBefore);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,SOURCE)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role_permission rp ON rp.role_id=ur.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE ur.user_id=995004 AND p.permission_code IN ('catalog:manage','index-job:manage')",Integer.class)).isZero();
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        facts.putAll(Map.of("knownFailureKinds",21,"unknownFailureCases",8,"orphanDiagnosticRows",1,"cleanNoFailureRows",1,"preservedVersionRows",31,"preservedTaskRows",31,"sourceVersion",0,"newAuditRows",0,"newModelBudgetAttempts",0));
        facts.put("diagnosticsRetainedInDatabase",true);facts.put("responseMetadataAndPaginationPreserved",true);facts.put("noRawDiagnosticsInRecordedResponses",true);completed=true;
    }
    void assertVersionRows(JsonNode rows){
        for(var row:rows){int n=Math.toIntExact(Long.parseLong(row.path("id").asText())-VERSION);assertFailure(row,n);
            assertThat(row.path("sourceId").asText()).isEqualTo(Long.toString(SOURCE));assertThat(row.path("versionNo").asInt()).isEqualTo(n+1);
            assertThat(row.path("status").asText()).isEqualTo(n==fixtures.size()-1?"UPLOADED":n==1?"NEEDS_REVIEW":"FAILED");
            assertThat(row.path("parserVersion").asText()).isEqualTo("synthetic-parser-v1");assertThat(row.path("contentHash").asText()).matches("[0-9a-f]{64}");
            assertThat(row.path("pageCount").asInt()).isEqualTo(2);assertThat(row.path("charCount").asInt()).isEqualTo(42);assertThat(row.path("chunkCount").asInt()).isEqualTo(3);
            assertThat(row.path("createdAt").asText()).isNotBlank();assertThat(row.path("updatedAt").asText()).isNotBlank();
        }
    }
    void assertJob(JsonNode row){int n=Math.toIntExact(Long.parseLong(row.path("id").asText())-JOB);assertFailure(row,n);
        assertThat(row.path("jobNo").asText()).isEqualTo("KB-REDACTION-"+n);assertThat(row.path("versionId").asText()).isEqualTo(Long.toString(VERSION+n));
        assertThat(row.path("stage").asText()).isEqualTo("PARSE");assertThat(row.path("status").asText()).isEqualTo(n==fixtures.size()-1?"PENDING":"FAILED");
        assertThat(row.path("retryCount").asInt()).isZero();assertThat(row.path("maxRetry").asInt()).isEqualTo(3);
    }
    void assertFailure(JsonNode row,int n){var expected=fixtures.get(n);assertThat(row.path("errorCode").asText(null)).isEqualTo(expected.publicCode());assertThat(row.path("errorMessage").asText(null)).isEqualTo(expected.publicMessage());}
    void seed(){
        String hash=encoder.encode(PASSWORD);
        for(var row:Map.of(995001L,"failure_admin",995002L,"failure_operator",995003L,"failure_faq",995004L,"failure_service",995005L,"failure_customer").entrySet())jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic failures','ACTIVE')",row.getKey(),row.getValue(),hash);
        for(var row:Map.of(995001L,"PLATFORM_ADMIN",995002L,"PRODUCT_OPERATOR",995003L,"CUSTOMER_SERVICE",995004L,"CUSTOMER_SERVICE",995005L,"CUSTOMER").entrySet())jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (995010,'KNOWLEDGE_FAILURE_FIXTURE','Synthetic explicit knowledge grant','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (995004,995010),(995005,995010)");
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 995010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,created_by) VALUES (?,'FAILURE-REDACTION','FAQ','Synthetic historical errors',995001)",SOURCE);
        for(int n=0;n<fixtures.size();n++){
            var value=fixtures.get(n);boolean clean=n==fixtures.size()-1;String content="Synthetic historical content "+n;
            jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,parser_version,page_count,char_count,chunk_count,error_code,error_message) VALUES (?,?,?,?,UNHEX(SHA2(?,256)),?,'synthetic-parser-v1',2,42,3,?,?)",VERSION+n,SOURCE,n+1,content,content,clean?"UPLOADED":n==1?"NEEDS_REVIEW":"FAILED",value.storedCode(),clean?null:KnowledgeFailureFixtures.DIAGNOSTIC);
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,retry_count,max_retry,error_code,error_message) VALUES (?,?,UNHEX(LPAD(HEX(?),64,'0')),'KNOWLEDGE_INDEX',?,'PARSE',?,0,3,?,?)",JOB+n,"KB-REDACTION-"+n,JOB+n,VERSION+n,clean?"PENDING":"FAILED",value.storedCode(),clean?null:KnowledgeFailureFixtures.DIAGNOSTIC);
        }
    }
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    String login(String account)throws Exception {return data(send("login","POST","/auth/login",null,JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)),200)).path("accessToken").asText();}
    JsonNode data(HttpResponse<String> response)throws Exception {return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> get(String name,String path,String token,int status)throws Exception{return send(name,"GET",path,token,null,status);}
    HttpResponse<String> send(String name,String method,String path,String token,String body,int status)throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));
        if(token!=null)builder.header("Authorization","Bearer "+token);if(body!=null)builder.header("Content-Type","application/json").header("Origin","http://localhost:5173");
        var response=http.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200&&method.equals("GET"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain(PASSWORD,KnowledgeFailureFixtures.DIAGNOSTIC,"synthetic-private","synthetic-secret","synthetic-internal-trace","provider=https://synthetic.invalid","jdbc:","HikariPool","SQLTransientConnectionException");return response;
    }
    @AfterEach void save()throws Exception {
        var path=Path.of("target/gates/knowledge-failure-redaction-http.json");Files.createDirectories(path.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
            "scope","Actual login/JWT/MySQL/Redis; seeded historical raw diagnostics; version list/page/filter and task list/detail responses; current role and SQL failure boundaries",
            "limitations","Synthetic historical records; workers disabled; no new parser/provider/storage failure, real secret, UI or full system acceptance. Raw diagnostics/codes are retained in SQL fixture but omitted from this artifact."));
    }
}
