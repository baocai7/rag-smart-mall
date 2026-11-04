package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.Task;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Second phase of the real upload fixture; its observations are recorded independently. */
final class OwnedKnowledgeUploadCleanupHttpScenario {
    static final String BASE="/admin/knowledge/uploads";
    final KnowledgeUploadRegistrationHost p;
    final String faq,customer;
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    final Map<String,Object> facts=new LinkedHashMap<>();
    final AtomicInteger heads=new AtomicInteger(),deleteCalls=new AtomicInteger(),completedDeletes=new AtomicInteger(),lostCommits=new AtomicInteger();
    final AtomicReference<String> mode=new AtomicReference<>("NORMAL");
    final AtomicBoolean loseCommit=new AtomicBoolean(),headBlocked=new AtomicBoolean();
    volatile CountDownLatch putApplied=new CountDownLatch(1),releasePut=new CountDownLatch(1),headEntered=new CountDownLatch(1),releaseHead=new CountDownLatch(1);
    volatile long target;
    boolean complete;
    OwnedKnowledgeUploadCleanupHttpScenario(KnowledgeUploadRegistrationHost p,String faq,String customer){this.p=p;this.faq=faq;this.customer=customer;}
    void run()throws Exception {
        configure();
        try {
            verifyOpenApi();
            long retained=id("retained-failed-object-content");target=retained;
            call("anonymous-list","GET",BASE,null,null,401);
            call("faq-only-list","GET",BASE,faq,null,403);
            call("wrong-role-list","GET",BASE,customer,null,403);
            call("operator-owned-list","GET",BASE+"?limit=2",p.operator(),null,200);
            var page=data(call("owned-keyset-first","GET",BASE+"?limit=2",p.operator(),null,200));
            assertThat(page.path("items").size()).isEqualTo(2);
            var next=data(call("owned-keyset-next","GET",BASE+"?limit=2&cursor="+page.path("nextCursor").asText(),p.operator(),null,200));
            assertThat(next.path("items").get(0).path("fileId").asText()).isNotEqualTo(page.path("items").get(0).path("fileId").asText());
            call("foreign-admin-cannot-inspect","GET",BASE+"/"+retained,p.admin(),null,404);
            call("foreign-service-cannot-inspect","GET",BASE+"/"+retained,p.service(),null,404);
            p.revoke();try {call("warm-current-grant-revoked","GET",BASE,p.operator(),null,403);}finally{p.restore();}
            mode.set("REVOKE_AFTER_LIST_READ");
            call("permission-revoked-after-owned-list","GET",BASE,p.operator(),null,403);p.restore();mode.set("NORMAL");
            mode.set("REVOKE_AFTER_DETAIL_READ");
            call("permission-revoked-after-owned-detail","GET",BASE+"/"+retained,p.operator(),null,403);p.restore();mode.set("NORMAL");
            mode.set("REVOKE_AFTER_DETAIL_READ");
            call("permission-revoked-after-missing-detail","GET",BASE+"/999999999",p.operator(),null,403);p.restore();mode.set("NORMAL");
            String fingerprint=fingerprint(retained,p.operator());
            raw("extra-bucket-rejected",retained,p.operator(),"{\"fingerprint\":\""+fingerprint+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\",\"bucket\":\"override\"}",400);
            raw("duplicate-confirmation-rejected",retained,p.operator(),"{\"fingerprint\":\""+fingerprint+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\"}",400);
            raw("trailing-value-rejected",retained,p.operator(),p.mapper().writeValueAsString(body(fingerprint))+" {}",400);
            call("unknown-list-query","GET",BASE+"?bucket=override",p.operator(),null,400);
            call("duplicate-list-limit","GET",BASE+"?limit=1&limit=2",p.operator(),null,400);
            call("noncanonical-id","GET",BASE+"/01",p.operator(),null,400);
            cleanup("wrong-fingerprint",retained,p.operator(),"0".repeat(64),409);
            cleanup("recent-failure-protected",retained,p.operator(),fingerprint,409);
            assertThat(heads).hasValue(0);assertThat(deleteCalls).hasValue(0);assertThat(taskCount()).isZero();
            long active=p.jdbc().queryForObject("SELECT id FROM sys_file_object WHERE status='ACTIVE' AND created_by="+p.operatorUserId()+" ORDER BY id LIMIT 1",Long.class);
            cleanup("registered-active-protected",active,p.operator(),fingerprint(active,p.operator()),409);
            assertThat(taskCount()).isZero();

            // A real multipart PUT has reached MinIO but its caller has not received acknowledgement.
            mode.set("STALL_PUT");var pool=Executors.newFixedThreadPool(3);
            Future<HttpResponse<String>> uploading=pool.submit(()->upload("stalled-upload-resume-is-fenced",p.operator(),"stalled-live-upload-content",409));
            try {
                assertThat(putApplied.await(10,TimeUnit.SECONDS)).isTrue();
                long stalled=id("stalled-live-upload-content");target=stalled;
                assertThat(state(stalled)).isEqualTo("UPLOADING");
                cleanup("recent-inflight-upload-protected",stalled,p.operator(),fingerprint(stalled,p.operator()),409);
                p.cleanupClock().advance(Duration.ofMinutes(11));mode.set("NORMAL");
                rejectAudit("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED");
                try {cleanup("request-audit-failure-rolls-back-stale-transition",stalled,p.operator(),fingerprint(stalled,p.operator()),503);}
                finally {dropTrigger();}
                assertThat(state(stalled)).isEqualTo("UPLOADING");assertThat(taskCount()).isZero();
                String staleFingerprint=fingerprint(stalled,p.operator());mode.set("BLOCK_HEAD");
                var old=pool.submit(()->cleanup("old-lease-observes-new-completed-receipt",stalled,p.operator(),staleFingerprint,200));
                assertThat(headEntered.await(10,TimeUnit.SECONDS)).isTrue();
                assertThat(state(stalled)).isEqualTo("FAILED");
                cleanup("simultaneous-cleanup-busy",stalled,p.operator(),staleFingerprint,409);
                call("list-responsive-during-head","GET",BASE,p.operator(),null,200);
                p.cleanupClock().advance(Duration.ofSeconds(61));mode.set("NORMAL");
                var reclaimed=data(cleanup("expired-lease-reclaimed-once",stalled,p.operator(),staleFingerprint,200));
                assertThat(reclaimed.path("deleteAttemptCount").asInt()).isEqualTo(1);
                releaseHead.countDown();old.get(10,TimeUnit.SECONDS);releasePut.countDown();uploading.get(10,TimeUnit.SECONDS);
                assertThat(p.registrations()).isEqualTo(4);assertThat(state(stalled)).isEqualTo("DELETED");
                assertThat(receipts(stalled)).isEqualTo(1);
            } finally {releaseHead.countDown();releasePut.countDown();pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();mode.set("NORMAL");}

            target=retained;
            cleanup("foreign-admin-cannot-cleanup","POST",retained,p.admin(),fingerprint,404);
            mode.set("REVOKE_AFTER_VALIDATE_READ");
            int beforeValidateHeads=heads.get(),beforeValidateDeletes=deleteCalls.get();
            cleanup("permission-revoked-after-validate-read",retained,p.operator(),fingerprint,403);
            assertThat(state(retained)).isEqualTo("FAILED");assertThat(exists(retained)).isTrue();
            assertThat(heads).hasValue(beforeValidateHeads);assertThat(deleteCalls).hasValue(beforeValidateDeletes);assertThat(receipts(retained)).isZero();
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,retained)).isEqualTo("PENDING");
            assertThat(p.jdbc().queryForObject("SELECT delete_attempt_count FROM ops_knowledge_upload_cleanup WHERE file_id=?",Integer.class,retained)).isZero();
            p.restore();mode.set("NORMAL");
            mode.set("REVOKE_AFTER_DELETE_ATTEMPT_AUDIT");
            int beforeAttemptDeletes=deleteCalls.get();
            cleanup("permission-revoked-after-delete-attempt-audit",retained,p.operator(),fingerprint,403);
            assertThat(state(retained)).isEqualTo("FAILED");assertThat(exists(retained)).isTrue();
            assertThat(deleteCalls).hasValue(beforeAttemptDeletes);assertThat(receipts(retained)).isZero();
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,retained)).isEqualTo("PENDING");
            assertThat(p.jdbc().queryForObject("SELECT delete_attempt_count FROM ops_knowledge_upload_cleanup WHERE file_id=?",Integer.class,retained)).isZero();
            p.restore();mode.set("NORMAL");
            var cleaned=data(cleanup("retained-failed-object-deleted",retained,p.operator(),fingerprint,200));
            assertThat(cleaned.path("outcome").asText()).isEqualTo("DELETE_CONFIRMED");
            int beforeHeads=heads.get(),beforeDeletes=deleteCalls.get();
            mode.set("REVOKE_AFTER_CLAIM_COMPLETED_READ");
            cleanup("permission-revoked-after-completed-claim-read",retained,p.operator(),fingerprint,403);
            assertThat(heads).hasValue(beforeHeads);assertThat(deleteCalls).hasValue(beforeDeletes);assertThat(receipts(retained)).isEqualTo(1);
            p.restore();mode.set("NORMAL");
            cleanup("natural-replay-without-storage",retained,p.operator(),fingerprint,200);
            assertThat(heads).hasValue(beforeHeads);assertThat(deleteCalls).hasValue(beforeDeletes);assertThat(receipts(retained)).isEqualTo(1);

            long absent=id("audit-rejected-content");target=absent;
            String absentFingerprint=fingerprint(absent,p.operator());mode.set("REVOKE_AFTER_CLAIM_AUDIT");
            int beforeClaimHeads=heads.get(),beforeClaimDeletes=deleteCalls.get(),beforeClaimTasks=taskCount();
            cleanup("permission-revoked-after-claim-audit",absent,p.operator(),absentFingerprint,403);
            assertThat(state(absent)).isEqualTo("FAILED");assertThat(taskCount()).isEqualTo(beforeClaimTasks);
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup WHERE file_id=?",Integer.class,absent)).isZero();
            assertThat(heads).hasValue(beforeClaimHeads);assertThat(deleteCalls).hasValue(beforeClaimDeletes);
            p.restore();mode.set("NORMAL");
            var absentView=data(cleanup("initially-absent-no-delete",absent,p.operator(),absentFingerprint,200));
            assertThat(absentView.path("outcome").asText()).isEqualTo("ABSENT_CONFIRMED");assertThat(absentView.path("deleteAttemptCount").asInt()).isZero();

            long exhausted=id("put-ack-loss-content");target=exhausted;restoreObject(exhausted,"put-ack-loss-content");mode.set("NOOP_DELETE");
            String exhaustedFingerprint=fingerprint(exhausted,p.operator());
            for(int n=1;n<=3;n++)cleanup("bounded-delete-attempt-"+n,exhausted,p.operator(),exhaustedFingerprint,503);
            int budgetCount=deleteCalls.get();
            cleanup("no-fourth-delete",exhausted,p.operator(),exhaustedFingerprint,409);assertThat(deleteCalls).hasValue(budgetCount);
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,exhausted)).isEqualTo("REVIEW_REQUIRED");
            removeFixtureObject(exhausted);mode.set("NORMAL");
            var reviewed=data(cleanup("budget-exhausted-can-confirm-absence",exhausted,p.operator(),exhaustedFingerprint,200));
            assertThat(reviewed.path("deleteAttemptCount").asInt()).isEqualTo(3);assertThat(deleteCalls).hasValue(budgetCount);

            long ack=id("post-put-revoke-content");target=ack;restoreObject(ack,"post-put-revoke-content");mode.set("DELETE_ACK_LOSS");
            int ackBefore=deleteCalls.get();cleanup("delete-applied-acknowledgement-lost",ack,p.operator(),fingerprint(ack,p.operator()),200);
            assertThat(deleteCalls).hasValue(ackBefore+1);assertThat(receipts(ack)).isEqualTo(1);mode.set("NORMAL");

            long revoked=id("post-put-disable-content");target=revoked;restoreObject(revoked,"post-put-disable-content");mode.set("REVOKE_AFTER_HEAD");
            int revokeBefore=deleteCalls.get();cleanup("permission-revoked-after-head",revoked,p.operator(),fingerprint(revoked,p.operator()),403);
            assertThat(deleteCalls).hasValue(revokeBefore);assertThat(state(revoked)).isEqualTo("FAILED");assertThat(exists(revoked)).isTrue();
            p.restore();mode.set("NORMAL");cleanup("restored-current-grant-can-resume",revoked,p.operator(),fingerprint(revoked,p.operator()),200);

            long referenced=id("changed-source-content");target=referenced;restoreObject(referenced,"changed-source-content");mode.set("REFERENCE_AFTER_HEAD");
            int refBefore=deleteCalls.get();
            try {cleanup("reference-added-after-head-protected",referenced,p.operator(),fingerprint(referenced,p.operator()),409);assertThat(deleteCalls).hasValue(refBefore);assertThat(exists(referenced)).isTrue();}
            finally {p.jdbc().update("UPDATE sys_user SET avatar_file_id=NULL WHERE id="+p.operatorUserId());mode.set("NORMAL");}
            cleanup("unreferenced-resume",referenced,p.operator(),fingerprint(referenced,p.operator()),200);

            long audit=id("post-register-write-revoke-content");target=audit;restoreObject(audit,"post-register-write-revoke-content");rejectAudit("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED");
            int auditBefore=deleteCalls.get();
            try {cleanup("completion-audit-failure-retains-recoverable-intent",audit,p.operator(),fingerprint(audit,p.operator()),503);}
            finally {dropTrigger();}
            assertThat(state(audit)).isEqualTo("FAILED");assertThat(receipts(audit)).isZero();assertThat(exists(audit)).isFalse();
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,audit)).isEqualTo("PENDING");
            cleanup("completion-audit-retry-confirms-absence",audit,p.operator(),fingerprint(audit,p.operator()),200);assertThat(deleteCalls).hasValue(auditBefore+1);

            long postAudit=id("post-register-audit-revoke-content");target=postAudit;restoreObject(postAudit,"post-register-audit-revoke-content");
            String postAuditFingerprint=fingerprint(postAudit,p.operator());mode.set("REVOKE_AFTER_COMPLETION_AUDIT");
            int postAuditDeletes=deleteCalls.get();
            cleanup("permission-revoked-after-completion-audit",postAudit,p.operator(),postAuditFingerprint,403);
            assertThat(state(postAudit)).isEqualTo("FAILED");assertThat(receipts(postAudit)).isZero();assertThat(exists(postAudit)).isFalse();
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,postAudit)).isEqualTo("PENDING");
            assertThat(deleteCalls).hasValue(postAuditDeletes+1);
            p.restore();mode.set("NORMAL");
            var recoveredAuthority=data(cleanup("completion-audit-authority-retry-confirms-absence",postAudit,p.operator(),postAuditFingerprint,200));
            assertThat(recoveredAuthority.path("outcome").asText()).isEqualTo("ABSENT_CONFIRMED");assertThat(deleteCalls).hasValue(postAuditDeletes+1);

            long concurrent=id("Concurrent identical synthetic knowledge bytes.");target=concurrent;loseCommit.set(true);mode.set("REVOKE_AFTER_COMPLETED_READ");
            cleanup("permission-revoked-after-completed-receipt-read",concurrent,p.operator(),fingerprint(concurrent,p.operator()),403);
            assertThat(lostCommits).hasValue(1);assertThat(receipts(concurrent)).isEqualTo(1);assertThat(state(concurrent)).isEqualTo("DELETED");
            p.restore();mode.set("NORMAL");
            cleanup("actual-completion-commit-acknowledgement-lost",concurrent,p.operator(),fingerprint(concurrent,p.operator()),200);

            // Explicitly granted service role can clean only its own failed real upload.
            mode.set("FAIL_OWN_UPLOAD");upload("service-failed-upload-retained",p.service(),"service-owned-failed-content",503);mode.set("NORMAL");
            long owned=id("service-owned-failed-content");target=owned;
            cleanup("operator-cannot-clean-service-file",owned,p.operator(),"0".repeat(64),404);
            // Created_at comes from SQL wall clock; the advanced fixture clock already exceeds the quiet period.
            cleanup("explicit-service-grant-cleans-owned-upload",owned,p.service(),fingerprint(owned,p.service()),200);
            assertThat(p.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE target_id=(SELECT CAST(id AS CHAR) FROM ops_knowledge_upload_cleanup WHERE file_id=?) AND action_code='KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED'",String.class,owned)).isEqualTo("CUSTOMER_SERVICE");

            var auditRows=data(call("administrator-cleanup-audit-query","GET","/admin/platform/audit-logs?actionCode=KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED&targetType=KNOWLEDGE_UPLOAD_CLEANUP&limit=20",p.admin(),null,200));
            assertThat(auditRows.path("items").size()).isEqualTo(11);
            for(var row:auditRows.path("items"))assertThat(row.path("after").asText()).doesNotContain("objectKey",p.bucket(),"originalName","content","fingerprint");
            call("service-cleanup-audit-denied","GET","/admin/platform/audit-logs?targetType=KNOWLEDGE_UPLOAD_CLEANUP&limit=20",p.service(),null,403);
            assertThat(p.registrations()).isEqualTo(4);assertThat(p.receiptAudits()).isEqualTo(4);assertThat(p.objectCount()).isEqualTo(4);
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(4);
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='DELETED'",Integer.class)).isEqualTo(11);
            assertThat(taskCount()).isEqualTo(11);assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup WHERE status='COMPLETED'",Integer.class)).isEqualTo(11);
            for(var row:p.jdbc().queryForList("SELECT f.object_key,f.sha256 FROM sys_file_object f JOIN ai_knowledge_version v ON v.file_id=f.id")){
                try(var stream=p.minio().getObject(io.minio.GetObjectArgs.builder().bucket(p.bucket()).object(row.get("object_key").toString()).build())){assertThat(java.security.MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())).isEqualTo((byte[])row.get("sha256"));}
            }
            assertThat(p.budget().snapshot().embeddingUsed()).isZero();assertThat(p.budget().snapshot().chatUsed()).isZero();
            facts.putAll(Map.of("completedIntents",11,"completionAuditRows",11,"deletedMetadata",11,"protectedRegisteredFiles",4,"protectedRegisteredObjects",4,"registeredVersionsUnchanged",4,"headCalls",heads.get(),"deleteCalls",deleteCalls.get(),"physicalDeleteDelegates",completedDeletes.get(),"lostCommitAcknowledgementsAfterActualCommit",lostCommits.get()));
            facts.put("fixtureOnlyObjectRestores",6);facts.put("fixtureOnlyObjectRemoval",1);
            facts.put("maxDeletePermissionsPerIntent",3);facts.put("naturalReplayAdditionalStorageCalls",0);facts.put("modelBudgetAttempts",0);
            facts.put("logicalClockAdvanceSeconds",721);facts.put("phaseOrder","registration-http.json facts precede cleanup; this file records the subsequent cleanup phase");
            complete=true;
        }finally {save();}
    }
    void verifyOpenApi()throws Exception {
        var request=HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:"+p.port()+"/v3/api-docs/admin")).timeout(Duration.ofSeconds(20)).GET().build();
        var response=p.http().send(request,HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case","openapi-closed-cleanup-contract","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        var document=p.mapper().readTree(response.body());var schemas=document.path("components").path("schemas");
        var input=schemas.path("OwnedKnowledgeUploadCleanupRequest");assertThat(input.path("additionalProperties").asBoolean(true)).isFalse();
        var fields=new ArrayList<String>();input.path("properties").fieldNames().forEachRemaining(fields::add);assertThat(fields).containsExactlyInAnyOrder("fingerprint","confirmation");
        var view=schemas.path("OwnedKnowledgeUploadView");assertThat(view.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(view.path("properties").has("fingerprint")).isTrue();assertThat(view.path("properties").has("objectKey")).isFalse();assertThat(view.path("properties").has("leaseToken")).isFalse();
        assertThat(document.path("paths").path("/api/v1/admin/knowledge/uploads/{fileId}/cleanup").path("post").path("requestBody").path("content").path("application/json").path("schema").path("$ref").asText()).endsWith("/OwnedKnowledgeUploadCleanupRequest");
    }
    void configure(){
        doAnswer(inv -> {
            assertNoTransaction();Object answer=inv.callRealMethod();String current=mode.get();
            if(current.equals("STALL_PUT")){putApplied.countDown();assertThat(releasePut.await(20,TimeUnit.SECONDS)).isTrue();}
            if(current.equals("FAIL_OWN_UPLOAD"))throw new IllegalStateException("synthetic retained own put");
            return answer;
        }).when(p.objects()).put(anyString(),anyString(),any(),anyString());
        doAnswer(inv -> {
            assertNoTransaction();if(mode.get().equals("FAIL_OWN_UPLOAD"))throw new IllegalStateException("synthetic retained own delete");
            deleteCalls.incrementAndGet();String key=inv.getArgument(1);
            var row=p.jdbc().queryForMap("SELECT f.status,c.status AS cleanup_status,c.delete_attempt_count FROM sys_file_object f JOIN ops_knowledge_upload_cleanup c ON c.file_id=f.id WHERE f.object_key=? AND f.bucket=?",key,p.bucket());
            assertThat(row.get("status")).isEqualTo("FAILED");assertThat(row.get("cleanup_status")).isEqualTo("RUNNING");assertThat(Integer.parseInt(row.get("delete_attempt_count").toString())).isBetween(1,3);
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM ai_knowledge_version v JOIN sys_file_object f ON f.id=v.file_id WHERE f.object_key=? AND f.bucket=?",Integer.class,key,p.bucket())).isZero();
            if(mode.get().equals("NOOP_DELETE"))return null;
            Object result=inv.callRealMethod();completedDeletes.incrementAndGet();
            if(mode.get().equals("DELETE_ACK_LOSS"))throw new IllegalStateException("synthetic delete acknowledgement lost");return result;
        }).when(p.objects()).delete(anyString(),anyString());
        doAnswer(inv -> {
            assertNoTransaction();heads.incrementAndGet();Object result=inv.callRealMethod();String current=mode.get();
            if(current.equals("BLOCK_HEAD")&&headBlocked.compareAndSet(false,true)){headEntered.countDown();assertThat(releaseHead.await(20,TimeUnit.SECONDS)).isTrue();}
            if(current.equals("REVOKE_AFTER_HEAD")){mode.set("NORMAL");p.revoke();}
            if(current.equals("REFERENCE_AFTER_HEAD")){mode.set("NORMAL");p.jdbc().update("UPDATE sys_user SET avatar_file_id=? WHERE id="+p.operatorUserId(),target);}
            return result;
        }).when(p.presence()).exists(anyString(),anyString());
        doAnswer(inv -> {
            org.springframework.transaction.TransactionStatus status=inv.getArgument(0);String name=TransactionSynchronizationManager.getCurrentTransactionName();
            boolean lose=status.isNewTransaction()&&name!=null&&name.endsWith("KnowledgeUploadCleanupTransactions.complete")&&loseCommit.compareAndSet(true,false);
            Object answer=inv.callRealMethod();if(lose){assertThat(status.isCompleted()).isTrue();lostCommits.incrementAndGet();throw new org.springframework.transaction.TransactionSystemException("synthetic cleanup commit acknowledgement lost");}return answer;
        }).when(p.transactions()).commit(any(org.springframework.transaction.TransactionStatus.class));
        doAnswer(inv -> {
            Object result=inv.callRealMethod();
            if(mode.get().equals("REVOKE_AFTER_LIST_READ")){mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);}
            return result;
        }).when(p.cleanups()).listOwned(anyLong(),anyString(),nullable(Long.class),anyInt());
        doAnswer(inv -> {
            Object result=inv.callRealMethod();
            if(mode.get().equals("REVOKE_AFTER_DETAIL_READ")){mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);}
            return result;
        }).when(p.cleanups()).findOwned(anyLong(),anyLong(),anyString(),anyBoolean());
        doAnswer(inv -> {
            Object result=inv.callRealMethod();
            if(mode.get().equals("REVOKE_AFTER_VALIDATE_READ")&&Boolean.TRUE.equals(inv.getArgument(1))&&result instanceof Task task&&"RUNNING".equals(task.status())){
                mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
            }
            if(mode.get().equals("REVOKE_AFTER_COMPLETED_READ")&&result instanceof Task task&&"COMPLETED".equals(task.status())){
                String name=TransactionSynchronizationManager.getCurrentTransactionName();
                if(name!=null&&name.endsWith("KnowledgeUploadCleanupTransactions.completedIfRecorded")){
                    mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
                }
            }
            if(mode.get().equals("REVOKE_AFTER_CLAIM_COMPLETED_READ")&&Boolean.TRUE.equals(inv.getArgument(1))&&result instanceof Task claimTask&&"COMPLETED".equals(claimTask.status())){
                mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
            }
            return result;
        }).when(p.cleanups()).findTask(anyLong(),anyBoolean());
        doAnswer(inv -> {
            String action=inv.getArgument(0);String current=mode.get();
            boolean claim=current.equals("REVOKE_AFTER_CLAIM_AUDIT")&&"KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED".equals(action);
            boolean attempt=current.equals("REVOKE_AFTER_DELETE_ATTEMPT_AUDIT")&&"KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED".equals(action);
            boolean completion=current.equals("REVOKE_AFTER_COMPLETION_AUDIT")&&"KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED".equals(action);
            if(!claim&&!attempt&&!completion){inv.callRealMethod();return null;}
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            int audits=audits(action,target);
            inv.callRealMethod();
            assertThat(audits(action,target)).isEqualTo(audits+1);
            mode.set("NORMAL");
            CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
            return null;
        }).when(p.cleanups()).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
    }
    void assertNoTransaction(){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();}
    long id(String content){return p.jdbc().queryForObject("SELECT id FROM sys_file_object WHERE sha256=UNHEX(SHA2(?,256)) AND status IN ('FAILED','UPLOADING')",Long.class,content);}
    String state(long id){return p.jdbc().queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,id);}
    int taskCount(){return p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup",Integer.class);}
    int receipts(long id){return audits("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",id);}
    int audits(String action,long id){return p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code=? AND target_id=(SELECT CAST(id AS CHAR) FROM ops_knowledge_upload_cleanup WHERE file_id=?)",Integer.class,action,id);}
    String key(long id){return p.jdbc().queryForObject("SELECT object_key FROM sys_file_object WHERE id=?",String.class,id);}
    boolean exists(long id)throws Exception {try{p.minio().statObject(io.minio.StatObjectArgs.builder().bucket(p.bucket()).object(key(id)).build());return true;}catch(io.minio.errors.ErrorResponseException absent){if(absent.errorResponse().code().equals("NoSuchKey"))return false;throw absent;}}
    void restoreObject(long id,String content)throws Exception {byte[] bytes=content.getBytes(java.nio.charset.StandardCharsets.UTF_8);p.minio().putObject(io.minio.PutObjectArgs.builder().bucket(p.bucket()).object(key(id)).contentType("text/plain").stream(new java.io.ByteArrayInputStream(bytes),bytes.length,-1).build());}
    void removeFixtureObject(long id)throws Exception {p.minio().removeObject(io.minio.RemoveObjectArgs.builder().bucket(p.bucket()).object(key(id)).build());}
    void rejectAudit(String action){p.jdbc().execute("CREATE TRIGGER reject_knowledge_cleanup_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='"+action+"' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic cleanup audit rejection'; END IF; END");}
    void dropTrigger(){p.jdbc().execute("DROP TRIGGER reject_knowledge_cleanup_audit");}
    String fingerprint(long id,String token)throws Exception{return data(call("owned-detail","GET",BASE+"/"+id,token,null,200)).path("fingerprint").asText();}
    Map<String,String> body(String fp){return Map.of("fingerprint",fp,"confirmation","DELETE_UNREGISTERED_UPLOAD");}
    HttpResponse<String> cleanup(String name,long id,String token,String fp,int... expected)throws Exception{return cleanup(name,"POST",id,token,fp,expected);}
    HttpResponse<String> cleanup(String name,String method,long id,String token,String fp,int... expected)throws Exception{return call(name,method,BASE+"/"+id+"/cleanup",token,body(fp),expected);}
    JsonNode data(HttpResponse<String> response)throws Exception{return p.mapper().readTree(response.body()).path("data");}
    HttpResponse<String> raw(String name,long id,String token,String body,int... expected)throws Exception{return send(name,"POST",BASE+"/"+id+"/cleanup",token,body,"application/json",expected);}
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception{return send(name,method,path,token,body==null?null:p.mapper().writeValueAsString(body),"application/json",expected);}
    HttpResponse<String> upload(String name,String token,String content,int... expected)throws Exception {
        String boundary="CleanupSynthetic"+UUID.randomUUID();String body="--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"guide.txt\"\r\nContent-Type: text/plain\r\n\r\n"+content+"\r\n--"+boundary+"--\r\n";
        return send(name,"POST","/admin/knowledge/sources/"+p.source()+"/versions",token,body,"multipart/form-data; boundary="+boundary,expected);
    }
    HttpResponse<String> send(String name,String method,String path,String token,String body,String type,int... expected)throws Exception {
        var request=HttpRequest.newBuilder(p.uri(path)).timeout(Duration.ofSeconds(30));if(token!=null)request.header("Authorization","Bearer "+token);
        if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type",type);
        var response=p.http().send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        if(response.statusCode()<300&&!name.contains("audit"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain(p.password(),p.access(),p.secret(),p.bucket(),"objectKey","leaseToken","jdbc:","synthetic cleanup audit rejection","synthetic delete acknowledgement");return response;
    }
    void save()throws Exception {var file=Path.of(p.cleanupGate());Files.createDirectories(file.toAbsolutePath().getParent());p.mapper().writerWithDefaultPrettyPrinter().writeValue(file.toFile(),Map.of("completed",complete,"requests",requests,"facts",facts,"scope","Actual JWT/multipart/MySQL/Redis/private MinIO; logical test clock quiet/lease expiry; bounded explicit owned cleanup; all production HEAD/DELETE delegates outside SQL transactions","limitations","Synthetic TXT and injected acknowledgement/audit/grant/reference faults; paused live PUT is resumed, no OS death; no actual ten-minute wait, arbitrary late PUT, external ABA, multi-instance/SLA or UI acceptance"));}
}
