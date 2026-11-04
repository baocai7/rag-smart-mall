package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.admin.application.*;
import com.example.smartmall.admin.infrastructure.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Existing B21 routes: real reads/writes plus independently committed grants/configuration races. */
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.model.daily-budget.chat-calls=2", "smart-mall.model.daily-budget.embedding-calls=3", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173", "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=", "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
class PlatformSettingsAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticSettingsAuthority123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("platform_settings_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", MYSQL::getJdbcUrl); r.add("spring.datasource.username", MYSQL::getUsername); r.add("spring.datasource.password", MYSQL::getPassword);
        r.add("spring.data.redis.host", REDIS::getHost); r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379)); r.add("spring.data.redis.password", () -> "");
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey); r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired ModelBudgetSettingsService budgets;
    @Autowired ChatTimeoutSettingsService chatTimeout;
    @Autowired AssistantEntrySettingsService entries;
    @Autowired AssistantRequestRateSettingsService rates;
    @Autowired AnswerCitationSettingsService citationLimits;
    @Autowired OrderPaymentRetentionSettingsService retention;
    @Autowired KnowledgeRetrievalSettingsService retrievalSettings;
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcModelBudgetSettingsRepository budgetRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcChatTimeoutSettingsRepository chatRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcAssistantEntrySettingsRepository entryRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcAssistantRequestRateSettingsRepository rateRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcAnswerCitationSettingsRepository citationRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcOrderPaymentRetentionSettingsRepository retentionRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcKnowledgeRetrievalSettingsRepository retrievalRepository;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> requests = Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts = new LinkedHashMap<>();
    final AtomicReference<Fault> fault = new AtomicReference<>(Fault.NONE);
    final AtomicReference<Kind> subject = new AtomicReference<>();
    final AtomicInteger readRevocations = new AtomicInteger(), writeRevocations = new AtomicInteger(), races = new AtomicInteger();
    String admin;
    boolean completed;
    enum Fault { NONE, READ_REVOKE, WRITE_REVOKE, READ_PUBLISH_RACE }
    enum Kind {
        BUDGET("model-call-budget-settings", "model.daily-call-budget", "MODEL_CALL_BUDGET_SETTINGS"),
        CHAT("chat-timeout-settings", "model.chat-request-timeout", "CHAT_REQUEST_TIMEOUT_SETTINGS"),
        ENTRY("assistant-entry-settings", "assistant.entry-flags", "ASSISTANT_ENTRY_FLAGS"),
        RATE("assistant-request-rate-settings", "assistant.hourly-request-limits", "ASSISTANT_REQUEST_RATE_SETTINGS"),
        CITATION("answer-citation-settings", "rag.answer-citation-limit", "ANSWER_CITATION_SETTINGS"),
        RETENTION("order-payment-retention-settings", "trade.pending-payment-retention", "ORDER_PAYMENT_RETENTION_SETTINGS"),
        RETRIEVAL("knowledge-retrieval-settings", "rag.knowledge-retrieval-policy", "KNOWLEDGE_RETRIEVAL_SETTINGS");
        final String route, key, target;
        Kind(String route,String key,String target){this.route=route;this.key=key;this.target=target;}
        String path(){return "/admin/platform/"+route;}
    }

    @Test @Timeout(150)
    void rechecksCurrentAuthorityAndRejectsMixedSnapshotsAcrossAllAcceptedSettings() throws Exception {
        seed(); admin=login("settings_authority_admin"); String operator=login("settings_authority_operator");
        installFaults();
        try {
            for(Kind kind:Kind.values()) {
                var initial=data(send("initial-default-"+kind,"GET",kind.path(),admin,null,200));
                assertThat(initial.path("effective").path("version").asInt()).isZero();
                send("anonymous-read-"+kind,"GET",kind.path(),null,null,401);
                send("operator-cannot-manage-"+kind,"GET",kind.path(),operator,null,403);
                accepted(kind,send("initial-publication-"+kind,"POST",kind.path(),admin,body(kind,0),200),1);
                var before=snapshot(kind);
                arm(kind,Fault.READ_REVOKE);
                try {withheld(send("actual-history-read-then-grant-revoked-"+kind,"GET",kind.path(),admin,null,403)); assertThat(fault).hasValue(Fault.NONE);}
                finally {restore();}
                assertThat(snapshot(kind)).usingRecursiveComparison().isEqualTo(before);
                assertThat(data(send("read-restored-"+kind,"GET",kind.path(),admin,null,200)).path("effective").path("version").asInt()).isEqualTo(1);
                arm(kind,Fault.WRITE_REVOKE);
                try {withheld(send("actual-audit-write-then-grant-revoked-"+kind,"POST",kind.path(),admin,body(kind,1),403)); assertThat(fault).hasValue(Fault.NONE);}
                finally {restore();}
                assertThat(snapshot(kind)).usingRecursiveComparison().isEqualTo(before);
                assertThat(count(kind)).isEqualTo(1);assertThat(audits(kind)).isEqualTo(1);
                arm(kind,Fault.READ_PUBLISH_RACE);
                withheld(send("concurrent-committed-publication-prevents-mixed-snapshot-"+kind,"GET",kind.path(),admin,null,409));
                assertThat(fault).hasValue(Fault.NONE);
                var stable=data(send("consistent-read-after-publication-"+kind,"GET",kind.path(),admin,null,200));
                assertThat(stable.path("effective").path("version").asInt()).isEqualTo(2);assertThat(stable.path("history").size()).isEqualTo(2);
                assertThat(stable.path("history").get(0).path("version").asInt()).isEqualTo(2);assertThat(stable.path("history").get(0).path("status").asText()).isEqualTo("ACTIVE");
                assertThat(count(kind)).isEqualTo(2);assertThat(audits(kind)).isEqualTo(2);
            }
            try(var heldA=jdbc.getDataSource().getConnection();var heldB=jdbc.getDataSource().getConnection();var heldC=jdbc.getDataSource().getConnection();var heldD=jdbc.getDataSource().getConnection()) {
                withheld(send("database-outage-withholds-snapshot","GET",Kind.BUDGET.path(),admin,null,503));
            }
            send("database-restored-snapshot","GET",Kind.BUDGET.path(),admin,null,200);
            assertThat(budgets.current()).isEqualTo(new ModelCallBudgetLimits(8,12));
            assertThat(chatTimeout.current()).isEqualTo(Duration.ofSeconds(6));
            assertThat(entries.capabilities()).isEqualTo(new AssistantEntryFlags(false,true,false));
            assertThat(redis.hasKey("smart-mall:model:{daily-budget}:CHAT")).isFalse();assertThat(redis.hasKey("smart-mall:model:{daily-budget}:EMBEDDING")).isFalse();
            assertThat(rates.current()).isEqualTo(new AssistantRequestRateLimits(8,12));
            assertThat(citationLimits.current()).isEqualTo(new AnswerCitationLimit(6));
            assertThat(retention.current()).isEqualTo(new OrderPaymentRetention(31));
            assertThat(retrievalSettings.current()).isEqualTo(new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.6"),6,8));
            assertThat(readRevocations).hasValue(7);assertThat(writeRevocations).hasValue(7);assertThat(races).hasValue(7);
            facts.put("settingKinds",7);facts.put("finalVersionsPerKey",2);facts.put("durableVersions",14);facts.put("durableAuditRows",14);facts.put("readAfterCommittedRevocationsWithheld",readRevocations.get());facts.put("writtenAuditRevocationsRolledBack",writeRevocations.get());facts.put("concurrentPublishedSnapshotsRejected",races.get());facts.put("runtimeConsumersRetainFinalValues",true);facts.put("newModelBudgetCounters",0);
            completed=true;
        } finally {
            restore();fault.set(Fault.NONE);
            var output=Path.of("target/gates/platform-settings-authority-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Budget/chat-timeout/entry/hourly-rate/citation/payment-retention/knowledge-retrieval settings HTTP, real SQL read/audit barriers, independently committed grant revocation and publication races","limitations","Synthetic local MySQL/Redis; last check/commit/response windows remain, not permanent atomic revocation. No Embedding-timeout protected patch, provider calls, arbitrary external DB mutation, multi-instance or production capacity proof."));
        }
    }

    void installFaults() {
        doAnswer(inv->history(Kind.BUDGET,inv)).when(budgetRepository).history();
        doAnswer(inv->history(Kind.CHAT,inv)).when(chatRepository).history();
        doAnswer(inv->history(Kind.ENTRY,inv)).when(entryRepository).history();
        doAnswer(inv->history(Kind.RATE,inv)).when(rateRepository).history();
        doAnswer(inv->history(Kind.CITATION,inv)).when(citationRepository).history();
        doAnswer(inv->history(Kind.RETENTION,inv)).when(retentionRepository).history();
        doAnswer(inv->history(Kind.RETRIEVAL,inv)).when(retrievalRepository).history();
        doAnswer(inv->audit(Kind.BUDGET,inv)).when(budgetRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        doAnswer(inv->audit(Kind.CHAT,inv)).when(chatRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        doAnswer(inv->audit(Kind.ENTRY,inv)).when(entryRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        doAnswer(inv->audit(Kind.RATE,inv)).when(rateRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        doAnswer(inv->audit(Kind.CITATION,inv)).when(citationRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        doAnswer(inv->audit(Kind.RETENTION,inv)).when(retentionRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        doAnswer(inv->audit(Kind.RETRIEVAL,inv)).when(retrievalRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
    }
    Object history(Kind kind,InvocationOnMock invocation) throws Throwable {
        Object result=invocation.callRealMethod();
        if(subject.get()!=kind)return result;
        if(fault.compareAndSet(Fault.READ_REVOKE,Fault.NONE)) {
            assertReadCommitted();CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);readRevocations.incrementAndGet();
        }else if(fault.compareAndSet(Fault.READ_PUBLISH_RACE,Fault.NONE)) {
            assertReadCommitted();
            accepted(kind,CompletableFuture.supplyAsync(()->{
                try{return send("independent-publication-during-read-"+kind,"POST",kind.path(),admin,body(kind,1),200);}catch(Exception failure){throw new CompletionException(failure);}
            }).get(8,TimeUnit.SECONDS),2);races.incrementAndGet();
        }
        return result;
    }
    Object audit(Kind kind,InvocationOnMock invocation) throws Throwable {
        Object result=invocation.callRealMethod();
        if(subject.get()==kind && fault.compareAndSet(Fault.WRITE_REVOKE,Fault.NONE)) {
            assertReadCommitted();assertThat(count(kind)).isEqualTo(2);assertThat(audits(kind)).isEqualTo(2);
            CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);writeRevocations.incrementAndGet();
        }
        return result;
    }
    void assertReadCommitted(){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()).isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);}
    void arm(Kind kind,Fault value){subject.set(kind);fault.set(value);}
    Map<String,Object> body(Kind kind,int expected){
        var body=new LinkedHashMap<String,Object>();body.put("confirmed",true);body.put("expectedVersion",expected);
        switch(kind){case RETRIEVAL->{body.put("similarityThreshold",new java.math.BigDecimal("0.6"));body.put("bm25TopK",5+expected);body.put("knnTopK",7+expected);}case RETENTION->body.put("orderRetentionMinutes",30+expected);case CITATION->body.put("maxCitations",5+expected);case RATE->{body.put("guestRequestsPerHour",7+expected);body.put("userRequestsPerHour",11+expected);}case BUDGET->{body.put("chatCalls",7+expected);body.put("embeddingCalls",11+expected);}case CHAT->body.put("requestTimeoutSeconds",5+expected);case ENTRY->{body.put("aiChat",expected==0);body.put("aiGuide",true);body.put("guestAiChat",expected==0);}}
        return body;
    }
    void seed(){
        for(int i=0;i<2;i++){long id=997101+i;String name=i==0?"settings_authority_admin":"settings_authority_operator",role=i==0?"PLATFORM_ADMIN":"PRODUCT_OPERATOR";
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic settings authority','ACTIVE')",id,name,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);}
    }
    String login(String account)throws Exception{return data(send("login-"+account,"POST","/auth/login",null,Map.of("account",account,"password",PASSWORD),200)).path("accessToken").asText();}
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='config:manage'");}
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='config:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
    int count(Kind kind){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,kind.key);}
    int audits(Kind kind){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type=?",Integer.class,kind.target);}
    Map<String,Object> snapshot(Kind kind){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",kind.key),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type=? ORDER BY id",kind.target));}
    void accepted(Kind kind,HttpResponse<String> response,int version)throws Exception {
        var root=JSON.readTree(response.body());assertThat(root.path("data").path("version").asInt()).isEqualTo(version);
        var row=jdbc.queryForMap("SELECT a.trace_id,a.actor_user_id,a.actor_role_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type=? AND c.config_key=? AND c.version_no=?",kind.target,kind.key,version);
        assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());assertThat(row.get("actor_user_id").toString()).isEqualTo("997101");assertThat(row.get("actor_role_code")).isEqualTo("PLATFORM_ADMIN");
    }
    void withheld(HttpResponse<String> response)throws Exception {assertThat(JSON.readTree(response.body()).has("data")).isFalse();assertThat(response.body()).doesNotContain("\"history\"","\"effective\"");}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpResponse<String> send(String name,String method,String path,String token,Object body,int status)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15));if(token!=null)request.header("Authorization","Bearer "+token);if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(status);if(status==200&&path.startsWith("/admin/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(!path.equals("/auth/login"))assertThat(response.body()).doesNotContain(PASSWORD,"jdbc:","synthetic private","HikariPool","SQLTransientConnectionException");return response;
    }
}
