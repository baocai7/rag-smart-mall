package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.application.FailedProductMediaRecoveryService;
import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FailedProductMediaRecoveryServiceTests {
    static final Instant NOW=Instant.parse("2026-10-26T05:00:00Z");
    static final String KEY="product-media/2026/10/12345678-1234-1234-1234-123456789abc.png";
    final FailedProductMediaRepository repo=mock(FailedProductMediaRepository.class);
    final ObjectStorage storage=mock(ObjectStorage.class);
    final MinioProperties props=new MinioProperties(true,"http://127.0.0.1:9000","synthetic","synthetic","bucket");
    final FailedProductMediaRecoveryService service=new FailedProductMediaRecoveryService(repo,storage,props,Clock.fixed(NOW,ZoneOffset.UTC));
    FailedProductMediaRepository.Candidate candidate(String state,Instant created,boolean deleted){return new FailedProductMediaRepository.Candidate(1,2,"bucket",KEY,state,created,deleted);}
    void stub(FailedProductMediaRepository.Candidate file){when(repo.lock(1,2,"bucket")).thenReturn(Optional.of(file));}
    void conflict(){assertThatThrownBy(()->service.recover(1,2,KEY)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}

    @Test void refusesInvalidIdentityAndUnsafeKeysBeforeRepositoryOrStorage(){
        for(String key:new String[]{"../outside","product-media/2026/13/12345678-1234-1234-1234-123456789abc.png",KEY+"?signature=x",KEY.replace(".png","xpng")})assertThatThrownBy(()->service.recover(1,2,key)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.recover(0,2,KEY)).isInstanceOf(ApiException.class);assertThatThrownBy(()->service.recover(1,0,KEY)).isInstanceOf(ApiException.class);verifyNoInteractions(repo,storage);
    }
    @Test void scopeMissNeverTouchesStorage(){when(repo.lock(1,2,"bucket")).thenReturn(Optional.empty());assertThatThrownBy(()->service.recover(1,2,KEY)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));verifyNoInteractions(storage);}
    @Test void activeUploadingRecentAndInconsistentDeletedRecordsAreProtected(){
        for(var file:new FailedProductMediaRepository.Candidate[]{candidate("ACTIVE",NOW.minusSeconds(600),false),candidate("UPLOADING",NOW.minusSeconds(600),false),candidate("FAILED",NOW.minusSeconds(299),false),candidate("FAILED",NOW.minusSeconds(600),true),candidate("DELETED",NOW.minusSeconds(600),false)}){stub(file);conflict();}verifyNoInteractions(storage);
    }
    @Test void exactObjectKeyIsRequired(){stub(candidate("FAILED",NOW.minusSeconds(600),false));assertThatThrownBy(()->service.recover(1,2,KEY.replace(".png",".pdf"))).isInstanceOf(ApiException.class);verifyNoInteractions(storage);}
    @Test void referencesPreventIrreversibleDeletion(){stub(candidate("FAILED",NOW.minusSeconds(600),false));when(repo.hasReferences(1,KEY)).thenReturn(true);conflict();verifyNoInteractions(storage);}
    @Test void failedStorageLeavesMetadataRetryable(){var file=candidate("FAILED",NOW.minusSeconds(600),false);stub(file);doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"unavailable")).when(storage).delete("bucket",KEY);assertThatThrownBy(()->service.recover(1,2,KEY)).isInstanceOf(ApiException.class);verify(repo,never()).markDeleted(any());}
    @Test void successfulDeletePrecedesMetadataAndExactQuietBoundaryIsEligible(){var file=candidate("FAILED",NOW.minusSeconds(300),false);stub(file);when(repo.markDeleted(file)).thenReturn(true);assertThat(service.recover(1,2,KEY)).isEqualTo(FailedProductMediaRecoveryService.Result.DELETED);var order=inOrder(storage,repo);order.verify(storage).delete("bucket",KEY);order.verify(repo).markDeleted(file);}
    @Test void metadataConflictCanRetryIdempotentStorageDelete(){var file=candidate("FAILED",NOW.minusSeconds(600),false);stub(file);when(repo.markDeleted(file)).thenReturn(false,true);conflict();assertThat(service.recover(1,2,KEY)).isEqualTo(FailedProductMediaRecoveryService.Result.DELETED);verify(storage,times(2)).delete("bucket",KEY);}
    @Test void matchingDeletedMetadataDoesNotIssueAnotherDelete(){stub(candidate("DELETED",NOW.minusSeconds(600),true));assertThat(service.recover(1,2,KEY)).isEqualTo(FailedProductMediaRecoveryService.Result.ALREADY_MARKED_DELETED);verifyNoInteractions(storage);}
}
