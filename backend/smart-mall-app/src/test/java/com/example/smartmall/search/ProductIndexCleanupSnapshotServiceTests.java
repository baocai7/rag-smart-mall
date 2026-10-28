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
import org.junit.jupiter.api.*;

class ProductIndexCleanupSnapshotServiceTests {
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final ProductSearchIndexContract configured=new ProductSearchIndexContract(NS,1,2);
    final ProductIndexCleanupSnapshotService service=new ProductIndexCleanupSnapshotService(repo,routing,indexes,principals,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    @BeforeEach void setup(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));when(repo.mayManage(7)).thenReturn(true);when(indexes.configuredContract()).thenReturn(configured);when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(2,2,null,null,1));when(repo.activeJob(NS)).thenReturn(Optional.empty());when(repo.publishedGeneration(NS,2)).thenReturn(Optional.of(status(job(2,3,100,10,3),"PUBLISHED",null)));when(repo.list(NS,null,11)).thenReturn(List.of());}
    @Test void currentPermissionIsRequiredBothBeforeAndAfterRemoteObservation(){var snapshot=service.load(null,10);assertThat(snapshot.rollbackGeneration()).isEqualTo(1);when(repo.mayManage(7)).thenReturn(false);assertThatThrownBy(()->service.confirm(snapshot)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));}
    @Test void orphanBuildingBindingFailsClosed(){when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(1,2,2,10L,1));assertThatThrownBy(()->service.load(null,10)).isInstanceOf(IllegalStateException.class);}
    @Test void changedRoutingRevisionInvalidatesPreview(){var s=service.load(null,10);when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(2,2,null,null,2));assertThatThrownBy(()->service.confirm(s)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
    @Test void authenticationAndBoundsAreCheckedBeforeCatalogReads(){when(principals.current()).thenReturn(Optional.empty());assertThatThrownBy(()->service.load(null,10)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));verify(repo,never()).list(anyString(),any(),anyInt());}
}
