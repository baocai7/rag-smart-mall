package com.example.smartmall.search;

import static com.example.smartmall.search.ProductRebuildFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class ProductPublicationLeaseServiceTests {
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    final ProductSearchVersionService versions=mock(ProductSearchVersionService.class);
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    final ProductPublicationClaim claim=new ProductPublicationClaim(status(job(1,3,1,10,12),"PUBLISHING",null),7,"owner","token");
    final ProductPublicationLeaseService leases=new ProductPublicationLeaseService(repo,versions,catalog,new TraceIdGenerator(),Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    @BeforeEach void setup(){when(repo.lockPublication(claim,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(2,2,2,null)));}
    @Test void claimUsesNewTokenAndOneMinuteLease(){leases.claim(NS,"worker");verify(repo).claimPublication(eq(NS),eq("worker"),argThat(t->UUID.fromString(t)!=null),eq(NOW),eq(NOW.plusSeconds(60)));}
    @Test void alreadySwitchedRouteCanReconcileWithoutCurrentPublisherPermission(){assertThat(leases.activate(claim)).isTrue();verify(repo,never()).activatePublication(any(),any());verify(repo,never()).mayManage(anyLong());}
    @Test void preSwitchMustHaveSourceRouteAndCurrentPermission(){when(repo.lockPublication(claim,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(1,2,2,10L)));when(repo.mayManage(7)).thenReturn(false);assertThat(leases.permitSwitch(claim)).isFalse();when(repo.mayManage(7)).thenReturn(true);assertThat(leases.permitSwitch(claim)).isTrue();}
    @Test void missingClaimCannotAcknowledgeOrDefer(){when(repo.lockPublication(claim,NOW)).thenReturn(Optional.empty());assertThat(leases.acknowledgeBatch(claim)).isFalse();leases.defer(claim,ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);verify(repo,never()).items(anyLong(),anyLong(),anyInt(),anyBoolean());verify(repo,never()).deferPublication(any(),any(),any(),any());}
    @Test void rejectedVersionNeverAcknowledgesItemOrPublishes(){when(repo.items(10,0,20,true)).thenReturn(List.of(new ProductRebuildRepository.Item(1,2)));when(catalog.projectionVersion(1)).thenReturn(Optional.of(2L));when(versions.acknowledge(1,2)).thenReturn(false);assertThatThrownBy(()->leases.acknowledgeBatch(claim)).isInstanceOf(IllegalStateException.class);verify(repo,never()).acknowledgeItem(anyLong(),anyLong(),any());verify(repo,never()).finishPublication(any(),any());}
    @Test void physicallyAbsentCatalogItemIsAuditedAndDoesNotInventSearchVersion(){when(repo.items(10,0,20,true)).thenReturn(List.of(new ProductRebuildRepository.Item(1,2)));when(repo.items(10,0,1,true)).thenReturn(List.of());when(catalog.projectionVersion(1)).thenReturn(Optional.empty());assertThat(leases.acknowledgeBatch(claim)).isTrue();verifyNoInteractions(versions);verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_ITEM_ABSENT"),contains("productId"));verify(repo).acknowledgeItem(10,1,NOW);verify(repo).finishPublication(claim,NOW);}
    @Test void operatorPermissionCannotSwitchFullJobButCanSwitchItsPersistedRepair(){
        when(repo.lockPublication(claim,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(1,2,2,10L)));
        when(repo.mayRepair(7)).thenReturn(true);assertThat(leases.permitSwitch(claim)).isFalse();
        var scoped=new ProductPublicationClaim(repair(claim.job(),100),7,"owner","token");
        when(repo.lockPublication(scoped,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(1,2,2,10L)));
        assertThat(leases.permitSwitch(scoped)).isTrue();when(repo.mayRepair(7)).thenReturn(false);assertThat(leases.permitSwitch(scoped)).isFalse();
    }
}
