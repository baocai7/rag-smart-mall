package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Appends product-operator repair after the separately observed administrator/cleanup phases. */
final class ProductScopedRepairHttpScenario {
    final ProductRepairWorkflowHttpIT f;
    final Map<String,Object> facts=new LinkedHashMap<>();
    boolean completed;
    ProductScopedRepairHttpScenario(ProductRepairWorkflowHttpIT f){this.f=f;}
    String base(String product){return "/admin/catalog/products/"+product+"/index-repairs";}

    void run(String admin,String operator,String customer,String target,String other,String draft)throws Exception {
        int models=ProductRepairWorkflowHttpIT.EMBEDDINGS.get();long removalBefore=removals();
        // Prior phases deliberately granted maintenance to a non-admin. This phase proves it is unnecessary.
        f.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='maintenance:manage'");
        String path=base(target);
        call("anonymous","GET",path+"/preview",null,null,401);
        call("customer","GET",path+"/preview",customer,null,403);
        call("query-namespace","GET",path+"/preview?namespace=other",operator,null,400);
        var preview=json("preview","GET",path+"/preview",operator,null,200);
        var command=command(preview);
        var wrong=new LinkedHashMap<>(command);wrong.put("productId",other);
        call("body-target-override","POST",path,operator,wrong,400);
        f.raw("scoped-repair-duplicate-json","POST",path,operator,ProductRepairWorkflowHttpIT.JSON.writeValueAsString(command).replace("\"REPAIR\"","\"REPAIR\",\"confirmation\":\"REPAIR\""),400);
        call("administrator-full-preview-denied","GET",ProductRepairWorkflowHttpIT.BASE+"/preview",operator,null,403);
        String full=f.jdbc.queryForObject("SELECT id FROM ops_product_index_rebuild WHERE namespace='repair-workflow-http-it' AND target_generation=2",String.class);
        call("full-job-hidden","GET",path+"/"+full,operator,null,404);
        call("full-cancel-denied","POST",path+"/"+full+"/cancel",operator,Map.of("confirmed",true),404);
        call("full-publish-denied","POST",path+"/"+full+"/publish",operator,publication(f.json("scoped-repair-full-admin-detail","GET",ProductRepairWorkflowHttpIT.BASE+"/"+full,admin,null,null,200)),404);

        var oldTarget=f.es.get(r->r.index(ProductRepairWorkflowHttpIT.NS+6).id(target),Map.class);
        var corruption=new LinkedHashMap<String,Object>(oldTarget.source());corruption.put("title","Synthetic same-version target corruption");
        f.overwrite(6,target,oldTarget.version(),corruption);
        var otherBefore=f.es.get(r->r.index(ProductRepairWorkflowHttpIT.NS+6).id(other),Map.class).source();
        int beforeTasks=countTasks();
        f.jdbc.execute("CREATE TRIGGER reject_scoped_repair_request BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.actor_user_id=955002 AND NEW.action_code='PRODUCT_REPAIR_REQUESTED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic scoped repair audit rejection'; END IF; END");
        try{call("admission-audit-rollback","POST",path,operator,command,503);assertThat(countTasks()).isEqualTo(beforeTasks);}
        finally{f.jdbc.execute("DROP TRIGGER reject_scoped_repair_request");}
        var pool=Executors.newFixedThreadPool(2);String job;
        try{var a=pool.submit(()->json("concurrent-a","POST",path,operator,command,202));var b=pool.submit(()->json("concurrent-b","POST",path,operator,command,202));
            job=a.get(20,TimeUnit.SECONDS).path("id").asText();assertThat(b.get(20,TimeUnit.SECONDS).path("id").asText()).isEqualTo(job);
        }finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        f.await("scoped repair ready",()->"READY".equals(f.status(job)));f.aliasIs(6);
        var ready=json("ready-detail","GET",path+"/"+job,operator,null,200);
        assertThat(ready.path("repairProductId").asText()).isEqualTo(target);assertThat(ready.path("reservedEmbeddingCalls").asInt()).isEqualTo(1);
        assertThat(ProductRepairWorkflowHttpIT.EMBEDDINGS.get()-models).isEqualTo(1);
        assertThat(countTasks()).isEqualTo(beforeTasks+1);assertThat(audits(job,"PRODUCT_REPAIR_REQUESTED")).isEqualTo(1);
        call("other-product-detail","GET",base(other)+"/"+job,operator,null,404);
        call("other-product-cancel","POST",base(other)+"/"+job+"/cancel",operator,Map.of("confirmed",true),404);
        call("other-product-publish","POST",base(other)+"/"+job+"/publish",operator,publication(ready),404);
        call("generic-publish-confirmation","POST",path+"/"+job+"/publish",operator,f.publication(ready),400);
        assertThat(json("request-replay","POST",path,operator,command,202).path("id").asText()).isEqualTo(job);
        call("same-key-other-product","POST",base(other),operator,command,409);

        var publicationEntered=new CountDownLatch(1);var publicationRelease=new CountDownLatch(1);var blockPublication=new AtomicBoolean(true);
        doAnswer(inv->{var claim=(ProductPublicationClaim)inv.getArgument(0);if(claim.job().id()==Long.parseLong(job)&&blockPublication.compareAndSet(true,false)){
                publicationEntered.countDown();if(!publicationRelease.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Synthetic publication barrier expired.");}
            return inv.callRealMethod();}).when(f.publicationExecutor).execute(any());
        try{
            call("publish-intent","POST",path+"/"+job+"/publish",operator,publication(ready),202);
            assertThat(publicationEntered.await(10,TimeUnit.SECONDS)).isTrue();setOperatorRole(false);publicationRelease.countDown();
            f.await("revoked operator publication deferred",()->"PUBLISH_PERMISSION_REVOKED".equals(f.jdbc.queryForObject("SELECT error_code FROM ops_product_index_rebuild WHERE id=?",String.class,job)));
            f.aliasIs(6);call("warm-jwt-revoked-detail","GET",path+"/"+job,operator,null,403);
            call("current-admin-reauthorize-repair","POST",path+"/"+job+"/publish",admin,publication(ready),202);
            f.await("reauthorized repair published",()->"PUBLISHED".equals(f.status(job)));
        }finally{publicationRelease.countDown();setOperatorRole(true);doCallRealMethod().when(f.publicationExecutor).execute(any());}
        int published=ready.path("targetGeneration").asInt();assertThat(published).isEqualTo(9);f.aliasIs(published);
        var repaired=f.es.get(r->r.index(ProductRepairWorkflowHttpIT.NS+published).id(target),Map.class);
        assertThat(repaired.source().get("title")).isEqualTo(oldTarget.source().get("title"));assertThat(repaired.version()).isEqualTo(oldTarget.version());
        assertThat(f.es.get(r->r.index(ProductRepairWorkflowHttpIT.NS+published).id(other),Map.class).source()).isEqualTo(otherBefore);
        assertThat(f.jdbc.queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,target)).isEqualTo(4);
        assertThat(json("published-replay","POST",path+"/"+job+"/publish",operator,publication(ready),202).path("status").asText()).isEqualTo("PUBLISHED");
        assertThat(f.jdbc.queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE action_code='PRODUCT_REPAIR_REQUESTED' AND target_id=?",String.class,job)).isEqualTo("PRODUCT_OPERATOR");
        assertThat(f.jdbc.queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE action_code='PRODUCT_REPAIR_PUBLISH_REQUESTED' AND target_id=?",String.class,job)).isEqualTo("PRODUCT_OPERATOR");
        assertThat(audits(job,"PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED")).isEqualTo(1);

        var buildEntered=new CountDownLatch(1);var buildRelease=new CountDownLatch(1);var blockBuild=new AtomicBoolean(true);
        doAnswer(inv->{var claim=(ProductRebuildClaim)inv.getArgument(0);if(claim.job().requestedBy()==955002&&blockBuild.compareAndSet(true,false)){
                buildEntered.countDown();if(!buildRelease.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Synthetic build barrier expired.");}
            return inv.callRealMethod();}).when(f.rebuildExecutor).execute(any());
        String revoked;
        try{
            var next=command(json("revocation-preview","GET",path+"/preview",operator,null,200));
            revoked=json("revocation-request","POST",path,operator,next,202).path("id").asText();
            assertThat(buildEntered.await(10,TimeUnit.SECONDS)).isTrue();setOperatorRole(false);buildRelease.countDown();
            String id=revoked;f.await("operator reservation revoked",()->"FAILED".equals(f.status(id)));
            assertThat(f.jdbc.queryForObject("SELECT embedding_call_count FROM ops_product_index_rebuild WHERE id=?",Integer.class,revoked)).isZero();
            assertThat(ProductRepairWorkflowHttpIT.EMBEDDINGS.get()-models).isEqualTo(1);
        }finally{buildRelease.countDown();setOperatorRole(true);doCallRealMethod().when(f.rebuildExecutor).execute(any());}
        var cancelCommand=command(json("cancel-preview","GET",path+"/preview",operator,null,200));
        String cancelled=json("cancel-request","POST",path,operator,cancelCommand,202).path("id").asText();
        f.await("operator cancel ready",()->"READY".equals(f.status(cancelled)));
        call("cancel","POST",path+"/"+cancelled+"/cancel",operator,Map.of("confirmed",true),200);
        call("cancel-replay","POST",path+"/"+cancelled+"/cancel",operator,Map.of("confirmed",true),200);
        assertThat(audits(cancelled,"PRODUCT_REPAIR_CANCELLED")).isEqualTo(1);f.aliasIs(published);

        String tombBase=base(draft);var tombCommand=command(json("tombstone-preview","GET",tombBase+"/preview",operator,null,200));
        String tomb=json("tombstone-request","POST",tombBase,operator,tombCommand,202).path("id").asText();
        f.await("operator tombstone ready",()->"READY".equals(f.status(tomb)));
        var tombReady=json("tombstone-ready","GET",tombBase+"/"+tomb,operator,null,200);
        call("tombstone-publish","POST",tombBase+"/"+tomb+"/publish",operator,publication(tombReady),202);
        f.await("operator tombstone published",()->"PUBLISHED".equals(f.status(tomb)));
        int active=tombReady.path("targetGeneration").asInt();assertThat(active).isEqualTo(12);f.aliasIs(active);
        assertThat(ProductRepairWorkflowHttpIT.EMBEDDINGS.get()-models).isEqualTo(2);
        assertThat(f.es.get(r->r.index(ProductRepairWorkflowHttpIT.NS+active).id(draft),Map.class).source().get("status")).isEqualTo("OFF_SALE");
        var page=json("history-page","GET",path+"?limit=1",operator,null,200);assertThat(page.path("items").size()).isEqualTo(1);
        String cursor=page.path("nextCursor").asText();assertThat(cursor).isNotBlank();
        var history=json("history-cursor","GET",path+"?limit=20&cursor="+cursor,operator,null,200);
        for(var item:history.path("items")){assertThat(item.path("operation").asText()).isEqualTo("PRODUCT_REPAIR");assertThat(item.path("repairProductId").asText()).isEqualTo(target);}
        var api=ProductRepairWorkflowHttpIT.JSON.readTree(f.call("scoped-repair-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());
        assertThat(api.path("components").path("schemas").path("ProductScopedIndexRepairRequest").path("properties").size()).isEqualTo(6);
        assertThat(api.path("components").path("schemas").path("ProductScopedIndexRepairRequest").path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(removals()).isEqualTo(removalBefore);assertThat(f.budget.snapshot().embeddingUsed()).isEqualTo(ProductRepairWorkflowHttpIT.EMBEDDINGS.get());
        facts.putAll(Map.of("operatorRepairTasks",4,"successfulRepairPublications",2,"cancelledRepairs",1,"revokedBeforeReservation",1,
                "extraEmbeddingHttpCalls",2,"extraRemovalPortCalls",0,"manualWorkerCalls",0,"unchangedTargetBusinessVersion",4,"activeGeneration",active,"originalAdminPhaseEmbeddingCalls",models));
        facts.put("fixtures",List.of("same-version target corruption, non-target source retained","request audit trigger rollback and concurrent HTTP",
                "scheduler executor barriers before reservation and before publication permission check","operator role revoke/restore and administrator explicit repair reauthorization",
                "operator maintenance grant removed after older phases; actual legacy namespace/current model fixture"));
        completed=true;
    }
    void setOperatorRole(boolean enabled){f.jdbc.update("UPDATE sys_role SET status=? WHERE role_code='PRODUCT_OPERATOR'",enabled?"ACTIVE":"DISABLED");}
    int countTasks(){return f.jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class);}
    int audits(String job,String action){return f.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_id=? AND action_code=?",Integer.class,job,action);}
    long removals(){return mockingDetails(f.cleanupRemoval).getInvocations().stream().filter(i->i.getMethod().getName().equals("remove")).count();}
    Map<String,Object> command(JsonNode preview){return Map.of("requestId",UUID.randomUUID().toString(),"expectedActiveGeneration",preview.path("activeGeneration").asInt(),
            "expectedContractFingerprint",preview.path("contractFingerprint").asText(),"maxProducts",4,"maxEmbeddingCalls",1,"confirmation","REPAIR");}
    Map<String,Object> publication(JsonNode ready){var result=new LinkedHashMap<>(f.publication(ready));result.put("confirmation","PUBLISH_REPAIR");return result;}
    java.net.http.HttpResponse<String> call(String name,String method,String path,String token,Object body,int status)throws Exception{
        var result=f.call("scoped-repair-"+name,method,path,token,null,body,status);
        if(status<300)assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(result.body()).doesNotContain("leaseOwner","leaseToken","requestHash","namespace","jdbc:");return result;
    }
    JsonNode json(String name,String method,String path,String token,Object body,int status)throws Exception{return f.data(call(name,method,path,token,body,status));}
}
