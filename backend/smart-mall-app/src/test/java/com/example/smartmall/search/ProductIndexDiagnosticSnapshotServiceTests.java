package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.error.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessResourceFailureException;

class ProductIndexDiagnosticSnapshotServiceTests {
    final ProductIndexDiagnosticRepository repository=mock(ProductIndexDiagnosticRepository.class);
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final ProductIndexDiagnosticSnapshotService service=new ProductIndexDiagnosticSnapshotService(repository,catalog,routing,indexes,principals);
    final ProductSearchIndexContract configured=new ProductSearchIndexContract("diagnostic-tests",1,2);
    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        when(repository.mayRead(7)).thenReturn(true);
        when(repository.product(12)).thenReturn(Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,4,2,"OFF_SALE",false)));
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,4,Optional.empty())));
        when(indexes.configuredContract()).thenReturn(configured);
        when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(3,2,null,null,8));
    }
    @Test void loadUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = ProductIndexDiagnosticSnapshotService.class.getMethod("load", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    @Test void signedClaimsAreNotUsedInsteadOfFreshDatabaseAuthorization() {
        assertThat(service.load(12).indexable()).isFalse();verify(repository,times(2)).mayRead(7);
    }
    @Test void missingAuthenticationStopsBeforeSql() {
        when(principals.current()).thenReturn(Optional.empty());error(ErrorCode.UNAUTHORIZED);verifyNoInteractions(repository);
    }
    @Test void currentRoleOrPermissionRevocationStopsBeforeCatalog() {
        when(repository.mayRead(7)).thenReturn(false);error(ErrorCode.ACCESS_DENIED);verifyNoInteractions(catalog,routing);
    }
    @Test void missingProductIsNotIndexDocumentAbsence() {
        when(repository.product(12)).thenReturn(Optional.empty());error(ErrorCode.RESOURCE_NOT_FOUND);
    }
    @Test void inconsistentCatalogVersionCannotBeCompared() {
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty())));
        error(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void invalidDiagnosticIdentityIsRejectedBeforeAuthorization() {
        error(0,ErrorCode.VALIDATION_FAILED);verify(principals,never()).current();verify(repository,never()).mayRead(anyLong());
    }
    @Test void currentDatabaseRevocationStopsDiagnosticBeforeProductRead() {
        when(repository.mayRead(7)).thenReturn(false);error(ErrorCode.ACCESS_DENIED);verify(repository,never()).product(anyLong());
    }
    @Test void diagnosticThenCurrentGrantRevocationWithholdsSnapshot() {
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{when(repository.mayRead(7)).thenReturn(false);return null;});
        error(ErrorCode.ACCESS_DENIED);
    }
    @Test void missingDiagnosticThenCurrentGrantRevocationIsDeniedNotNotFound() {
        when(repository.product(12)).thenAnswer(i->{when(repository.mayRead(7)).thenReturn(false);return Optional.empty();});
        error(ErrorCode.ACCESS_DENIED);
    }
    @Test void diagnosticThenIdentityChangeWithholdsSnapshot() {
        var id=new AtomicLong(7);
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of(),Set.of())));
        when(repository.mayRead(anyLong())).thenReturn(true);
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{id.set(8);return null;});
        error(ErrorCode.ACCESS_DENIED);
    }
    @Test void diagnosticThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{when(repository.mayRead(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));return null;});
        error(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void absentAuthenticationDuringDiagnosticRecheckStopsSnapshot() {
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{when(principals.current()).thenReturn(Optional.empty());return null;});
        error(ErrorCode.UNAUTHORIZED);
    }
    @Test void finalFreshSqlReadDetectsVersionChange() {
        var observed=service.load(12);
        when(repository.product(12)).thenReturn(Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,5,2,"OFF_SALE",false)));
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty())));
        assertThatThrownBy(()->service.confirm(observed)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    private void error(ErrorCode code) {error(12,code);}
    private void error(long productId,ErrorCode code) {assertThatThrownBy(()->service.load(productId)).isInstanceOf(ApiException.class)
            .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
}
