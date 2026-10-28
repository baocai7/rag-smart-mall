package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.catalog.application.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProductIndexRoutingTests {
    final ProductSearchIndexContract active=new ProductSearchIndexContract("route-test",1,2),building=new ProductSearchIndexContract("route-test",2,2);
    final ProductIndexRoute dual=new ProductIndexRoute(1,2,2,99L,1);
    final ProductSearchIndexProvisioner provisioner=mock(ProductSearchIndexProvisioner.class);
    final ProductIndexAssembler assembler=mock(ProductIndexAssembler.class);
    final ProductIndexStore store=mock(ProductIndexStore.class);
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    final ProductIndexingService service=new ProductIndexingService(provisioner,assembler,store,routing,mock(com.example.smartmall.search.domain.ProductIndexReuseReader.class));
    final CatalogProductIndexView view=mock(CatalogProductIndexView.class);
    final ProductIndexDocument document=mock(ProductIndexDocument.class);
    CatalogProductProjectionSnapshot snapshot(){when(view.id()).thenReturn(100L);when(view.version()).thenReturn(4L);return new CatalogProductProjectionSnapshot(100,4,Optional.of(view));}
    void setupDual(){when(provisioner.configuredContract()).thenReturn(active);when(routing.resolve(active)).thenReturn(dual);when(provisioner.provisionVersion(1)).thenReturn(active);when(provisioner.provisionVersion(2)).thenReturn(building);when(assembler.assemble(view,2)).thenReturn(document);}

    @Test void absentStateKeepsConfiguredGenerationAndPersistedStateOverridesOldConfig(){
        var repo=mock(ProductIndexRoutingRepository.class);var routes=new ProductIndexRoutingService(repo);when(repo.find("route-test")).thenReturn(Optional.empty());
        assertThat(routes.resolve(active).activeGeneration()).isEqualTo(1);
        when(repo.find("route-test")).thenReturn(Optional.of(new ProductIndexRoute(5,2,null,null,6)));
        assertThat(routes.resolve(active).activeGeneration()).isEqualTo(5);
        when(repo.find("route-test")).thenReturn(Optional.of(new ProductIndexRoute(5,3,null,null,6)));
        assertThatThrownBy(()->routes.resolve(active)).isInstanceOf(IllegalStateException.class);
    }
    @Test void buildingWritePrecedesActiveWithOneEmbeddingAndActiveOutcomeReturned(){
        var input=snapshot();setupDual();when(store.upsert(building,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);when(store.upsert(active,document)).thenReturn(ProductIndexStore.WriteOutcome.REPLAYED);
        assertThat(service.write(input).outcome()).isEqualTo(ProductIndexStore.WriteOutcome.REPLAYED);
        var order=inOrder(store);order.verify(store).upsert(building,document);order.verify(store).upsert(active,document);verify(assembler,times(1)).assemble(view,2);verify(routing,never()).abandonUnpublishedBuilding(any(),any());
    }
    @Test void failedUnpublishedBuildingCanBeAbandonedWithoutLosingActiveUpdate(){
        var input=snapshot();setupDual();when(store.upsert(building,document)).thenThrow(new IllegalStateException("synthetic"));when(routing.abandonUnpublishedBuilding(active,dual)).thenReturn(true);when(store.upsert(active,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        assertThat(service.write(input).outcome()).isEqualTo(ProductIndexStore.WriteOutcome.APPLIED);var order=inOrder(store,routing,mock(com.example.smartmall.search.domain.ProductIndexReuseReader.class));order.verify(store).upsert(building,document);order.verify(routing).abandonUnpublishedBuilding(active,dual);order.verify(store).upsert(active,document);verify(assembler,times(1)).assemble(view,2);
    }
    @Test void publishingBuildingFailureMustNotAdvanceOldActiveAlone(){
        var input=snapshot();setupDual();when(store.upsert(building,document)).thenThrow(new IllegalStateException("synthetic"));when(routing.abandonUnpublishedBuilding(active,dual)).thenReturn(false);
        assertThatThrownBy(()->service.write(input)).isInstanceOf(ProductIndexExecutionException.class).satisfies(e->assertThat(((ProductIndexExecutionException)e).failure()).isEqualTo(ProductIndexFailure.INDEX_UNAVAILABLE));verify(store,never()).upsert(active,document);
    }
    @Test void failedBuildingProvisionCanBeAbandonedBeforeOneActiveEmbedding(){
        var input=snapshot();setupDual();when(provisioner.provisionVersion(2)).thenThrow(new IllegalStateException("synthetic"));when(routing.abandonUnpublishedBuilding(active,dual)).thenReturn(true);when(store.upsert(active,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        service.write(input);verify(store).upsert(active,document);verify(store,never()).upsert(eq(building),any());verify(assembler,times(1)).assemble(view,2);
    }
    @Test void tombstoneAlsoWritesBuildingFirstWithoutEmbedding(){
        setupDual();when(store.delete(building,"100",4)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);when(store.delete(active,"100",4)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        service.write(new CatalogProductProjectionSnapshot(100,4,Optional.empty()));var order=inOrder(store);order.verify(store).delete(building,"100",4);order.verify(store).delete(active,"100",4);verifyNoInteractions(assembler);
    }
    @Test void explicitBackfillWritesOnlyItsTargetAndNeverAcknowledgesOtherGeneration(){
        var input=snapshot();when(provisioner.provisionVersion(2)).thenReturn(building);when(assembler.assemble(view,2)).thenReturn(document);when(store.upsert(building,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        service.writeInto(input,2);verify(store).upsert(building,document);verify(store,never()).upsert(eq(active),any());verifyNoInteractions(routing);
    }
    @Test void activeProvisionFailureSpendsNoModelCallsAndDoesNotAbandonBuilding(){
        var input=snapshot();setupDual();when(provisioner.provisionVersion(1)).thenThrow(new IllegalStateException("synthetic"));assertThatThrownBy(()->service.write(input)).isInstanceOf(ProductIndexExecutionException.class);verifyNoInteractions(assembler,store);verify(routing,never()).abandonUnpublishedBuilding(any(),any());
    }
    @Test void malformedRouteCannotDropItsBuildingJobBinding(){
        assertThatThrownBy(()->new ProductIndexRoute(2,2,1,99L,0)).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->new ProductIndexRoute(1,2,2,null,0)).isInstanceOf(IllegalArgumentException.class);
    }
}
