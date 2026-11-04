package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.FileObjectLifecycleService;
import com.example.smartmall.file.application.ProductMediaUploadService;
import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.domain.FileObjectIdGenerator;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;

class ProductMediaUploadServiceTests {

    private static final long FILE_ID = 9_800_001L;
    private static final long ACTOR_ID = 9_800_002L;

    private final FileObjectIdGenerator idGenerator = mock(FileObjectIdGenerator.class);
    private final FileObjectLifecycleService lifecycleService = mock(FileObjectLifecycleService.class);
    private final ObjectStorage objectStorage = mock(ObjectStorage.class);
    private final FailedProductMediaRepository catalogAuthority = mock(FailedProductMediaRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private ProductMediaUploadService service;

    @BeforeEach
    void setUp() {
        when(idGenerator.nextId()).thenReturn(FILE_ID);
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR_ID, Set.of(), Set.of())));
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenReturn(true);
        service = new ProductMediaUploadService(
                idGenerator,
                lifecycleService,
                objectStorage,
                new MinioProperties(
                        true, "http://127.0.0.1:9000", "access", "secret", "media-test"),
                catalogAuthority,
                principals);
    }

    @Test
    void uploadUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductMediaUploadService.class
                .getMethod("upload", org.springframework.web.multipart.MultipartFile.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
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

    @Test
    void invalidFilenameIsRejectedBeforeAuthorization() {
        expect(() -> service.upload(png("../cover.png"), ACTOR_ID), ErrorCode.BUSINESS_RULE_VIOLATION);
        verify(catalogAuthority, never()).canManageCatalog(anyLong());
        verify(lifecycleService, never()).createUploading(
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                any(byte[].class), anyLong());
    }

    @Test
    void uploadThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenAnswer(i -> !after.get());
        doAnswer(i -> {
            after.set(true);
            return null;
        }).when(lifecycleService).createUploading(
                eq(FILE_ID), eq("media-test"), anyString(), eq("cover.png"),
                eq("image/png"), eq((long) pngBytes().length), any(byte[].class), eq(ACTOR_ID));
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.ACCESS_DENIED);
        verify(lifecycleService).fail(FILE_ID);
        verify(objectStorage, never()).put(anyString(), anyString(), any(Path.class), anyString());
    }

    @Test
    void missingPrincipalIsUnauthorizedBeforeCreate() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.UNAUTHORIZED);
        verify(lifecycleService, never()).createUploading(
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                any(byte[].class), anyLong());
        verify(catalogAuthority, never()).canManageCatalog(anyLong());
    }

    @Test
    void missingGrantIsDeniedBeforeCreate() {
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenReturn(false);
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.ACCESS_DENIED);
        verify(lifecycleService, never()).createUploading(
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                any(byte[].class), anyLong());
    }

    @Test
    void uploadActorMismatchIsDeniedBeforeCreate() {
        expect(() -> service.upload(png(), 8), ErrorCode.ACCESS_DENIED);
        verify(lifecycleService, never()).createUploading(
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                any(byte[].class), anyLong());
    }

    @Test
    void uploadAuthorizationDatabaseFailureIsSanitized() {
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.upload(png(), ACTOR_ID)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(lifecycleService, never()).createUploading(
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                any(byte[].class), anyLong());
    }

    @Test
    void identityChangeOnRecheckIsDenied() {
        doAnswer(i -> {
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            when(catalogAuthority.canManageCatalog(8)).thenReturn(true);
            return null;
        }).when(lifecycleService).createUploading(
                eq(FILE_ID), eq("media-test"), anyString(), eq("cover.png"),
                eq("image/png"), eq((long) pngBytes().length), any(byte[].class), eq(ACTOR_ID));
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.ACCESS_DENIED);
        verify(lifecycleService).fail(FILE_ID);
        verify(objectStorage, never()).put(anyString(), anyString(), any(Path.class), anyString());
    }

    private void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    private MockMultipartFile png() {
        return png("cover.png");
    }

    private MockMultipartFile png(String filename) {
        return new MockMultipartFile("file", filename, "image/png", pngBytes());
    }

    private byte[] pngBytes() {
        return new byte[] {
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
            0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52
        };
    }
}
