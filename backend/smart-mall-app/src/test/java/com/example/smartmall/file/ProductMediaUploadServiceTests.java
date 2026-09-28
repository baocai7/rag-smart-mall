package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.FileObjectLifecycleService;
import com.example.smartmall.file.application.ProductMediaUploadService;
import com.example.smartmall.file.domain.FileObjectIdGenerator;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ProductMediaUploadServiceTests {

    private static final long FILE_ID = 9_800_001L;
    private static final long ACTOR_ID = 9_800_002L;

    private final FileObjectIdGenerator idGenerator = mock(FileObjectIdGenerator.class);
    private final FileObjectLifecycleService lifecycleService = mock(FileObjectLifecycleService.class);
    private final ObjectStorage objectStorage = mock(ObjectStorage.class);
    private ProductMediaUploadService service;

    @BeforeEach
    void setUp() {
        when(idGenerator.nextId()).thenReturn(FILE_ID);
        service = new ProductMediaUploadService(
                idGenerator,
                lifecycleService,
                objectStorage,
                new MinioProperties(
                        true, "http://127.0.0.1:9000", "access", "secret", "media-test"));
    }

    @Test
    void storageFailureMarksMetadataFailed() {
        doThrow(new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "File storage is temporarily unavailable."))
                .when(objectStorage)
                .put(eq("media-test"), anyString(), any(Path.class), eq("image/png"));

        assertThatThrownBy(() -> service.upload(png(), ACTOR_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));

        verify(lifecycleService).createUploading(
                eq(FILE_ID), eq("media-test"), anyString(), eq("cover.png"),
                eq("image/png"), eq((long) pngBytes().length), any(byte[].class), eq(ACTOR_ID));
        verify(lifecycleService).fail(FILE_ID);
    }

    @Test
    void activationFailureDeletesUploadedObjectAndMarksMetadataFailed() {
        doThrow(new ApiException(ErrorCode.STATE_CONFLICT, "activation failed"))
                .when(lifecycleService).activate(FILE_ID);

        assertThatThrownBy(() -> service.upload(png(), ACTOR_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));

        verify(objectStorage).delete(eq("media-test"), anyString());
        verify(lifecycleService).fail(FILE_ID);
    }

    private MockMultipartFile png() {
        return new MockMultipartFile("file", "cover.png", "image/png", pngBytes());
    }

    private byte[] pngBytes() {
        return new byte[] {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
            0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52
        };
    }
}
