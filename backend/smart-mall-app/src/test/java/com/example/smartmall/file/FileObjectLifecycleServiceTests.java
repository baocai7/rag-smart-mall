package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.FileObjectLifecycleService;
import com.example.smartmall.file.domain.FileObjectWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import org.junit.jupiter.api.Test;

class FileObjectLifecycleServiceTests {
    private final FileObjectWriteRepository repository = mock(FileObjectWriteRepository.class);
    private final FileObjectLifecycleService lifecycle = new FileObjectLifecycleService(repository);

    @Test
    void deletionRequiresAnActiveMetadataTransition() {
        when(repository.markDeleted(42L)).thenReturn(true);

        lifecycle.delete(42L);

        verify(repository).markDeleted(42L);
    }

    @Test
    void deletionReportsConcurrentOrMissingStateChange() {
        when(repository.markDeleted(42L)).thenReturn(false);

        assertThatThrownBy(() -> lifecycle.delete(42L))
                .isInstanceOf(ApiException.class)
                .hasMessage("File object state changed before deletion.");
    }
}
