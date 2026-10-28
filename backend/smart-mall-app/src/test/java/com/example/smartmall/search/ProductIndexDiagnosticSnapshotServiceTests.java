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
import org.junit.jupiter.api.*;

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
    @Test void signedClaimsAreNotUsedInsteadOfFreshDatabaseAuthorization() {
        assertThat(service.load(12).indexable()).isFalse();verify(repository).mayRead(7);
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
        assertThatThrownBy(()->service.load(12)).isInstanceOf(IllegalStateException.class);
    }
    @Test void finalFreshSqlReadDetectsVersionChange() {
        var observed=service.load(12);
        when(repository.product(12)).thenReturn(Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,5,2,"OFF_SALE",false)));
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty())));
        assertThatThrownBy(()->service.confirm(observed)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    private void error(ErrorCode code) {assertThatThrownBy(()->service.load(12)).isInstanceOf(ApiException.class)
            .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
}
