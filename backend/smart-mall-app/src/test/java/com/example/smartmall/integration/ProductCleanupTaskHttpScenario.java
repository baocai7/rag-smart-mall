package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
import com.example.smartmall.search.application.*;import com.example.smartmall.search.domain.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;

/** Continuation of real repair/preview fixture. Production schedulers perform every deletion. */
final class ProductCleanupTaskHttpScenario {
 static final String BASE="/admin/catalog/index-cleanups";final ProductRepairWorkflowHttpIT f;final Map<String,Object> facts=new LinkedHashMap<>();boolean completed;
 ProductCleanupTaskHttpScenario(ProductRepairWorkflowHttpIT f){this.f=f;}
 void run(String admin,String operator,String customer)throws Exception{
  assertThat(f.context.getBeansOfType(ProductCleanupScheduler.class)).hasSize(1);
  var entered2=new CountDownLatch(1);var release2=new CountDownLatch(1);var entered4=new CountDownLatch(1);var release4=new CountDownLatch(1);var block2=new AtomicBoolean(true);var block4=new AtomicBoolean(true);var removalInvocations=new AtomicInteger();
  doAnswer(i->{var index=(ProductSearchIndexContract)i.getArgument(0);removalInvocations.incrementAndGet();if(index.version()==2&&block2.compareAndSet(true,false)){entered2.countDown();assertThat(release2.await(15,TimeUnit.SECONDS)).isTrue();}return i.callRealMethod();}).when(f.cleanupRemoval).remove(any(),anyString());
  doAnswer(i->{var claim=(ProductCleanupClaim)i.getArgument(0);if(claim.task().generation()==4&&block4.compareAndSet(true,false)){entered4.countDown();assertThat(release4.await(15,TimeUnit.SECONDS)).isTrue();}return i.callRealMethod();}).when(f.cleanupExecutor).execute(any());
  try{
   f.call("deletion-anonymous-history","GET",BASE,null,null,null,401);f.call("deletion-operator-history","GET",BASE,operator,null,null,403);f.call("deletion-customer-history","GET",BASE,customer,null,null,403);
   var candidate2=candidate(admin,2);var candidate4=candidate(admin,4);var request2=request(candidate2);String encoded=ProductRepairWorkflowHttpIT.JSON.writeValueAsString(request2);
   f.raw("deletion-duplicate-field","POST",BASE,admin,encoded.replace("\"confirmation\":\"DELETE_INDEX\"","\"confirmation\":\"DELETE_INDEX\",\"confirmation\":\"DELETE_INDEX\""),400);
   var wrong=new LinkedHashMap<>(request2);wrong.put("confirmation","DELETE");f.call("deletion-confirmation-exact","POST",BASE,admin,null,wrong,400);f.call("deletion-query-scope","POST",BASE+"?namespace=other",admin,null,request2,400);f.call("deletion-operator-cannot-confirm","POST",BASE,operator,null,request2,403);
   wrong=new LinkedHashMap<>(request2);wrong.put("indexUuid","wrong-uuid");f.call("deletion-uuid-conflict","POST",BASE,admin,null,wrong,409);
   var active=candidate(admin,6);wrong=new LinkedHashMap<>(request(active));wrong.put("candidateFingerprint","a".repeat(64));f.call("deletion-active-protected","POST",BASE,admin,null,wrong,409);
   f.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");
   try{f.call("deletion-current-permission-revoked","POST",BASE,admin,null,request2,403);}finally{f.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
   var pool=Executors.newFixedThreadPool(2);String task2;
   try{var a=pool.submit(()->f.json("deletion-concurrent-admission-a","POST",BASE,admin,null,request2,202));var b=pool.submit(()->f.json("deletion-concurrent-admission-b","POST",BASE,admin,null,request2,202));task2=a.get(15,TimeUnit.SECONDS).path("id").asText();assertThat(b.get(15,TimeUnit.SECONDS).path("id").asText()).isEqualTo(task2);}finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
   assertThat(entered2.await(15,TimeUnit.SECONDS)).isTrue();
   var running=f.json("deletion-during-remote-guard","GET",BASE+"/"+task2,admin,null,null,200);assertThat(running.path("reservedDeleteAttempts").asInt()).isEqualTo(1);
   var hb=f.jdbc.queryForObject("SELECT heartbeat_at FROM ops_product_index_cleanup WHERE id=?",java.sql.Timestamp.class,task2);f.await("cleanup-independent-heartbeat",()->f.jdbc.queryForObject("SELECT heartbeat_at FROM ops_product_index_cleanup WHERE id=?",java.sql.Timestamp.class,task2).after(hb));
   f.call("deletion-too-late-to-cancel","POST",BASE+"/"+task2+"/cancel",admin,null,Map.of("confirmed",true),409);
   hold(true);release2.countDown();f.await("cleanup-new-alias-review",()->status(task2).equals("REVIEW_REQUIRED"));assertThat(exists(2)).isTrue();
   f.call("deletion-resume-still-protected","POST",BASE+"/"+task2+"/resume",admin,null,resume(candidate2),409);hold(false);
   var refreshed=candidate(admin,2);f.json("deletion-explicit-reauthorization","POST",BASE+"/"+task2+"/resume",admin,null,resume(refreshed),202);f.await("cleanup-exact-generation2-deleted",()->status(task2).equals("COMPLETED"));assertThat(exists(2)).isFalse();
   var done=f.json("deletion-completed-detail","GET",BASE+"/"+task2,admin,null,null,200);assertThat(done.path("outcome").asText()).isEqualTo("DELETE_CONFIRMED");assertThat(done.path("reservedDeleteAttempts").asInt()).isEqualTo(2);assertThat(f.json("deletion-original-request-replay","POST",BASE,admin,null,request2,202).path("id").asText()).isEqualTo(task2);
   var request4=request(candidate4);String task4=f.json("deletion-cancellable-task","POST",BASE,admin,null,request4,202).path("id").asText();assertThat(entered4.await(15,TimeUnit.SECONDS)).isTrue();f.json("deletion-cancel-before-first-permit","POST",BASE+"/"+task4+"/cancel",admin,null,Map.of("confirmed",true),200);f.json("deletion-cancel-natural-replay","POST",BASE+"/"+task4+"/cancel",admin,null,Map.of("confirmed",true),200);release4.countDown();assertThat(exists(4)).isTrue();assertThat(f.json("deletion-cancelled-request-replay","POST",BASE,admin,null,request4,202).path("status").asText()).isEqualTo("CANCELLED");
   var fresh4=candidate(admin,4);f.json("deletion-reconfirm-cancelled-task","POST",BASE+"/"+task4+"/resume",admin,null,resume(fresh4),202);f.await("cleanup-exact-generation4-deleted",()->status(task4).equals("COMPLETED"));assertThat(exists(4)).isFalse();
   var first=f.json("deletion-history-page1","GET",BASE+"?limit=1",admin,null,null,200);var next=f.json("deletion-history-page2","GET",BASE+"?limit=1&cursor="+first.path("nextCursor").asText(),admin,null,null,200);assertThat(first.path("items").get(0).path("id").asText()).isEqualTo(task4);assertThat(next.path("items").get(0).path("id").asText()).isEqualTo(task2);assertThat(next.hasNonNull("nextCursor")).isFalse();
   var api=ProductRepairWorkflowHttpIT.JSON.readTree(f.call("deletion-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var schema=api.path("components").path("schemas").path("ProductIndexDeletionRequest");assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").size()).isEqualTo(6);assertThat(api.path("paths").path("/api/v1"+BASE).path("post").path("responses").has("202")).isTrue();
   assertThat(f.json("deletion-current-search-unchanged","GET","/search/products?q=RepairProduct&mode=bm25",null,null,null,200).path("items").size()).isEqualTo(3);
   for(int g:List.of(1,3,5,6))assertThat(exists(g)).isTrue();assertThat(exists(7)).isFalse();f.aliasIs(6);assertThat(ProductRepairWorkflowHttpIT.EMBEDDINGS.get()).isEqualTo(8);
   assertThat(f.jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup WHERE namespace='repair-workflow-http-it'",Integer.class)).isEqualTo(2);assertThat(f.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP'",Integer.class)).isEqualTo(11);
   facts.putAll(Map.of("completedCleanupTasks",2,"actualDeletedGenerations",List.of(2,4),"retainedGenerations",List.of(1,3,5,6),"activeGeneration",6,"reservedDeleteAttempts",3,"removalPortInvocations",removalInvocations.get(),"extraModelCalls",0,"manualWorkerCalls",0,"independentHeartbeatObserved",true,"cleanupAuditRows",11));facts.put("explicitFixtures",List.of("port and worker barriers","new alias on confirmed target2 then removal","database maintenance permission revoke/restore","preexisting preview history fixtures"));completed=true;
  }finally{release2.countDown();release4.countDown();}
 }
 JsonNode candidate(String admin,int generation)throws Exception{var page=f.json("deletion-read-fresh-candidates","GET",ProductRepairWorkflowHttpIT.CLEANUP,admin,null,null,200);for(var c:page.path("items"))if(c.path("generation").asInt()==generation)return c;throw new AssertionError("Synthetic cleanup candidate missing");}
 Map<String,Object> request(JsonNode c){return Map.of("requestId",UUID.randomUUID().toString(),"sourceJobId",c.path("jobId").asText(),"physicalIndex",c.path("physicalIndex").asText(),"indexUuid",c.path("indexUuid").asText(),"candidateFingerprint",c.path("candidateFingerprint").asText(),"confirmation","DELETE_INDEX");}
 Map<String,Object> resume(JsonNode c){return Map.of("physicalIndex",c.path("physicalIndex").asText(),"indexUuid",c.path("indexUuid").asText(),"candidateFingerprint",c.path("candidateFingerprint").asText(),"confirmation","DELETE_INDEX");}
 String status(String id){return f.jdbc.queryForObject("SELECT status FROM ops_product_index_cleanup WHERE id=?",String.class,id);}
 boolean exists(int generation)throws Exception{return f.es.indices().exists(r->r.index(ProductRepairWorkflowHttpIT.NS+generation)).value();}
 void hold(boolean add)throws Exception{f.es.indices().updateAliases(r->r.actions(a->add?a.add(v->v.index(ProductRepairWorkflowHttpIT.NS+2).alias("synthetic-delete-http-hold").isWriteIndex(false)):a.remove(v->v.index(ProductRepairWorkflowHttpIT.NS+2).alias("synthetic-delete-http-hold").mustExist(true))));}
}
