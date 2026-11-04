package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Extends the real indexed FAQ journey with current-authority and transaction faults. */
final class KnowledgePublicationAuthorityHttpScenario {
    final KnowledgePublicationJourneyHttpIT p;
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    final AtomicInteger verificationReads=new AtomicInteger();
    final AtomicBoolean revokeAfterVerification=new AtomicBoolean();
    long kb,source;
    boolean completed;
    KnowledgePublicationAuthorityHttpScenario(KnowledgePublicationJourneyHttpIT parent){p=parent;}

    void run(long versionId,long sourceId,String faqOnly)throws Exception {
        kb=versionId;source=sourceId;
        try {execute(faqOnly);completed=true;}
        finally {
            restore();
            doCallRealMethod().when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());
            var output=Path.of("target/gates/knowledge-publication-authority-http.json");
            Files.createDirectories(output.toAbsolutePath().getParent());
            KnowledgePublicationJourneyHttpIT.JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of(
                    "completed",completed,"requests",requests,"facts",facts,
                    "scope","Current B08 authority around real ES verification and final source/version/audit transaction, extending the preceding FAQ journey",
                    "limitations","Synthetic local models and one real indexed FAQ version; separate-thread grant faults and audit trigger, not arbitrary distributed revocation or production quality/SLA."));
        }
    }
    void execute(String faqOnly)throws Exception {
        seed();
        String admin=login("knowledge_authority_admin"),service=login("knowledge_authority_service"),customer=login("knowledge_authority_customer");
        int embeddings=KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(),chats=KnowledgePublicationJourneyHttpIT.CHATS.get();
        assertThat(sourceVersion()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        doAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            Object result=inv.callRealMethod();verificationReads.incrementAndGet();
            if(revokeAfterVerification.compareAndSet(true,false)) {
                assertThat(result).isEqualTo(true);
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            return result;
        }).when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
        action("anonymous-publish",kb,"publish",3,null,401);
        for(String operation:List.of("publish","rollback","disable")) {
            action("faq-only-"+operation,kb,operation,3,faqOnly,403);
            action("knowledge-granted-service-cannot-publish-"+operation,kb,operation,3,service,403);
            action("wrong-role-with-grant-"+operation,kb,operation,3,customer,403);
        }
        var before=snapshot();
        revoke();
        try {for(String operation:List.of("publish","rollback","disable"))action("warm-jwt-revoked-"+operation,kb,operation,3,p.operator,403);}
        finally {restore();}
        assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(3);
        p.jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=924003");
        try {action("warm-user-disabled",kb,"disable",3,p.operator,403);}
        finally {p.jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=924003");}
        p.jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");
        try {action("warm-role-disabled",kb,"disable",3,p.operator,403);}
        finally {p.jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");}
        assertThat(verificationReads.get()).isZero();
        action("missing-version",9999999,"disable",3,admin,404);
        action("invalid-source-counter",kb,"disable",Integer.MAX_VALUE,admin,400);
        p.jdbc.execute("CREATE TRIGGER reject_knowledge_publication_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='AI_KNOWLEDGE_VERSION' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic publication audit rejection'; END IF; END");
        try {
            action("audit-rejection-rolls-back-disable",kb,"disable",3,p.operator,503);
            assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(3);
        } finally {p.jdbc.execute("DROP TRIGGER reject_knowledge_publication_audit");}
        accepted(action("disable-after-audit-restored",kb,"disable",3,p.operator,200),"KNOWLEDGE_VERSION_DISABLED","PRODUCT_OPERATOR",4);
        var disabled=snapshot();
        revokeAfterVerification.set(true);
        try {
            action("committed-revoke-after-real-es-verification",kb,"rollback",4,p.operator,403);
            assertThat(snapshot()).isEqualTo(disabled);assertThat(audits()).isEqualTo(4);
        } finally {restore();}
        var calls=new AtomicInteger();var once=new AtomicBoolean(true);
        doAnswer(inv -> {
            if(calls.incrementAndGet()==3&&once.compareAndSet(true,false)) {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                assertThat(p.state(kb)).isEqualTo("ACTIVE");assertThat(sourceVersion()).isEqualTo(5);
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            return inv.callRealMethod();
        }).when(p.lifecycle).currentPublisherRole(anyLong());
        try {
            action("committed-revoke-after-version-write",kb,"rollback",4,p.operator,403);
            assertThat(once.get()).isFalse();assertThat(snapshot()).isEqualTo(disabled);assertThat(audits()).isEqualTo(4);
        } finally {restore();doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());}
        accepted(action("administrator-rollback-after-revocation",kb,"rollback",4,admin,200),"KNOWLEDGE_VERSION_ROLLBACK","PLATFORM_ADMIN",5);
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->action("concurrent-disable-a",kb,"disable",5,p.operator,200,409));
            var b=pool.submit(()->action("concurrent-disable-b",kb,"disable",5,p.operator,200,409));
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
            accepted(first.statusCode()==200?first:second,"KNOWLEDGE_VERSION_DISABLED","PRODUCT_OPERATOR",6);
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        accepted(action("administrator-restores-active-version",kb,"rollback",6,admin,200),"KNOWLEDGE_VERSION_ROLLBACK","PLATFORM_ADMIN",7);
        action("stale-source-version-conflict",kb,"disable",6,admin,409);
        String path="/admin/platform/audit-logs?targetType=AI_KNOWLEDGE_VERSION&limit=20";
        var auditRows=data(call("administrator-audit-query","GET",path,admin,null,200));
        assertThat(auditRows.path("items").size()).isEqualTo(7);
        call("customer-service-audit-denied","GET",path,service,null,403);
        assertThat(sourceVersion()).isEqualTo(7);assertThat(p.state(kb)).isEqualTo("ACTIVE");assertThat(audits()).isEqualTo(7);
        assertThat(verificationReads.get()).isEqualTo(4);
        assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings);
        assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
        assertThat(p.es.count(r -> r.index(p.indexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(1);
        assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(2);
        facts.putAll(Map.of("newSuccessfulActions",4,"newAuditRows",4,"totalVersionAudits",7,"finalSourceVersion",7,
                "realVerificationReads",4,"postVerificationRevocationBlocked",true,"postWriteRevocationRolledBack",true,
                "newEmbeddingHttpCalls",0,"newChatHttpCalls",0,"persistedCitations",2));
        facts.put("finalVersionStatus","ACTIVE");facts.put("physicalEsDocuments",1);facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);
        facts.put("temporalScope","Preceding journey27HTTP ended sourceVersion3/audits3 with one ACTIVE and2 citations. This authority phase adds4 successful actions/audits andends sourceVersion7/audits7; old snapshot remains phase-local.");
        facts.put("fixtures",List.of("real JWT operator warmed by preceding journey; explicit CS knowledge grant remains insufficient for B08",
                "synthetic admin also has CUSTOMER role, audit selects current PLATFORM_ADMIN rather than cached sort order",
                "audit-rejection trigger removed; role/grant/user fault states restored",
                "real ES verification delegate invoked outside SQL transaction; separate-thread committed permission deletion",
                "third authority read occurs after actual version/source updates, then transaction rolls back"));
    }
    void accepted(HttpResponse<String> response,String action,String role,int version)throws Exception {
        var root=KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body());
        assertThat(root.path("data").path("sourceVersion").asInt()).isEqualTo(version);
        var row=p.jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_EXTRACT(after_json,'$.sourceVersion') AS source_version FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=? AND action_code=? ORDER BY id DESC LIMIT 1",Long.toString(kb),action);
        assertThat(row.get("actor_role_code")).isEqualTo(role);assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());
        assertThat(row.get("source_version").toString()).isEqualTo(Integer.toString(version));
    }
    List<Map<String,Object>> snapshot(){return p.jdbc.queryForList("SELECT v.status,v.published_by,v.published_at,v.disabled_at,v.updated_at,s.version,s.updated_at AS source_updated FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id=v.source_id WHERE v.id=?",kb);}
    int sourceVersion(){return p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source);}
    int audits(){return p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=?",Integer.class,Long.toString(kb));}
    void revoke(){p.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission permission ON permission.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND permission.permission_code='knowledge:manage'");}
    void restore(){p.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,permission.id FROM sys_role r JOIN sys_permission permission ON permission.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    void seed(){
        String hash=p.passwords.encode(KnowledgePublicationJourneyHttpIT.PASSWORD);
        for(var row:Map.of(995001L,"knowledge_authority_admin",995002L,"knowledge_authority_service",995003L,"knowledge_authority_customer").entrySet())
            p.jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic authority','ACTIVE')",row.getKey(),row.getValue(),hash);
        for(var row:Map.of(995001L,"PLATFORM_ADMIN",995002L,"CUSTOMER_SERVICE",995003L,"CUSTOMER").entrySet())
            p.jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        p.jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 995001,id FROM sys_role WHERE role_code='CUSTOMER'");
        p.jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (995010,'KNOWLEDGE_AUTHORITY_FIXTURE','Synthetic grant','ACTIVE')");
        p.jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (995002,995010),(995003,995010)");
        p.jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 995010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
    }
    String login(String account)throws Exception{return data(call("login","POST","/auth/login",null,Map.of("account",account,"password",KnowledgePublicationJourneyHttpIT.PASSWORD),200)).path("accessToken").asText();}
    HttpResponse<String> action(String name,long id,String action,int version,String token,int... expected)throws Exception{return call(name,"POST","/admin/knowledge/versions/"+id+"/"+action,token,com.example.smartmall.test.KnowledgeActionPayloads.body(Long.toString(id),action,version),expected);}
    JsonNode data(HttpResponse<String> response)throws Exception{return KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body()).path("data");}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));
        if(token!=null)request.header("Authorization","Bearer "+token);if(!method.equals("GET"))request.header("Origin","http://localhost:5173");
        if(body!=null)request.header("Content-Type","application/json");
        var response=p.http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        if(response.statusCode()<300&&path.startsWith("/admin/knowledge/versions/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain(KnowledgePublicationJourneyHttpIT.PASSWORD,"password_hash","jdbc:","synthetic publication audit rejection","SIGNAL SQLSTATE");
        return response;
    }
}
