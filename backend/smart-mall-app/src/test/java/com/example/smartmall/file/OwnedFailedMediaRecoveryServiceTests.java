package com.example.smartmall.file;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.application.*;
import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import java.util.*;
import org.junit.jupiter.api.Test;
class OwnedFailedMediaRecoveryServiceTests {
    final CurrentPrincipalProvider principal=mock(CurrentPrincipalProvider.class);
    final FailedProductMediaRepository repo=mock(FailedProductMediaRepository.class);
    final FailedProductMediaRecoveryService core=mock(FailedProductMediaRecoveryService.class);
    final OwnedFailedMediaRecoveryService service=new OwnedFailedMediaRecoveryService(principal,repo,core,new MinioProperties(true,"http://localhost","synthetic","synthetic","bucket"));
    void actor(){when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));}
    void error(Runnable action,ErrorCode code){assertThatThrownBy(action::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
    @Test void missingPrincipalIsUnauthorized(){when(principal.current()).thenReturn(Optional.empty());error(()->service.recover(1,true),ErrorCode.UNAUTHORIZED);verifyNoInteractions(repo,core);}
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant(){actor();when(repo.canManageCatalog(7)).thenReturn(false);error(()->service.recover(1,true),ErrorCode.ACCESS_DENIED);verifyNoInteractions(core);}
    @Test void explicitConfirmationIsRequiredBeforeLookup(){error(()->service.recover(1,false),ErrorCode.VALIDATION_FAILED);error(()->service.recover(0,true),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(principal,repo,core);}
    @Test void anotherCreatorIsHidden(){actor();when(repo.canManageCatalog(7)).thenReturn(true);when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.empty());error(()->service.recover(1,true),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(core);}
    @Test void scopeAlwaysComesFromPrincipalAndStoredKey(){actor();when(repo.canManageCatalog(7)).thenReturn(true);when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));when(core.recover(1,7,"server-key")).thenReturn(FailedProductMediaRecoveryService.Result.DELETED);assertThat(service.recover(1,true)).isEqualTo(FailedProductMediaRecoveryService.Result.DELETED);verify(core).recover(1,7,"server-key");}
    @Test void coreFailureNeverBecomesSuccess(){actor();when(repo.canManageCatalog(7)).thenReturn(true);when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));when(core.recover(1,7,"server-key")).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"unavailable"));error(()->service.recover(1,true),ErrorCode.DEPENDENCY_UNAVAILABLE);}
}
