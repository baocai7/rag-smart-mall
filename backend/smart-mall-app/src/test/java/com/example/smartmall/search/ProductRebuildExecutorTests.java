package com.example.smartmall.search;

import static com.example.smartmall.search.ProductRebuildFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;

class ProductRebuildExecutorTests {
    final ProductRebuildLeaseService leases=mock(ProductRebuildLeaseService.class);
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    final ProductIndexingService indexing=mock(ProductIndexingService.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final EmbeddingContractDescriptor models=mock(EmbeddingContractDescriptor.class);
    final ScheduledExecutorService heartbeat=mock(ScheduledExecutorService.class);
    final ScheduledFuture<?> task=mock(ScheduledFuture.class);
    final AtomicReference<Runnable> tick=new AtomicReference<>();
    final MutableClock clock=new MutableClock();final ProductRebuildClaim claim=claim();
    ProductRebuildExecutor executor;
    @BeforeEach void setup(){
        executor=new ProductRebuildExecutor(leases,catalog,indexing,indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),models,new ProductRebuildProperties(true,2,1000,0,1000,Duration.ofSeconds(5)),heartbeat,clock);
        when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));when(models.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract(HASH,2,3,true));when(leases.heartbeat(claim)).thenReturn(true);when(leases.reserve(eq(claim),anyLong(),anyInt())).thenReturn(true);when(leases.checkpoint(eq(claim),anyLong(),anyLong())).thenReturn(true);
        doAnswer(i->{tick.set(i.getArgument(0));return task;}).when(heartbeat).scheduleWithFixedDelay(any(Runnable.class),eq(1000L),eq(1000L),eq(TimeUnit.MILLISECONDS));
    }
    CatalogProductProjectionSnapshot onSale(long id){var p=mock(CatalogProductIndexView.class);when(p.id()).thenReturn(id);when(p.version()).thenReturn(4L);return new CatalogProductProjectionSnapshot(id,4,Optional.of(p));}
    void oneProduct(){var p=onSale(100);when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L));when(catalog.scanProductIds(100,1)).thenReturn(List.of());when(catalog.snapshot(100)).thenReturn(Optional.of(p));when(indexing.writeInto(p,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));}
    @Test void batchCheckpointsEachItemAndReleasesForNextPage(){var p=onSale(100);var deleted=new CatalogProductProjectionSnapshot(200,5,Optional.empty());when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L,200L,300L));when(catalog.snapshot(100)).thenReturn(Optional.of(p));when(catalog.snapshot(200)).thenReturn(Optional.of(deleted));when(indexing.writeInto(p,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));when(indexing.writeInto(deleted,2)).thenReturn(new ProductIndexingService.VerifiedWrite(5,ProductIndexStore.WriteOutcome.APPLIED));executor.execute(claim);var order=inOrder(leases,indexing);order.verify(leases).reserve(claim,100,3);order.verify(indexing).writeInto(p,2);order.verify(leases).checkpoint(claim,100,4);order.verify(leases).reserve(claim,200,0);order.verify(indexing).writeInto(deleted,2);order.verify(leases).checkpoint(claim,200,5);verify(leases).release(claim,false);verify(task).cancel(false);}
    @Test void finalPageBecomesReadyWithoutAliasOrSqlVersionMutation(){oneProduct();executor.execute(claim);verify(leases).release(claim,true);verify(indexes).provisionVersion(2);verify(indexes,never()).switchReadAlias(any());}
    @Test void failedReservationStopsBeforeProviderAndCheckpoint(){oneProduct();when(leases.reserve(claim,100,3)).thenReturn(false);executor.execute(claim);verifyNoInteractions(indexing);verify(leases,never()).checkpoint(any(),anyLong(),anyLong());verify(leases,never()).release(any(),anyBoolean());}
    @Test void changedContractFailsBeforeProvisionOrCatalogRead(){when(models.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true));executor.execute(claim);verify(leases).fail(claim,ProductRebuildFailure.CONTRACT_CHANGED);verify(indexes,never()).provisionVersion(anyInt());verifyNoInteractions(catalog,indexing);}
    @Test void providerQuotaUsesOnlyFixedFailureCode(){oneProduct();when(indexing.writeInto(any(),eq(2))).thenThrow(new ProductIndexExecutionException(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));executor.execute(claim);verify(leases).fail(claim,ProductRebuildFailure.MODEL_QUOTA_EXHAUSTED);verify(leases,never()).checkpoint(any(),anyLong(),anyLong());}
    @Test void lostLeasePreventsAnyFurtherRemoteWork(){when(leases.heartbeat(claim)).thenReturn(false);executor.execute(claim);verifyNoInteractions(catalog,indexing,models);verify(leases,never()).fail(any(),any());verify(indexes,never()).provisionVersion(anyInt());}
    @Test void timeoutClearsOnlyMonitorInterruptAndRecordsTerminalBound(){oneProduct();when(indexing.writeInto(any(),eq(2))).thenAnswer(i->{clock.value=clock.value.plusSeconds(6);tick.get().run();return new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED);});executor.execute(claim);assertThat(Thread.currentThread().isInterrupted()).isFalse();verify(leases).fail(claim,ProductRebuildFailure.BUILD_BATCH_TIMEOUT);verify(leases,never()).checkpoint(any(),anyLong(),anyLong());}
    @Test void namespaceMismatchDoesNotTouchForeignLease(){var job=mock(ProductRebuildJob.class);when(job.namespace()).thenReturn("other-namespace");assertThatThrownBy(()->executor.execute(new ProductRebuildClaim(job,"owner","token"))).isInstanceOf(IllegalArgumentException.class);verifyNoInteractions(leases,catalog,indexing,heartbeat);}
    ProductRebuildClaim repairClaim(){var j=claim.job();return new ProductRebuildClaim(new ProductRebuildJob(j.id(),j.jobNo(),j.namespace(),j.requestedBy(),j.requestHash(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint(),j.maxProducts(),3,0,0,0,j.status(),null,j.leaseOwner(),j.leaseToken(),j.leaseUntil(),j.createdAt(),j.startedAt(),null,200L,5L),"owner","token");}
    void repairLease(ProductRebuildClaim repair){when(leases.heartbeat(repair)).thenReturn(true);when(leases.reserve(eq(repair),anyLong(),anyInt())).thenReturn(true);when(leases.checkpoint(eq(repair),anyLong(),anyLong())).thenReturn(true);when(leases.repairSourceVerified(repair.job())).thenReturn(true);}
    @Test void repairReservesOnlySelectedProductAndCopiesOtherVectors(){var repair=repairClaim();repairLease(repair);when(leases.repairTargetSeen(repair.job())).thenReturn(true);var a=onSale(100);var b=onSale(200);when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L,200L));when(catalog.scanProductIds(200,1)).thenReturn(List.of());when(catalog.snapshot(100)).thenReturn(Optional.of(a));when(catalog.snapshot(200)).thenReturn(Optional.of(b));when(indexing.reuseInto(a,1,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));when(indexing.writeInto(b,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));executor.execute(repair);verify(leases).reserve(repair,100,0);verify(leases).reserve(repair,200,3);verify(indexing,never()).writeInto(a,2);verify(leases).release(repair,true);}
    @Test void repairNeverBecomesReadyIfTargetPhysicallyDisappeared(){var repair=repairClaim();repairLease(repair);when(catalog.scanProductIds(0,3)).thenReturn(List.of());when(catalog.scanProductIds(0,1)).thenReturn(List.of());executor.execute(repair);verify(leases).fail(repair,ProductRebuildFailure.REPAIR_TARGET_DISAPPEARED);verify(leases,never()).release(eq(repair),anyBoolean());verifyNoInteractions(indexing);}
    @Test void repairSourceFailureNeverFallsBackToFullEmbedding(){var repair=repairClaim();repairLease(repair);var a=onSale(100);when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L));when(catalog.snapshot(100)).thenReturn(Optional.of(a));when(indexing.reuseInto(a,1,2)).thenThrow(new ProductIndexReuseException(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT));executor.execute(repair);verify(leases).fail(repair,ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);verify(indexing,never()).writeInto(any(),anyInt());verify(leases,never()).release(eq(repair),anyBoolean());}
    static final class MutableClock extends Clock {Instant value=NOW.toInstant(ZoneOffset.UTC);@Override public ZoneId getZone(){return ZoneOffset.UTC;}@Override public Clock withZone(ZoneId zone){return this;}@Override public Instant instant(){return value;}}
}
