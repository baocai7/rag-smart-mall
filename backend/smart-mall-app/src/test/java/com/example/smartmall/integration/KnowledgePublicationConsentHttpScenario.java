package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.test.KnowledgeActionPayloads;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Third phase: real second FAQ/index version, explicit consent and transactional reason audit. */
final class KnowledgePublicationConsentHttpScenario {
    final KnowledgePublicationJourneyHttpIT p;
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    final AtomicInteger verificationReads=new AtomicInteger();
    long original,source,newer;
    String admin;
    boolean completed;
    KnowledgePublicationConsentHttpScenario(KnowledgePublicationJourneyHttpIT parent){p=parent;}
    void run(long kb,long sourceId,String faq,String author,String reviewer)throws Exception {
        original=kb;source=sourceId;
        int embeddings=KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(),chats=KnowledgePublicationJourneyHttpIT.CHATS.get();
        try {
            doAnswer(inv->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();verificationReads.incrementAndGet();return inv.callRealMethod();}).when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            admin=data(call("login","POST","/auth/login",null,Map.of("account","knowledge_authority_admin","password",KnowledgePublicationJourneyHttpIT.PASSWORD),200)).path("accessToken").asText();
            assertThat(version()).isEqualTo(7);assertThat(audits()).isEqualTo(7);verifyPriorAudits();verifyOpenApi();
            for(String action:List.of("publish","rollback","disable")){
                raw("missing-confirmation-"+action,original,action,"{\"expectedSourceVersion\":7}",400);
                var wrong=payload(original,action,7);wrong.put("confirmation",action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:"+(original+1)+":7");sendAction("wrong-target-confirmation-"+action,original,action,p.operator,wrong,400);
                String valid=KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(payload(original,action,7));raw("duplicate-field-"+action,original,action,valid.replaceFirst("\\{","{\"expectedSourceVersion\":7,"),400);
                raw("trailing-value-"+action,original,action,valid+" {}",400);
            }
            var unexpected=payload(original,"rollback",7);unexpected.put("actorId",995001);sendAction("client-actor-override-denied",original,"rollback",p.operator,unexpected,400);
            var empty=payload(original,"rollback",7);empty.put("reason","  ");sendAction("empty-rollback-reason-denied",original,"rollback",p.operator,empty,400);
            var huge=payload(original,"rollback",7);huge.put("reason","x".repeat(501));sendAction("oversize-rollback-reason-denied",original,"rollback",p.operator,huge,400);
            assertThat(verificationReads).hasValue(0);assertThat(version()).isEqualTo(7);assertThat(audits()).isEqualTo(7);

            var detail=data(call("read-faq-for-next-draft","GET","/admin/cs/faqs/"+faq,author,null,200));int faqVersion=detail.path("faq").path("version").asInt();
            var draft=data(call("create-real-second-faq-version","POST","/admin/cs/faqs/"+faq+"/versions",author,Map.of("expectedFaqVersion",faqVersion,"question",KnowledgePublicationJourneyHttpIT.QUERY,"answer",KnowledgePublicationJourneyHttpIT.ANSWER+" Synthetic revised warranty information."),200));
            String faqVersionId=draft.path("versions").get(0).path("id").asText();
            String path="/admin/cs/faqs/"+faq+"/versions/"+faqVersionId;
            var submitted=data(call("submit-real-second-faq-version","POST",path+"/submit",author,Map.of("expectedFaqVersion",draft.path("faq").path("version").asInt()),200));
            call("approve-real-second-faq-version","POST",path+"/approve",reviewer,Map.of("expectedFaqVersion",submitted.path("faq").path("version").asInt()),202);
            newer=p.jdbc.queryForObject("SELECT knowledge_version_id FROM ai_faq_version WHERE id=?",Long.class,faqVersionId);
            assertThat(p.jdbc.queryForObject("SELECT source_id FROM ai_knowledge_version WHERE id=?",Long.class,newer)).isEqualTo(source);
            var claims=p.leases.claim("consent-second-version-worker",10);assertThat(claims).hasSize(1);assertThat(claims.getFirst().versionId()).isEqualTo(newer);p.worker.execute(claims.getFirst(),"consent-second-version-worker");
            assertThat(p.state(newer)).isEqualTo("INDEXING");assertThat(version()).isEqualTo(7);
            var publish=sendAction("confirmed-second-version-publication",newer,"publish",p.operator,payload(newer,"publish",7),200);accepted(publish,newer,"PUBLISHED",8,null,original);
            assertThat(p.state(original)).isEqualTo("DISABLED");assertThat(p.state(newer)).isEqualTo("ACTIVE");
            sendAction("same-confirmed-request-is-stale",newer,"publish",p.operator,payload(newer,"publish",7),409);
            var before=snapshot();String reason="合成修订回退\n恢复已核对旧资料 😀";
            p.jdbc.execute("CREATE TRIGGER reject_knowledge_consent_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='KNOWLEDGE_VERSION_ROLLBACK' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic consent audit rejection'; END IF; END");
            try {sendAction("rollback-reason-audit-failure-rolls-back-both-versions",original,"rollback",p.operator,rollback(8,reason),503);assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(8);}
            finally {p.jdbc.execute("DROP TRIGGER reject_knowledge_consent_audit");}
            var roleCalls=new AtomicInteger();var revoked=new AtomicBoolean();
            doAnswer(inv->{if(roleCalls.incrementAndGet()==3){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();assertThat(p.state(original)).isEqualTo("ACTIVE");assertThat(p.state(newer)).isEqualTo("DISABLED");assertThat(version()).isEqualTo(9);CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);revoked.set(true);}return inv.callRealMethod();}).when(p.lifecycle).currentPublisherRole(anyLong());
            try {sendAction("rollback-written-then-current-grant-revoked",original,"rollback",p.operator,rollback(8,reason),403);assertThat(revoked).isTrue();assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(8);}
            finally {restore();doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());}
            var pool=Executors.newFixedThreadPool(2);
            try {
                var a=pool.submit(()->sendAction("concurrent-confirmed-rollback-a",original,"rollback",p.operator,rollback(8,"  "+reason+"  "),200,409));
                var b=pool.submit(()->sendAction("concurrent-confirmed-rollback-b",original,"rollback",p.operator,rollback(8,"  "+reason+"  "),200,409));
                var first=a.get(25,TimeUnit.SECONDS);var second=b.get(25,TimeUnit.SECONDS);assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
                accepted(first.statusCode()==200?first:second,original,"ROLLBACK",9,reason,newer);
            }finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
            assertThat(p.state(original)).isEqualTo("ACTIVE");assertThat(p.state(newer)).isEqualTo("DISABLED");
            var disabled=sendAction("confirmed-disable-without-es-verification",original,"disable",p.operator,payload(original,"disable",9),200);accepted(disabled,original,"DISABLED",10,null,null);
            var restore=payload(newer,"rollback",10);String adminReason="合成管理员恢复已验证新版本";restore.put("reason",adminReason);
            var restored=sendAction("administrator-confirmed-restore-newer-version",newer,"rollback",admin,restore,200);accepted(restored,newer,"ROLLBACK",11,adminReason,null);
            assertThat(p.state(original)).isEqualTo("DISABLED");assertThat(p.state(newer)).isEqualTo("ACTIVE");
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id=? AND status='ACTIVE'",Integer.class,source)).isEqualTo(1);
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,original)).isEqualTo(2);
            assertThat(p.es.count(r->r.index(p.indexes.configuredContract().physicalIndexName())).count()).isEqualTo(2);
            var logs=data(call("administrator-confirmation-reason-audit-query","GET","/admin/platform/audit-logs?targetType=AI_KNOWLEDGE_VERSION&limit=20",admin,null,200));assertThat(logs.path("items").size()).isEqualTo(11);
            int reasons=0;for(var row:logs.path("items")){var after=KnowledgePublicationJourneyHttpIT.JSON.readTree(row.path("after").asText());assertThat(after.path("confirmationSha256").asText()).matches("[0-9a-f]{64}");if(!after.path("reason").isNull()){reasons++;assertThat(after.path("reasonSha256").asText()).isEqualTo(hash(after.path("reason").asText()));}}
            assertThat(reasons).isEqualTo(5);assertThat(version()).isEqualTo(11);assertThat(audits()).isEqualTo(11);
            assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()-embeddings).isEqualTo(1);assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
            facts.putAll(Map.of("newSuccessfulActions",4,"newVersionAuditRows",4,"totalVersionAuditRows",11,"finalSourceVersion",11,"versionsInSource",2,"activeVersions",1,"physicalEsDocuments",2,"preservedHistoricalCitations",2,"newEmbeddingHttpCalls",1,"newChatHttpCalls",0));
            facts.put("realVerificationReads",verificationReads.get());facts.put("reasonBearingAudits",5);facts.put("normalizedRollbackReasonSha256",hash(reason));facts.put("rollbackAuditFailureRolledBackBothVersions",true);facts.put("postWriteRevocationRolledBackBothVersions",true);facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);
            facts.put("phaseOrder","Journey27 then authority31 then this consent phase. Earlier source3/audits3 and source7/audits7 are phase-local; final here is source11/audits11 with two actual indexed FAQ versions.");completed=true;
        }finally {restore();doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());doCallRealMethod().when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());save();}
    }
    void verifyPriorAudits()throws Exception {for(var row:p.jdbc.queryForList("SELECT action_code,after_json FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'")){var after=KnowledgePublicationJourneyHttpIT.JSON.readTree(row.get("after_json").toString());assertThat(after.path("confirmationSha256").asText()).matches("[0-9a-f]{64}");assertThat(after.path("confirmedAction").asText()).isNotBlank();}}
    void verifyOpenApi()throws Exception {
        var response=p.http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/v3/api-docs/admin")).timeout(Duration.ofSeconds(20)).GET().build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","closed-action-openapi","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        var schemas=KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body()).path("components").path("schemas");
        for(String name:List.of("KnowledgeVersionActionRequest","KnowledgeVersionRollbackRequest")){var schema=schemas.path(name);assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").has("confirmation")).isTrue();assertThat(schema.path("properties").has("reason")).isEqualTo(name.contains("Rollback"));}
    }
    Map<String,Object> payload(long id,String action,int sourceVersion){return KnowledgeActionPayloads.body(id,action,sourceVersion);}
    Map<String,Object> rollback(int sourceVersion,String reason){var body=payload(original,"rollback",sourceVersion);body.put("reason",reason);return body;}
    HttpResponse<String> sendAction(String name,long id,String action,String token,Object body,int... expected)throws Exception{return call(name,"POST","/admin/knowledge/versions/"+id+"/"+action,token,body,expected);}
    void raw(String name,long id,String action,String body,int status)throws Exception{send(name,"POST","/admin/knowledge/versions/"+id+"/"+action,p.operator,body,status);}
    void accepted(HttpResponse<String> response,long id,String suffix,int sourceVersion,String reason,Long previous)throws Exception {
        var root=KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body());assertThat(root.path("data").path("sourceVersion").asInt()).isEqualTo(sourceVersion);
        var row=p.jdbc.queryForMap("SELECT actor_role_code,trace_id,after_json FROM sys_audit_log WHERE action_code=? AND target_id=? ORDER BY id DESC LIMIT 1","KNOWLEDGE_VERSION_"+suffix,Long.toString(id));var after=KnowledgePublicationJourneyHttpIT.JSON.readTree(row.get("after_json").toString());
        String operation=suffix.equals("PUBLISHED")?"PUBLISH":suffix.equals("DISABLED")?"DISABLE":"ROLLBACK";
        assertThat(after.path("confirmedAction").asText()).isEqualTo(operation);assertThat(after.path("confirmationSha256").asText()).isEqualTo(hash(operation+"_KNOWLEDGE_VERSION:"+id+":"+(sourceVersion-1)));
        assertThat(after.path("reason").asText(null)).isEqualTo(reason);assertThat(after.path("reasonSha256").asText(null)).isEqualTo(reason==null?null:hash(reason));assertThat(after.path("replacedVersionId").asText(null)).isEqualTo(previous==null?null:Long.toString(previous));
        assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());assertThat(row.get("actor_role_code")).isEqualTo(sourceVersion==11?"PLATFORM_ADMIN":"PRODUCT_OPERATOR");
        assertThat(response.body()).doesNotContain("confirmationSha256","reasonSha256");
    }
    String hash(String value)throws Exception{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
    List<Map<String,Object>> snapshot(){return p.jdbc.queryForList("SELECT v.id,v.status,v.published_by,v.published_at,v.disabled_at,v.updated_at,s.version,s.updated_at AS source_updated FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id=v.source_id WHERE s.id=? ORDER BY v.id",source);}
    int version(){return p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source);}
    int audits(){return p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class);}
    void revoke(){p.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission x ON x.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND x.permission_code='knowledge:manage'");}
    void restore(){p.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,x.id FROM sys_role r JOIN sys_permission x ON x.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    JsonNode data(HttpResponse<String> response)throws Exception{return KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body()).path("data");}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception{return send(name,method,path,token,body==null?null:KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(body),expected);}
    HttpResponse<String> send(String name,String method,String path,String token,String body,int... expected)throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/api/v1"+path)).timeout(Duration.ofSeconds(25));if(token!=null)request.header("Authorization","Bearer "+token);if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        var response=p.http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        if(response.statusCode()<300&&path.startsWith("/admin/knowledge/versions/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");assertThat(response.body()).doesNotContain(KnowledgePublicationJourneyHttpIT.PASSWORD,"jdbc:","synthetic consent audit rejection","SIGNAL SQLSTATE");return response;
    }
    void save()throws Exception {var path=Path.of("target/gates/knowledge-publication-consent-http.json");Files.createDirectories(path.toAbsolutePath().getParent());KnowledgePublicationJourneyHttpIT.JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Actual second FAQ draft/review, executor/ES indexing, typed server action consent, reason/confirmation audit, two-version replacement, real audit rejection/current revocation/concurrency","limitations","Synthetic local model/two-dimensional vectors; explicit executor, not scheduler/real provider quality. Separate UI component tests do not constitute deployed browser acceptance. Raw synthetic reasons/confirmation texts/credentials are omitted from this artifact."));}
}
