package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.file.application.KnowledgeUploadFileService;
import com.example.smartmall.file.domain.*;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.*;

class KnowledgeUploadFileServiceTests {
    final FileObjectWriteRepository writes=mock(FileObjectWriteRepository.class);
    final KnowledgeUploadFileRepository repository=mock(KnowledgeUploadFileRepository.class);
    final KnowledgeUploadFileService service=new KnowledgeUploadFileService(writes,repository);
    final KnowledgeUploadFileService.FileRef file=new KnowledgeUploadFileService.FileRef(1,2,"synthetic","knowledge/3/2026/10/unit.pdf","unit.pdf","application/pdf",8,new byte[32]);
    @Test void activationRequiresMatchingUnreferencedUploadingFile(){when(repository.find(1,true)).thenReturn(state("UPLOADING",2));when(repository.markActive(1)).thenReturn(true);service.activate(file);verify(repository).markActive(1);}
    @Test void activeOrForeignFilesCannotBeFailedOrDeleted(){when(repository.find(1,true)).thenReturn(state("ACTIVE",2));assertThat(service.failUnregistered(file)).isFalse();when(repository.find(1,true)).thenReturn(state("UPLOADING",3));assertThat(service.failUnregistered(file)).isFalse();verify(repository,never()).markFailed(1);}
    @Test void anyReferencePreventsFailureTransition(){when(repository.find(1,true)).thenReturn(state("UPLOADING",2));when(repository.hasReferences(1,file.key())).thenReturn(true);assertThat(service.failUnregistered(file)).isFalse();assertThatThrownBy(() -> service.activate(file)).isInstanceOf(ApiException.class);verify(repository,never()).markFailed(1);}
    @Test void unregisteredFailureIsRepeatableWithoutChangingOtherStates(){when(repository.find(1,true)).thenReturn(state("UPLOADING",2),state("FAILED",2));when(repository.markFailed(1)).thenReturn(true);assertThat(service.failUnregistered(file)).isTrue();assertThat(service.failUnregistered(file)).isTrue();verify(repository,times(1)).markFailed(1);}
    @Test void contentOrKeyMismatchPreventsActivation(){var wrong=new KnowledgeUploadFileService.FileRef(1,2,"synthetic","knowledge/other.pdf","unit.pdf","application/pdf",8,new byte[32]);when(repository.find(1,true)).thenReturn(state("UPLOADING",2));assertThatThrownBy(() -> service.activate(wrong)).isInstanceOf(ApiException.class);verify(repository,never()).markActive(1);}
    KnowledgeUploadFileRepository.State state(String status,long actor){return new KnowledgeUploadFileRepository.State(1,actor,file.bucket(),file.key(),file.originalName(),file.contentType(),file.sizeBytes(),file.sha256(),status,"KNOWLEDGE",false);}
}
