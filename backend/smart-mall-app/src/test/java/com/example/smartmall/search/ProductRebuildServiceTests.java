package com.example.smartmall.search;

import static com.example.smartmall.search.ProductRebuildFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;

class ProductRebuildServiceTests {
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    final ProductIndexRoutingService routes=mock(ProductIndexRoutingService.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final EmbeddingContractDescriptor model=mock(EmbeddingContractDescriptor.class);
    final CurrentPrincipalProvider principal=mock(CurrentPrincipalProvider.class);
    final ProductSearchIndexContract configured=new ProductSearchIndexContract(NS,1,2);
    final AtomicReference<ProductRebuildJob> saved=new AtomicReference<>();
    ProductRebuildService service;
    ProductRebuildService service(boolean enabled){return new ProductRebuildService(repo,catalog,routes,indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),model,new ProductRebuildProperties(enabled,2,1000,0,1000,Duration.ofSeconds(30)),principal,new TraceIdGenerator(),Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));}
    @BeforeEach void setup(){
        service=service(true);when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));when(repo.mayManage(7)).thenReturn(true);
        when(indexes.configuredContract()).thenReturn(configured);when(routes.resolve(configured)).thenReturn(new ProductIndexRoute(1,2,null,null,0));when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract(HASH,2,3,true));when(catalog.projectionCounts()).thenReturn(new CatalogProductIndexQueryService.ProjectionCounts(2,1));when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(1,1,2,null));when(repo.findRequest(anyLong(),any())).thenAnswer(i->Optional.ofNullable(saved.get()));
        when(repo.insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any())).thenAnswer(i->{var c=(ProductRebuildCommand)i.getArgument(4);var j=new ProductRebuildJob(i.getArgument(0),i.getArgument(1),NS,7,i.getArgument(5),1,i.getArgument(6),2,HASH,c.maxProducts(),c.maxEmbeddingCalls(),0,0,0,"PENDING",null,null,null,null,NOW,null,null);saved.set(j);return j;});
    }
    void code(Runnable call,ErrorCode code){assertThatThrownBy(call::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
    @Test void previewExplainsWorstCaseReservationWithoutQueueOrModelCalls(){var p=service.preview();assertThat(p.maximumAttemptsPerProduct()).isEqualTo(3);assertThat(p.maximumCallReservation()).isEqualTo(3);assertThat(p.activeGeneration()).isEqualTo(1);verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());}
    @Test void requestBindsOneGenerationAndAuditThenReplaysEvenWhenDisabled(){var first=service.request(command());var replay=service(false).request(command());assertThat(replay).isEqualTo(first);verify(repo,times(1)).bind(NS,Long.parseLong(first.id()),2,NOW);verify(repo,times(1)).audit(eq(7L),anyString(),eq(Long.parseLong(first.id())),eq("PRODUCT_REBUILD_REQUESTED"),anyString());verify(model,times(1)).describe("ik_smart");}
    @Test void sameRequestKeyCannotChangeItsConfirmedLimits(){service.request(command());var c=command();code(()->service.request(new ProductRebuildCommand(c.requestId(),1,HASH,9,12,"REBUILD")),ErrorCode.STATE_CONFLICT);verify(repo,times(1)).bind(anyString(),anyLong(),anyInt(),any());}
    @Test void signedRoleClaimsDoNotReplaceCurrentDatabasePermission(){when(repo.mayManage(7)).thenReturn(false);code(()->service.request(command()),ErrorCode.ACCESS_DENIED);verify(repo,never()).lockState(anyString(),anyInt(),anyInt(),any());}
    @Test void unauthenticatedAndUnavailableAuthorizationFailBeforeAdmission(){when(principal.current()).thenReturn(Optional.empty());code(()->service.preview(),ErrorCode.UNAUTHORIZED);when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.request(command()),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void staleGenerationAndConcurrentActiveJobDoNotAllocate(){when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(2,2,2,null));code(()->service.request(command()),ErrorCode.STATE_CONFLICT);when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(1,2,2,99L));code(()->service.request(command()),ErrorCode.STATE_CONFLICT);assertThat(saved.get()).isNull();}
    @Test void conservativeUpperBoundMustFitExplicitCallAndProductCaps(){var c=command();code(()->service.request(new ProductRebuildCommand(c.requestId(),1,HASH,10,2,"REBUILD")),ErrorCode.VALIDATION_FAILED);when(catalog.projectionCounts()).thenReturn(new CatalogProductIndexQueryService.ProjectionCounts(11,1));code(()->service.request(command()),ErrorCode.VALIDATION_FAILED);assertThat(saved.get()).isNull();}
    @Test void deploymentContractChangeDoesNotSilentlyAdmitOldPreview(){when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true));code(()->service.request(command()),ErrorCode.STATE_CONFLICT);assertThat(saved.get()).isNull();}
    @Test void cancellationIsNaturalIdempotentAndCannotCancelPublishing(){var initial=job(0,3,0,10,12);when(repo.find(10,NS)).thenReturn(Optional.of(initial));when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any())).thenAnswer(i->{when(repo.find(10,NS)).thenReturn(Optional.of(status(initial,"CANCELLED","CANCELLED_BY_ADMIN")));return true;});assertThat(service.cancel(10).status()).isEqualTo("CANCELLED");assertThat(service.cancel(10).status()).isEqualTo("CANCELLED");verify(repo,times(1)).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_CANCELLED"),anyString());when(repo.find(11,NS)).thenReturn(Optional.of(new ProductRebuildJob(11,"PR-11",NS,7,"b".repeat(64),1,2,2,HASH,10,12,0,0,0,"PUBLISHING",null,null,null,null,NOW,NOW,null)));code(()->service.cancel(11),ErrorCode.STATE_CONFLICT);}
    @Test void viewNeverExposesLeaseRequestHashOrRawError()throws Exception{var value=ProductRebuildService.view(status(job(0,3,0,10,12),"FAILED","UPSTREAM_PRIVATE_DETAIL"));assertThat(value.errorCode()).isEqualTo("REBUILD_FAILED");var json=new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(value);assertThat(json).doesNotContain("leaseOwner","leaseToken","requestHash","UPSTREAM_PRIVATE_DETAIL","namespace");}
    @Test void commandRequiresExactConfirmationAndFinitePositiveCaps(){var c=command();assertThatThrownBy(()->new ProductRebuildCommand(c.requestId(),1,HASH,0,12,"REBUILD")).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->new ProductRebuildCommand(c.requestId(),1,HASH,10,12,"rebuild")).isInstanceOf(IllegalArgumentException.class);}
    void publicationFixture(String state){var j=status(job(2,3,2,10,12),state,null);when(repo.find(10,NS)).thenReturn(Optional.of(j));doAnswer(i->repo.find(10,NS)).when(repo).lockJob(10,NS);when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(1,2,2,10L));when(repo.itemCount(10)).thenReturn(2L);}
    ProductRebuildPublishCommand publication(){return new ProductRebuildPublishCommand(1,2,HASH,"PUBLISH");}
    @Test void readyPublicationIsDurableAndNaturallyIdempotent(){publicationFixture("READY");doAnswer(i->{when(repo.find(10,NS)).thenReturn(Optional.of(status(job(2,3,2,10,12),"PUBLISHING",null)));when(repo.publisher(10)).thenReturn(7L);return null;}).when(repo).beginPublication(10,7,NOW);assertThat(service.requestPublication(10,publication()).status()).isEqualTo("PUBLISHING");assertThat(service.requestPublication(10,publication()).status()).isEqualTo("PUBLISHING");verify(repo,times(1)).beginPublication(10,7,NOW);verify(repo,times(1)).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_PUBLISH_REQUESTED"),anyString());}
    @Test void changedPublicationConfirmationAndIncompleteManifestCannotBegin(){publicationFixture("READY");code(()->service.requestPublication(10,new ProductRebuildPublishCommand(1,3,HASH,"PUBLISH")),ErrorCode.STATE_CONFLICT);when(repo.itemCount(10)).thenReturn(1L);code(()->service.requestPublication(10,publication()),ErrorCode.STATE_CONFLICT);verify(repo,never()).beginPublication(anyLong(),anyLong(),any());}
    @Test void publishedReplayRequiresCurrentPermissionButNoCurrentProvider(){publicationFixture("PUBLISHED");when(model.describe(anyString())).thenThrow(new IllegalStateException("Synthetic unavailable"));assertThat(service(false).requestPublication(10,publication()).status()).isEqualTo("PUBLISHED");when(repo.mayManage(7)).thenReturn(false);code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);}
    @Test void currentAdminCanExplicitlyReauthorizeRevokedPublisher(){publicationFixture("PUBLISHING");when(repo.publisher(10)).thenReturn(8L);when(repo.mayManage(8)).thenReturn(false);service.requestPublication(10,publication());verify(repo).reauthorizePublication(10,7,NOW);verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_PUBLICATION_REAUTHORIZED"),anyString());}
    @Test void publicationErrorsAreSafeAndConfirmationIsExact(){assertThat(ProductRebuildService.view(status(job(2,3,2,10,12),"PUBLISHING","PUBLISH_ALIAS_CONFLICT")).errorCode()).isEqualTo("PUBLISH_ALIAS_CONFLICT");assertThatThrownBy(()->new ProductRebuildPublishCommand(1,2,HASH,"publish")).isInstanceOf(IllegalArgumentException.class);}

    @Test void historyIsNamespaceBoundAndReturnsCursorOnlyWhenAnotherRowExists(){var row=job(2,3,2,10,12);when(repo.list(NS,null,2)).thenReturn(List.of(row,row));var page=service.list(null,1);assertThat(page.items()).hasSize(1);assertThat(page.nextCursor()).isEqualTo("10");verify(repo).list(NS,null,2);when(repo.list(NS,10L,2)).thenReturn(List.of(row));assertThat(service.list(10L,1).nextCursor()).isNull();}
    @Test void historyRechecksPermissionAndFailsClosedForInvalidBoundsOrDependency(){code(()->service.list(null,51),ErrorCode.VALIDATION_FAILED);code(()->service.list(0L,20),ErrorCode.VALIDATION_FAILED);when(repo.list(NS,null,21)).thenThrow(new DataAccessResourceFailureException("Synthetic unavailable"));code(()->service.list(null,20),ErrorCode.DEPENDENCY_UNAVAILABLE);when(repo.mayManage(7)).thenReturn(false);code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);}

    ProductRebuildJob publishedSource(){return new ProductRebuildJob(5,"PR-5",NS,7,"b".repeat(64),1,1,2,HASH,10,12,2,3,200,"PUBLISHED",null,null,null,null,NOW,NOW,NOW);}
    ProductRepairCommand repair(){return new ProductRepairCommand(command().requestId(),100,1,HASH,10,3,"REPAIR");}
    @Test void repairRejectsUnprovenSourceAndFreshDatabaseRevocation(){code(()->service.requestRepair(repair()),ErrorCode.STATE_CONFLICT);assertThat(saved.get()).isNull();when(repo.mayManage(7)).thenReturn(false);code(()->service.previewRepair(100),ErrorCode.ACCESS_DENIED);}
    @Test void repairPreviewBudgetsOnlyTargetEvenWhenWholeCatalogIsSearchable(){when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));when(catalog.projectionCounts()).thenReturn(new CatalogProductIndexQueryService.ProjectionCounts(10,10));var product=mock(com.example.smartmall.catalog.application.CatalogProductIndexView.class);when(product.id()).thenReturn(100L);when(product.version()).thenReturn(4L);var snapshot=new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.of(product));when(catalog.snapshot(100)).thenReturn(Optional.of(snapshot));assertThat(service.previewRepair(100).maximumCallReservation()).isEqualTo(3);when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));assertThat(service.previewRepair(100).maximumCallReservation()).isZero();}
    @Test void sameUuidCannotChangeFromFullToRepairScope(){service.request(command());code(()->service.requestRepair(repair()),ErrorCode.STATE_CONFLICT);verify(repo,never()).configureRepair(anyLong(),anyLong(),anyLong(),any());}

    void operator(){when(repo.mayManage(7)).thenReturn(false);when(repo.mayRepair(7)).thenReturn(true);}
    void scopedJob(String state){publicationFixture(state);when(repo.find(10,NS)).thenReturn(Optional.of(ProductRebuildFixtures.repair(status(job(2,3,2,10,3),state,null),100)));}
    @Test void operatorAuthorityNeverAdmitsFullRebuildOrLegacyAdministratorActions(){
        operator();code(()->service.request(command()),ErrorCode.ACCESS_DENIED);code(()->service.preview(),ErrorCode.ACCESS_DENIED);
        code(()->service.list(null,10),ErrorCode.ACCESS_DENIED);code(()->service.detail(10),ErrorCode.ACCESS_DENIED);
        code(()->service.cancel(10),ErrorCode.ACCESS_DENIED);code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);
        code(()->service.previewRepair(100),ErrorCode.ACCESS_DENIED);code(()->service.requestRepair(repair()),ErrorCode.ACCESS_DENIED);
        verify(repo,never()).lockState(anyString(),anyInt(),anyInt(),any());
    }
    @Test void scopedPreviewUsesTargetBudgetAndFreshOperatorPermission(){
        operator();when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        assertThat(service.previewScopedRepair(100).maximumCallReservation()).isZero();
        when(repo.mayRepair(7)).thenReturn(false);code(()->service.previewScopedRepair(100),ErrorCode.ACCESS_DENIED);
    }
    @Test void scopedAdmissionKeepsRepairProvenanceAndIdempotentBudget(){
        operator();when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        doAnswer(i->{saved.set(ProductRebuildFixtures.repair(saved.get(),100));return null;}).when(repo).configureRepair(anyLong(),eq(100L),eq(5L),any());
        when(repo.find(anyLong(),eq(NS))).thenAnswer(i->Optional.ofNullable(saved.get()));
        var first=service.requestScopedRepair(repair());assertThat(first.operation()).isEqualTo("PRODUCT_REPAIR");
        assertThat(first.repairProductId()).isEqualTo("100");assertThat(service(false).requestScopedRepair(repair())).isEqualTo(first);
        var c=repair();code(()->service.requestScopedRepair(new ProductRepairCommand(c.requestId(),101,1,HASH,10,3,"REPAIR")),ErrorCode.STATE_CONFLICT);
        verify(repo,times(1)).bind(anyString(),anyLong(),anyInt(),any());
    }
    @Test void productScopeHidesFullAndOtherProductJobsBeforeMutation(){
        operator();when(repo.find(10,NS)).thenReturn(Optional.of(job(2,3,2,10,12)));
        code(()->service.detailRepair(100,10),ErrorCode.RESOURCE_NOT_FOUND);
        code(()->service.cancelRepair(100,10),ErrorCode.RESOURCE_NOT_FOUND);
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.RESOURCE_NOT_FOUND);
        scopedJob("READY");code(()->service.detailRepair(101,10),ErrorCode.RESOURCE_NOT_FOUND);
        code(()->service.cancelRepair(101,10),ErrorCode.RESOURCE_NOT_FOUND);
        code(()->service.requestRepairPublication(101,10,publication()),ErrorCode.RESOURCE_NOT_FOUND);
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    @Test void operatorCanPublishOnlyTheExactReadyRepairAndReplaysPendingAuthorization(){
        operator();scopedJob("READY");service.requestRepairPublication(100,10,publication());
        verify(repo).beginPublication(10,7,NOW);verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REPAIR_PUBLISH_REQUESTED"),anyString());
        scopedJob("PUBLISHING");when(repo.publisher(10)).thenReturn(8L);when(repo.mayRepair(8)).thenReturn(true);
        assertThat(service(false).requestRepairPublication(100,10,publication()).status()).isEqualTo("PUBLISHING");
        verify(repo,never()).reauthorizePublication(anyLong(),anyLong(),any());
    }
    @Test void anotherCurrentOperatorCanExplicitlyReauthorizeRevokedRepairPublisher(){
        operator();scopedJob("PUBLISHING");when(repo.publisher(10)).thenReturn(8L);
        service.requestRepairPublication(100,10,publication());verify(repo).reauthorizePublication(10,7,NOW);
        verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED"),anyString());
    }
    @Test void scopedPublishedReplayStillRequiresFreshAuthorityButNoProvider(){
        operator();scopedJob("PUBLISHED");when(model.describe(anyString())).thenThrow(new IllegalStateException("unavailable"));
        assertThat(service(false).requestRepairPublication(100,10,publication()).status()).isEqualTo("PUBLISHED");
        when(repo.mayRepair(7)).thenReturn(false);code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.ACCESS_DENIED);
    }
    @Test void operatorCancellationIsScopedAndNaturallyIdempotent(){
        operator();scopedJob("READY");var initial=repo.find(10,NS).orElseThrow();
        when(repo.terminate(NS,10,ProductRebuildFailure.CANCELLED_BY_OPERATOR,"CANCELLED",NOW)).thenAnswer(i->{when(repo.find(10,NS)).thenReturn(Optional.of(status(initial,"CANCELLED","CANCELLED_BY_OPERATOR")));return true;});
        assertThat(service.cancelRepair(100,10).status()).isEqualTo("CANCELLED");assertThat(service.cancelRepair(100,10).status()).isEqualTo("CANCELLED");
        verify(repo,times(1)).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REPAIR_CANCELLED"),anyString());
    }
    @Test void scopedHistoryUsesProductBoundKeysetAndPermissionForEveryRead(){
        operator();scopedJob("READY");var row=repo.find(10,NS).orElseThrow();when(repo.listRepairs(NS,100,null,2)).thenReturn(List.of(row,row));
        var page=service.listRepairs(100,null,1);assertThat(page.nextCursor()).isEqualTo("10");
        code(()->service.listRepairs(100,null,21),ErrorCode.VALIDATION_FAILED);
        when(repo.mayRepair(7)).thenReturn(false);code(()->service.listRepairs(100,null,1),ErrorCode.ACCESS_DENIED);
    }
}
