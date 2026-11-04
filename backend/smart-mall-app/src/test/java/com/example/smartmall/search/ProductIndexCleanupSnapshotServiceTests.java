package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.example.smartmall.search.ProductRebuildFixtures.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;

class ProductIndexCleanupSnapshotServiceTests {
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final ProductSearchIndexContract configured=new ProductSearchIndexContract(NS,1,2);
    final ProductIndexCleanupSnapshotService service=new ProductIndexCleanupSnapshotService(repo,routing,indexes,principals,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    @BeforeEach void setup(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));when(repo.mayManage(7)).thenReturn(true);when(indexes.configuredContract()).thenReturn(configured);when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(2,2,null,null,1));when(repo.activeJob(NS)).thenReturn(Optional.empty());when(repo.publishedGeneration(NS,2)).thenReturn(Optional.of(status(job(2,3,100,10,3),"PUBLISHED",null)));when(repo.list(NS,null,11)).thenReturn(List.of());}
    @Test void loadUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = ProductIndexCleanupSnapshotService.class.getMethod("load", Long.class, int.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    @Test void confirmUsesShortRepeatableReadTransaction() throws Exception {
        var transaction = ProductIndexCleanupSnapshotService.class.getMethod("confirm", ProductIndexCleanupSnapshotService.Snapshot.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    @Test void confirmThenCurrentGrantRevocationAfterRouteCheckWithholdsPreview(){
        var snapshot=service.load(null,10);
        when(repo.activeJob(NS)).thenAnswer(i->{when(repo.mayManage(7)).thenReturn(false);return Optional.empty();});
        assertThatThrownBy(()->service.confirm(snapshot)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    @Test void currentPermissionIsRequiredBothBeforeAndAfterRemoteObservation(){var snapshot=service.load(null,10);assertThat(snapshot.rollbackGeneration()).isEqualTo(1);when(repo.mayManage(7)).thenReturn(false);assertThatThrownBy(()->service.confirm(snapshot)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));}
    @Test void orphanBuildingBindingFailsClosed(){when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(1,2,2,10L,1));code(()->service.load(null,10),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void changedRoutingRevisionInvalidatesPreview(){var s=service.load(null,10);when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(2,2,null,null,2));assertThatThrownBy(()->service.confirm(s)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
    @Test void authenticationAndBoundsAreCheckedBeforeCatalogReads(){when(principals.current()).thenReturn(Optional.empty());assertThatThrownBy(()->service.load(null,10)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));verify(repo,never()).list(anyString(),any(),anyInt());}
    @Test void invalidCleanupSnapshotBoundsAreRejectedBeforeAuthorization(){code(()->service.load(0L,10),ErrorCode.VALIDATION_FAILED);code(()->service.load(null,21),ErrorCode.VALIDATION_FAILED);code(()->service.loadTarget(0),ErrorCode.VALIDATION_FAILED);verify(principals,never()).current();verify(repo,never()).mayManage(anyLong());verify(repo,never()).list(anyString(),any(),anyInt());verify(repo,never()).find(anyLong(),anyString());}
    @Test void currentDatabaseRevocationStopsCleanupSnapshotBeforeRead(){when(repo.mayManage(7)).thenReturn(false);code(()->service.load(null,10),ErrorCode.ACCESS_DENIED);verify(repo,never()).list(anyString(),any(),anyInt());}
    @Test void cleanupSnapshotThenCurrentGrantRevocationWithholdsPage(){when(repo.list(NS,null,11)).thenAnswer(i->{when(repo.mayManage(7)).thenReturn(false);return List.of();});code(()->service.load(null,10),ErrorCode.ACCESS_DENIED);verify(repo).list(NS,null,11);}
    @Test void missingCleanupTargetThenCurrentGrantRevocationIsDeniedNotNotFound(){when(repo.find(100,NS)).thenAnswer(i->{when(repo.mayManage(7)).thenReturn(false);return Optional.empty();});code(()->service.loadTarget(100),ErrorCode.ACCESS_DENIED);verify(repo,never()).activeJob(anyString());}
    @Test void cleanupSnapshotThenIdentityChangeWithholdsPage(){var id=new AtomicLong(7);when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));when(repo.mayManage(anyLong())).thenReturn(true);when(repo.list(NS,null,11)).thenAnswer(i->{id.set(8);return List.of();});code(()->service.load(null,10),ErrorCode.ACCESS_DENIED);}
    @Test void cleanupSnapshotThenAuthorizationDependencyFailureIsUnavailable(){when(repo.list(NS,null,11)).thenAnswer(i->{when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));return List.of();});code(()->service.load(null,10),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void absentAuthenticationDuringCleanupSnapshotRecheckStopsPage(){when(repo.list(NS,null,11)).thenAnswer(i->{when(principals.current()).thenReturn(Optional.empty());return List.of();});code(()->service.load(null,10),ErrorCode.UNAUTHORIZED);}
    @Test void invalidCleanupWorkerTargetIsRejectedBeforeAuthorization(){code(()->service.loadTargetForActor(7,0),ErrorCode.VALIDATION_FAILED);verify(repo,never()).mayManage(anyLong());verify(repo,never()).find(anyLong(),anyString());}
    @Test void missingCleanupWorkerTargetThenCurrentGrantRevocationIsDeniedNotNotFound(){when(repo.find(100,NS)).thenAnswer(i->{when(repo.mayManage(7)).thenReturn(false);return Optional.empty();});code(()->service.loadTargetForActor(7,100),ErrorCode.ACCESS_DENIED);verify(repo,never()).activeJob(anyString());}
    @Test void foundCleanupWorkerTargetThenCurrentGrantRevocationWithholdsSnapshot(){when(repo.find(100,NS)).thenAnswer(i->{when(repo.mayManage(7)).thenReturn(false);return Optional.of(status(job(1,1,1,10,3),"PUBLISHED",null));});code(()->service.loadTargetForActor(7,100),ErrorCode.ACCESS_DENIED);}
    @Test void missingCleanupWorkerTargetWhenStillAuthorizedIsNotFound(){when(repo.find(100,NS)).thenReturn(Optional.empty());code(()->service.loadTargetForActor(7,100),ErrorCode.RESOURCE_NOT_FOUND);verify(repo,never()).activeJob(anyString());}
    @Test void foundCleanupWorkerTargetWhenStillAuthorizedReturnsSnapshot(){when(repo.find(100,NS)).thenReturn(Optional.of(status(job(1,1,1,10,3),"PUBLISHED",null)));assertThat(service.loadTargetForActor(7,100).jobs()).hasSize(1);}
    @Test void cleanupWorkerTargetThenAuthorizationLookupFailureIsUnavailable(){when(repo.find(100,NS)).thenAnswer(i->{when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));return Optional.empty();});code(()->service.loadTargetForActor(7,100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void cleanupWorkerTargetActorWithoutCurrentGrantIsDeniedBeforeFind(){when(repo.mayManage(8)).thenReturn(false);code(()->service.loadTargetForActor(8,100),ErrorCode.ACCESS_DENIED);verify(repo,never()).find(anyLong(),anyString());}
    void code(Runnable operation,ErrorCode expected){assertThatThrownBy(operation::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}
}
