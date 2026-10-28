package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.catalog.application.ProductSearchVersionService;
import com.example.smartmall.catalog.infrastructure.JdbcProductSearchVersionRepository;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real production admission, backfill and publication services. Explicit poll/principal/fault fixtures. */
@Testcontainers
class ProductPublicationIT {
    @Container static final MySQLContainer<?> MYSQL=ProductRebuildExecutionIT.MYSQL;
    @Container static final GenericContainer<?> ES=ProductRebuildExecutionIT.ES;
    final ProductRebuildExecutionIT f=new ProductRebuildExecutionIT();
    int responseLossAliasUpdates;ProductPublicationLeaseService leases;ProductIndexPublication gateway;ProductPublicationExecutor executor;ProductPublicationScheduler scheduler;
    @BeforeAll static void setup()throws Exception{
        ProductRebuildExecutionIT.setup();
        db().update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950003,'rebuild_publisher','synthetic-unused','Synthetic publisher','ACTIVE')");
        db().update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950003,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
    }
    @BeforeEach void setupCase()throws Exception{f.fixture();wirePublication();}
    void wirePublication(){
        var versions=tx(new ProductSearchVersionService(new JdbcProductSearchVersionRepository(db())));
        leases=tx(new ProductPublicationLeaseService(f.repository,versions,f.catalog,new TraceIdGenerator(),Clock.systemUTC()));
        gateway=new ElasticsearchProductIndexPublication(ProductRebuildExecutionIT.es,f.indexes);
        executor=tx(new ProductPublicationExecutor(leases,gateway,f.catalog,f.indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),f.descriptor,f.properties,f.heartbeat,Clock.systemUTC()));
        scheduler=new ProductPublicationScheduler(leases,executor,f.indexes);
    }
    @AfterEach void after(TestInfo info)throws Exception{
        f.close(info);int last=ProductRebuildExecutionIT.evidence.size()-1;
        var facts=new LinkedHashMap<String,Object>(ProductRebuildExecutionIT.evidence.get(last));
        facts.put("activeGeneration",active());facts.put("aliasTargets",alias());facts.put("responseLossAliasUpdates",responseLossAliasUpdates);
        facts.put("originalIndexRetained",ProductRebuildExecutionIT.es.indices().exists(r->r.index(f.namespace+"_product_v1")).value());
        ProductRebuildExecutionIT.evidence.set(last,facts);
    }
    @AfterAll static void close()throws Exception{
        var path=Path.of("target/gates/product-rebuild-publication-db.json");Files.createDirectories(path.toAbsolutePath().getParent());
        ProductRebuildExecutionIT.JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("cases",ProductRebuildExecutionIT.evidence,"scope","Real MySQL/ES, actual local embedding adapter, full backfill then explicit publication/alias reconciliation/version acknowledgement","limitations","Manual production poll invocation and current-principal/SQL lease/permission/trigger/alias fault fixtures; service rewiring is not OS process crash or operator HTTP/JWT"));
        if(ProductRebuildExecutionIT.provider!=null)ProductRebuildExecutionIT.provider.stop(0);ProductRebuildExecutionIT.PROVIDER_THREADS.shutdownNow();if(ProductRebuildExecutionIT.transport!=null)ProductRebuildExecutionIT.transport.close();
    }
    static org.springframework.jdbc.core.JdbcTemplate db(){return ProductRebuildExecutionIT.jdbc;}
    static <T>T tx(T value){return ProductRebuildExecutionIT.transactional(value);}
    long ready(){long id=f.request();f.finish(id);assertThat(f.job(id)).containsEntry("status","READY");return id;}
    ProductRebuildPublishCommand confirm(long id){var v=f.service.detail(id);return new ProductRebuildPublishCommand(v.sourceGeneration(),v.targetGeneration(),v.contractFingerprint(),"PUBLISH");}
    void begin(long id){assertThat(f.service.requestPublication(id,confirm(id)).status()).isEqualTo("PUBLISHING");}
    void due(long id){db().update("UPDATE ops_product_index_rebuild SET next_attempt_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);}
    Set<String> alias()throws Exception{return ProductRebuildExecutionIT.es.indices().getAlias(r->r.name(f.namespace+"_product_read")).result().keySet();}
    void aliasIs(int generation)throws Exception{assertThat(alias()).containsExactly(f.namespace+"_product_v"+generation);}
    int active(){return db().queryForObject("SELECT active_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,f.namespace);}
    void published(long id)throws Exception{assertThat(f.job(id)).containsEntry("status","PUBLISHED");assertThat(active()).isEqualTo(f.service.detail(id).targetGeneration());aliasIs(active());assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=? AND acknowledged=0",Integer.class,id)).isZero();}
    int calls(){return ProductRebuildExecutionIT.REQUESTS.get();}
    void changeAlias(int from,int to)throws Exception{ProductRebuildExecutionIT.es.indices().updateAliases(r->r.actions(a->a.remove(v->v.index(f.namespace+"_product_v"+from).alias(f.namespace+"_product_read").mustExist(true))).actions(a->a.add(v->v.index(f.namespace+"_product_v"+to).alias(f.namespace+"_product_read").isWriteIndex(false).filter(q->q.term(t->t.field("status").value("ON_SALE"))))));}

    @Test void explicitPublishSwitchesAliasAcknowledgesAndNextIncrementalUsesPersistedGeneration()throws Exception{
        long id=ready();int before=calls();var command=confirm(id);var old=ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v1").id("88010001"),Map.class);
        begin(id);aliasIs(1);assertThat(active()).isEqualTo(1);scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
        assertThat(f.service.requestPublication(id,command).status()).isEqualTo("PUBLISHED");scheduler.poll();assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISHED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
        assertThat(db().queryForObject("SELECT COUNT(*) FROM mall_product WHERE search_version=2 AND version=2",Integer.class)).isEqualTo(12);
        db().update("UPDATE mall_product SET version=3 WHERE id=88010001");f.indexing.write(f.catalog.snapshot(88010001).orElseThrow());assertThat(((Number)ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v2").id("88010001"),Map.class).source().get("version")).longValue()).isEqualTo(3L);assertThat(ProductRebuildExecutionIT.es.get(r->r.index(f.namespace+"_product_v1").id("88010001"),Map.class).seqNo()).isEqualTo(old.seqNo());
    }
    @Test void aliasSwitchedButSqlActivationRejectedRecoversWithNewServicesDespiteRevocation()throws Exception{
        long id=ready();begin(id);var claim=leases.claim(f.namespace,"first-publisher").orElseThrow();int before=calls();
        db().execute("CREATE TRIGGER reject_rebuild_activation BEFORE UPDATE ON ops_product_index_state FOR EACH ROW BEGIN IF NEW.active_generation<>OLD.active_generation THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic activation rejection'; END IF; END");
        try{executor.execute(claim);}finally{db().execute("DROP TRIGGER reject_rebuild_activation");}
        aliasIs(2);assertThat(active()).isEqualTo(1);assertThat(f.job(id)).containsEntry("status","PUBLISHING").containsEntry("error_code","PUBLISH_DEPENDENCY_UNAVAILABLE");assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isZero();assertThat(db().queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,f.namespace)).isEqualTo(id);
        db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");due(id);wirePublication();scheduler.poll();assertThat(f.job(id)).containsEntry("status","PUBLISHED");assertThat(active()).isEqualTo(2);aliasIs(2);assertThat(calls()).isEqualTo(before);assertThat(leases.activate(claim)).isFalse();
    }
    @Test void acknowledgementFailureRollsBackVersionAndItemAndKeepsActiveSlotUntilRecovery()throws Exception{
        long id=ready();begin(id);int before=calls();db().execute("CREATE TRIGGER reject_rebuild_ack BEFORE UPDATE ON ops_product_index_rebuild_item FOR EACH ROW BEGIN IF NEW.acknowledged=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic acknowledgement rejection'; END IF; END");
        try{scheduler.poll();}finally{db().execute("DROP TRIGGER reject_rebuild_ack");}
        aliasIs(2);assertThat(active()).isEqualTo(2);assertThat(f.job(id)).containsEntry("status","PUBLISHING");assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isZero();assertThat(db().queryForObject("SELECT SUM(acknowledged) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isZero();assertThat(db().queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,f.namespace)).isNull();
        var next=new ProductRebuildCommand(UUID.randomUUID(),2,f.command.expectedContractFingerprint(),12,3,"REBUILD");f.code(()->f.service.request(next),ErrorCode.STATE_CONFLICT);assertThat(db().queryForObject("SELECT last_allocated_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,f.namespace)).isEqualTo(2);
        due(id);wirePublication();scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
    }
    @Test void unexpectedAliasIsHeldWithoutRemovingItAndCanRecoverAfterExplicitFixtureRestoration()throws Exception{
        long id=ready();begin(id);int before=calls();f.indexes.provisionVersion(3);changeAlias(1,3);scheduler.poll();aliasIs(3);assertThat(active()).isEqualTo(1);assertThat(f.job(id)).containsEntry("status","PUBLISHING").containsEntry("error_code","PUBLISH_ALIAS_CONFLICT");changeAlias(3,1);due(id);scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
    }
    @Test void currentCatalogVersionMustReachBuildingBeforeSwitchAndAcknowledgementNeverRegresses()throws Exception{
        long id=ready();begin(id);db().update("UPDATE mall_product SET version=3 WHERE id=88010001");scheduler.poll();aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_COVERAGE_INCOMPLETE");
        f.indexing.write(f.catalog.snapshot(88010001).orElseThrow());var versions=tx(new ProductSearchVersionService(new JdbcProductSearchVersionRepository(db())));new TransactionTemplate(ProductRebuildExecutionIT.manager).executeWithoutResult(s->assertThat(versions.acknowledge(88010001,3)).isTrue());int before=calls();due(id);scheduler.poll();published(id);assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isEqualTo(3);assertThat(db().queryForObject("SELECT version FROM mall_product WHERE id=88010001",Integer.class)).isEqualTo(3);assertThat(calls()).isEqualTo(before);
    }
    @Test void revokedPublisherCannotSwitchUntilAnotherCurrentAdminExplicitlyReauthorizes()throws Exception{
        long id=ready();var command=confirm(id);begin(id);var old=leases.claim(f.namespace,"revoked-publisher").orElseThrow();db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");executor.execute(old);aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_PERMISSION_REVOKED");f.actor.set(950003);f.service.requestPublication(id,command);assertThat(db().queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=?",Long.class,id)).isEqualTo(950003L);assertThat(leases.activate(old)).isFalse();int before=calls();scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLICATION_REAUTHORIZED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
    }
    @Test void publishAdmissionAuditRejectionLeavesReadyAndNoPublisher()throws Exception{
        long id=ready();var command=confirm(id);db().execute("CREATE TRIGGER reject_publish_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic publish audit rejection'; END IF; END");try{f.code(()->f.service.requestPublication(id,command),ErrorCode.DEPENDENCY_UNAVAILABLE);}finally{db().execute("DROP TRIGGER reject_publish_audit");}assertThat(f.job(id)).containsEntry("status","READY");assertThat(db().queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=?",Long.class,id)).isNull();aliasIs(1);begin(id);scheduler.poll();published(id);
    }
    @Test void sameManifestCountWithWrongVersionCannotPublish()throws Exception{
        long id=ready();begin(id);db().update("UPDATE ops_product_index_rebuild_item SET projected_version=99 WHERE job_id=? AND product_id=88010001",id);scheduler.poll();aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_COVERAGE_INCOMPLETE");db().update("UPDATE ops_product_index_rebuild_item SET projected_version=2 WHERE job_id=? AND product_id=88010001",id);due(id);scheduler.poll();published(id);
    }
    @Test void lateOldPublicationCannotChangeAliasAfterAnotherGenerationHasPublished()throws Exception{
        long first=ready();begin(first);var old=leases.claim(f.namespace,"old-publisher").orElseThrow();executor.execute(old);published(first);
        var preview=f.service.preview();long second=Long.parseLong(f.service.request(new ProductRebuildCommand(UUID.randomUUID(),preview.activeGeneration(),preview.contractFingerprint(),12,3,"REBUILD")).id());f.finish(second);begin(second);scheduler.poll();published(second);aliasIs(3);
        assertThatThrownBy(()->gateway.switchAlias(old.job())).isInstanceOf(IllegalStateException.class);aliasIs(3);assertThat(active()).isEqualTo(3);assertThat(leases.activate(old)).isFalse();
    }
    @Test void expiredPublicationLeaseCanReconcileWithoutCostAndOldTokenCannotCommit()throws Exception{
        long id=ready();begin(id);var old=leases.claim(f.namespace,"lost-publication-worker").orElseThrow();db().update("UPDATE ops_product_index_rebuild SET lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);var next=leases.claim(f.namespace,"replacement-publication-worker").orElseThrow();assertThat(next.token()).isNotEqualTo(old.token());assertThat(leases.activate(old)).isFalse();int before=calls();executor.execute(next);published(id);assertThat(calls()).isEqualTo(before);assertThat(db().queryForObject("SELECT publish_attempts FROM ops_product_index_rebuild WHERE id=?",Integer.class,id)).isEqualTo(2);
    }
    @Test void actualAliasHttpResponseLossReconcilesWithoutAnotherEmbedding()throws Exception{
        long id=ready();begin(id);int before=calls();
        try(var proxy=new ProductPublicationResponseLossFixture()){
            var lostResponseGateway=new ElasticsearchProductIndexPublication(proxy.client,f.indexes);
            var lostResponseExecutor=tx(new ProductPublicationExecutor(leases,lostResponseGateway,f.catalog,f.indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),f.descriptor,f.properties,f.heartbeat,Clock.systemUTC()));
            lostResponseExecutor.execute(leases.claim(f.namespace,"lost-response-worker").orElseThrow());
            responseLossAliasUpdates=proxy.aliasUpdates.get();assertThat(responseLossAliasUpdates).isPositive();
        }
        aliasIs(2);assertThat(active()).isEqualTo(1);assertThat(f.job(id)).containsEntry("status","PUBLISHING").containsEntry("error_code","PUBLISH_DEPENDENCY_UNAVAILABLE");assertThat(db().queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,f.namespace)).isEqualTo(id);
        due(id);wirePublication();scheduler.poll();published(id);assertThat(calls()).isEqualTo(before);
    }
    @Test void concurrentExplicitPublishAndPollingProduceOneSwitchAndAudit()throws Exception{
        long id=ready();var command=confirm(id);var start=new CountDownLatch(1);var threads=Executors.newFixedThreadPool(2);f.threads.add(threads);
        Callable<String> request=()->{start.await();return f.service.requestPublication(id,command).status();};var a=threads.submit(request);var b=threads.submit(request);start.countDown();assertThat(a.get(10,TimeUnit.SECONDS)).isEqualTo("PUBLISHING");assertThat(b.get(10,TimeUnit.SECONDS)).isEqualTo("PUBLISHING");
        int before=calls();var first=threads.submit(scheduler::poll);var second=threads.submit(scheduler::poll);first.get(15,TimeUnit.SECONDS);second.get(15,TimeUnit.SECONDS);published(id);assertThat(calls()).isEqualTo(before);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISH_REQUESTED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_PUBLISHED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
    }

    @Test void newCatalogRowAfterReadyMustBeCoveredByNormalDualWriteBeforePublication()throws Exception{
        long id=ready();begin(id);int before=calls();
        db().update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,version,search_version,created_by,updated_by) SELECT 88010013,'SYNTHETIC-REBUILD-NEW',category_id,brand_id,'Synthetic new tombstone','OFF_SALE',0,0,created_by,updated_by FROM mall_product WHERE id=88010001");
        try{
            scheduler.poll();aliasIs(1);assertThat(f.job(id)).containsEntry("error_code","PUBLISH_COVERAGE_INCOMPLETE");
            f.indexing.write(f.catalog.snapshot(88010013).orElseThrow());due(id);scheduler.poll();published(id);
            assertThat(ProductRebuildExecutionIT.es.count(r->r.index(f.namespace+"_product_v2")).count()).isEqualTo(13);
            assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isEqualTo(12);
            assertThat(db().queryForObject("SELECT search_version FROM mall_product WHERE id=88010013",Integer.class)).isZero();assertThat(calls()).isEqualTo(before);
        }finally{db().update("DELETE FROM mall_product WHERE id=88010013 AND product_no='SYNTHETIC-REBUILD-NEW'");}
    }

}
