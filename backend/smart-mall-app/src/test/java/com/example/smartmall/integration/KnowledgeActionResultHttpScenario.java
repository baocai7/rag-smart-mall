package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.test.KnowledgeActionPayloads;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Fourth sequential phase; exact actor/action/consent receipts survive a lost post-commit response. */
final class KnowledgeActionResultHttpScenario {
    final KnowledgePublicationJourneyHttpIT p;
    final List<Map<String,Object>> requests = new ArrayList<>();
    final Map<String,Object> facts = new LinkedHashMap<>();
    final AtomicBoolean loseResponse = new AtomicBoolean(true), revokeAfterRead = new AtomicBoolean();
    final AtomicInteger observations = new AtomicInteger(), verificationReads = new AtomicInteger();
    long source, version;
    boolean completed;
    KnowledgeActionResultHttpScenario(KnowledgePublicationJourneyHttpIT parent) { p=parent; }

    void run(long sourceId,String faqOnly) throws Exception {
        source=sourceId;
        version=p.jdbc.queryForObject("SELECT id FROM ai_knowledge_version WHERE source_id=? AND status='ACTIVE'",Long.class,source);
        int embeddings=KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(), chats=KnowledgePublicationJourneyHttpIT.CHATS.get();
        try {
            assertThat(sourceVersion()).isEqualTo(11);assertThat(audits()).isEqualTo(11);
            doAnswer(inv->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();verificationReads.incrementAndGet();return inv.callRealMethod();})
                    .when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            doAnswer(inv->{
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                Object result=inv.callRealMethod();observations.incrementAndGet();
                if(revokeAfterRead.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
                return result;
            }).when(p.actionReceipts).observe(anyLong(),any(KnowledgeVersionActionConsent.class));
            var disable=KnowledgeActionPayloads.body(version,"disable",11);
            lookup("not-yet-observed-does-not-mean-failed","disable",p.operator,disable,200,"UNCONFIRMED");
            lookup("anonymous-result-denied","disable",null,disable,401,null);
            lookup("faq-role-cannot-read-publication-receipt","disable",faqOnly,disable,403,null);
            call("query-actor-override-denied","disable/result?actorId=924003",p.operator,disable,400);
            call("unknown-json-field-denied","disable/result",p.operator,Map.of("expectedSourceVersion",11,"confirmation",disable.get("confirmation"),"actorId",924003),400);
            p.jdbc.execute("CREATE TRIGGER reject_knowledge_result_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='AI_KNOWLEDGE_VERSION' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic result audit rejection'; END IF; END");
            try {
                call("rejected-audit-does-not-commit","disable",p.operator,disable,503);
                lookup("rolled-back-action-is-unconfirmed","disable",p.operator,disable,200,"UNCONFIRMED");
                assertThat(sourceVersion()).isEqualTo(11);assertThat(audits()).isEqualTo(11);
            } finally {p.jdbc.execute("DROP TRIGGER reject_knowledge_result_audit");}
            doAnswer(inv->{
                Object result=inv.callRealMethod();
                if(loseResponse.compareAndSet(true,false)) {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                    assertThat(CompletableFuture.supplyAsync(this::sourceVersion).get(5,TimeUnit.SECONDS)).isEqualTo(12);
                    assertThat(CompletableFuture.supplyAsync(this::audits).get(5,TimeUnit.SECONDS)).isEqualTo(12);
                    throw new DataAccessResourceFailureException("synthetic response acknowledgement lost after committed publication transaction");
                }
                return result;
            }).when(p.publication).disable(anyLong(),anyInt(),any(CurrentPrincipal.class),any(KnowledgeVersionActionConsent.class));
            call("committed-disable-response-lost","disable",p.operator,disable,503);
            assertThat(loseResponse).isFalse();assertThat(sourceVersion()).isEqualTo(12);assertThat(p.state(version)).isEqualTo("DISABLED");
            var first=lookup("exact-original-disable-commit-proven","disable",p.operator,disable,200,"COMMITTED");
            assertThat(first.path("receipt").path("result").path("sourceVersion").asInt()).isEqualTo(12);
            assertThat(first.path("receipt").path("result").path("status").asText()).isEqualTo("DISABLED");
            call("old-mutation-retry-still-conflicts","disable",p.operator,disable,409);
            var rollback=KnowledgeActionPayloads.body(version,"rollback",12);rollback.put("reason","  合成结果核实\r\n恢复当前资料 😀  ");
            call("later-confirmed-rollback","rollback",p.operator,rollback,200);
            var historical=lookup("historical-commit-distinct-from-current-active","disable",p.operator,disable,200,"COMMITTED");
            assertThat(historical.path("receipt")).isEqualTo(first.path("receipt"));
            assertThat(historical.path("observedVersionStatus").asText()).isEqualTo("ACTIVE");assertThat(historical.path("observedSourceVersion").asInt()).isEqualTo(13);
            lookup("normalized-reason-matches-original","rollback",p.operator,Map.of("expectedSourceVersion",12,"confirmation",rollback.get("confirmation"),"reason","合成结果核实\n恢复当前资料 😀"),200,"COMMITTED");
            var different=new LinkedHashMap<>(rollback);different.put("reason","Different synthetic reason");
            lookup("other-reason-cannot-borrow-receipt","rollback",p.operator,different,200,"UNCONFIRMED");
            String admin=p.data(p.call("result-admin-login","POST","/auth/login",null,Map.of("account","knowledge_authority_admin","password",KnowledgePublicationJourneyHttpIT.PASSWORD),200,null)).path("accessToken").asText();
            requests.add(Map.of("case","admin-login","status",200));
            lookup("administrator-cannot-borrow-other-actor-receipt","disable",admin,disable,200,"UNCONFIRMED");
            revoke();
            try {lookup("warm-current-grant-revoked","disable",p.operator,disable,403,null);}finally{restore();}
            lookup("current-grant-restored","disable",p.operator,disable,200,"COMMITTED");
            revokeAfterRead.set(true);
            try {lookup("real-read-then-committed-revocation-withholds-receipt","disable",p.operator,disable,403,null);assertThat(revokeAfterRead).isFalse();}finally{restore();}
            lookup("read-after-restoration-proves-unchanged-receipt","disable",p.operator,disable,200,"COMMITTED");
            var beforeOutage=snapshot();
            try(var heldFirst=p.jdbc.getDataSource().getConnection();var heldSecond=p.jdbc.getDataSource().getConnection();var heldThird=p.jdbc.getDataSource().getConnection();var heldFourth=p.jdbc.getDataSource().getConnection()) {
                var response=call("unavailable-database-is-not-unconfirmed","disable/result",p.operator,disable,503);
                assertThat(response.body()).doesNotContain("UNCONFIRMED","COMMITTED","HikariPool","SQLTransientConnectionException");
            }
            assertThat(snapshot()).isEqualTo(beforeOutage);
            lookup("database-restored-original-receipt-still-visible","disable",p.operator,disable,200,"COMMITTED");
            assertThat(sourceVersion()).isEqualTo(13);assertThat(audits()).isEqualTo(13);
            assertThat(verificationReads).hasValue(1);assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings);assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
            facts.put("sourceVersion",13);facts.put("versionAudits",13);facts.put("newSuccessfulActions",2);facts.put("newModelHttpCalls",0);facts.put("verificationReadsForMutationOnly",verificationReads.get());facts.put("repositoryObservationsWithoutSqlTransaction",observations.get());facts.put("lostResponseAfterCommitVerifiedByIndependentConnection",true);facts.put("receiptQueriesChangeNoVersionSourceOrAudit",true);facts.put("historicalReceiptSurvivesLaterAction",true);facts.put("readAfterRevocationWithheld",true);facts.put("databaseOutageNeverBecomesUnconfirmed",true);
            completed=true;
        } finally {
            restore();
            doCallRealMethod().when(p.publication).disable(anyLong(),anyInt(),any(CurrentPrincipal.class),any(KnowledgeVersionActionConsent.class));
            doCallRealMethod().when(p.actionReceipts).observe(anyLong(),any(KnowledgeVersionActionConsent.class));
            doCallRealMethod().when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            var output=Path.of("target/gates/knowledge-action-result-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
            KnowledgePublicationJourneyHttpIT.JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Fourth sequential real HTTP phase, already committed MySQL transaction with injected post-commit response loss, exact actor/consent audit observation and later state changes","limitations","Controlled response failure, not OS death or arbitrary transaction commit uncertainty. UNCONFIRMED never proves non-commit. No automatic mutation replay, production provider, multi-instance or browser acceptance."));
        }
    }
    JsonNode lookup(String name,String operation,String token,Object body,int status,String observation) throws Exception {
        var before=snapshot();int esReads=verificationReads.get();var response=call(name,operation+"/result",token,body,status);
        assertThat(snapshot()).isEqualTo(before);assertThat(verificationReads.get()).isEqualTo(esReads);
        var data=p.data(response);
        if(observation!=null) {
            assertThat(data.path("observation").asText()).isEqualTo(observation);
            if(observation.equals("UNCONFIRMED"))assertThat(data.path("receipt").isNull()).isTrue();
            else assertThat(data.path("receipt").path("auditId").asText()).matches("[1-9][0-9]*");
        }else assertThat(response.body()).doesNotContain("auditId","recordedAt","COMMITTED");
        return data;
    }
    HttpResponse<String> call(String name,String action,String token,Object body,int status) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/api/v1/admin/knowledge/versions/"+version+"/"+action))
                .timeout(Duration.ofSeconds(20)).header("Origin","http://localhost:5173").header("Content-Type","application/json");
        if(token!=null)request.header("Authorization","Bearer "+token);
        var response=p.http.send(request.POST(HttpRequest.BodyPublishers.ofString(KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain(KnowledgePublicationJourneyHttpIT.PASSWORD,"jdbc:","synthetic result audit rejection","合成结果核实","reasonSha256","confirmationSha256");return response;
    }
    Map<String,Object> snapshot() {return Map.of("versions",p.jdbc.queryForList("SELECT id,status,published_by,published_at,disabled_at,updated_at FROM ai_knowledge_version WHERE source_id=? ORDER BY id",source),"source",p.jdbc.queryForList("SELECT version,status,updated_at FROM ai_knowledge_source WHERE id=?",source),"audits",audits());}
    int sourceVersion(){return p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source);}
    int audits(){return p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class);}
    void revoke(){p.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission x ON x.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND x.permission_code='knowledge:manage'");}
    void restore(){p.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,x.id FROM sys_role r JOIN sys_permission x ON x.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
}
