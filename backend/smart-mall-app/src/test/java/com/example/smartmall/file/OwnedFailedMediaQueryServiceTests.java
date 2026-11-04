package com.example.smartmall.file;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.application.OwnedFailedMediaQueryService;
import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.error.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
class OwnedFailedMediaQueryServiceTests {
    final CurrentPrincipalProvider principal=mock(CurrentPrincipalProvider.class);
    final FailedProductMediaRepository repo=mock(FailedProductMediaRepository.class);
    final MinioProperties props=new MinioProperties(false,null,null,null,"bucket");
    final OwnedFailedMediaQueryService service=new OwnedFailedMediaQueryService(principal,repo,props);
    void actor(){when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));when(repo.canManageCatalog(7)).thenReturn(true);}
    void error(Runnable action,ErrorCode code){assertThatThrownBy(action::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
    @Test void authenticationIsRequired(){when(principal.current()).thenReturn(Optional.empty());error(()->service.list(1,10),ErrorCode.UNAUTHORIZED);verifyNoInteractions(repo);}
    @Test void currentDatabaseGrantOverridesCachedClaim(){actor();when(repo.canManageCatalog(7)).thenReturn(false);error(()->service.list(1,10),ErrorCode.ACCESS_DENIED);verify(repo,never()).countOwnedFailed(anyLong(),anyString());}
    @Test void invalidBoundsDoNotTouchIdentityOrDatabase(){for(int[] q:new int[][]{{0,10},{201,10},{1,0},{1,51}})error(()->service.list(q[0],q[1]),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(principal,repo);}
    @Test void projectionIsMetadataOnlyAndUnknownMimeDoesNotLeak(){actor();when(repo.countOwnedFailed(7,"bucket")).thenReturn(2L);when(repo.findOwnedFailed(7,"bucket",1,10)).thenReturn(List.of(new FailedProductMediaRepository.FailedSummary(1,Instant.EPOCH,69,"image/png"),new FailedProductMediaRepository.FailedSummary(2,Instant.EPOCH,10,"synthetic-sensitive-mime")));var page=service.list(1,10);assertThat(page.total()).isEqualTo(2);assertThat(page.items().get(0).fileId()).isEqualTo("1");assertThat(page.items().get(0).status()).isEqualTo("FAILED");assertThat(page.items().get(1).contentType()).isEqualTo("application/octet-stream");assertThatThrownBy(()->page.items().clear()).isInstanceOf(UnsupportedOperationException.class);}
    @Test void maximumBoundedPageIsAllowedWithoutStorage(){actor();when(repo.findOwnedFailed(7,"bucket",200,50)).thenReturn(List.of());assertThat(service.list(200,50).items()).isEmpty();verify(repo).findOwnedFailed(7,"bucket",200,50);}
    @Test void countFailureCannotBecomeZero(){actor();when(repo.countOwnedFailed(7,"bucket")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("synthetic"));assertThatThrownBy(()->service.list(1,10)).isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);}
    @Test void pageFailureCannotBecomeEmptySuccess(){actor();when(repo.countOwnedFailed(7,"bucket")).thenReturn(10L);when(repo.findOwnedFailed(7,"bucket",1,10)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("synthetic"));assertThatThrownBy(()->service.list(1,10)).isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);}
    @Test void missingBucketScopeIsUnavailable(){actor();var missing=new OwnedFailedMediaQueryService(principal,repo,new MinioProperties(false,null,null,null,null));error(()->missing.list(1,10),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repo,never()).countOwnedFailed(anyLong(),any());}
    @Test void listReadThenCurrentGrantRevocationWithholdsPage(){
        actor();var after=new AtomicBoolean();
        when(repo.canManageCatalog(7)).thenAnswer(i->!after.get());
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(1L);
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenAnswer(i->{after.set(true);return List.of(new FailedProductMediaRepository.FailedSummary(1,Instant.EPOCH,8,"image/png"));});
        error(()->service.list(1,10),ErrorCode.ACCESS_DENIED);
    }
    @Test void listReadThenIdentityChangeWithholdsPage(){
        var id=new AtomicLong(7);
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));
        when(repo.canManageCatalog(anyLong())).thenReturn(true);
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(0L);
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenAnswer(i->{id.set(8);return List.of();});
        error(()->service.list(1,10),ErrorCode.ACCESS_DENIED);
    }
    @Test void listReadThenAuthorizationDependencyFailureIsNotEmptySuccess(){
        actor();
        when(repo.canManageCatalog(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("private SQL detail"));
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(0L);
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenReturn(List.of());
        assertThatThrownBy(()->service.list(1,10)).isInstanceOf(DataAccessResourceFailureException.class).hasMessageNotContaining("Catalog permission");
    }
}
