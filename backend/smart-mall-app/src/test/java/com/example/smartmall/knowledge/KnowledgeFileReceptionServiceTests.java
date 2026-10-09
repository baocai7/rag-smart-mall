package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.FileObjectStorageService;
import com.example.smartmall.knowledge.application.KnowledgeFileReceptionResult;
import com.example.smartmall.knowledge.application.KnowledgeFileReceptionService;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobWriteRepository;
import com.example.smartmall.knowledge.domain.KnowledgeVersionWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class KnowledgeFileReceptionServiceTests {

    private static final long SOURCE_ID = 9_810_001L;
    private static final long FILE_ID = 9_810_002L;
    private static final long ACTOR_ID = 9_810_003L;
    private final FileObjectStorageService fileStorage = mock(FileObjectStorageService.class);
    private final KnowledgeVersionWriteRepository versions = mock(KnowledgeVersionWriteRepository.class);
    private final KnowledgeIndexJobWriteRepository jobs = mock(KnowledgeIndexJobWriteRepository.class);
    private KnowledgeFileReceptionService service;

    @BeforeEach
    void setUp() {
        when(fileStorage.nextId()).thenReturn(FILE_ID);
        when(versions.sourceAvailable(SOURCE_ID)).thenReturn(true);
        when(versions.contentHashExists(eq(SOURCE_ID), any(byte[].class))).thenReturn(false);
        when(versions.nextVersionNo(SOURCE_ID)).thenReturn(3);
        service = new KnowledgeFileReceptionService(
                fileStorage,
                versions, jobs);
    }

    @Test
    void acceptsPdfAndCreatesVersionAndPendingJob() {
        KnowledgeFileReceptionResult result = service.receive(SOURCE_ID, pdf(), ACTOR_ID);

        assertThat(result.sourceId()).isEqualTo(SOURCE_ID);
        assertThat(result.versionNo()).isEqualTo(3);
        assertThat(result.fileId()).isEqualTo(FILE_ID);
        assertThat(result.status()).isEqualTo("PENDING");
        verify(fileStorage).createUploading(
                eq(FILE_ID), anyString(), eq("guide.pdf"), eq("application/pdf"),
                eq((long) pdfBytes().length), any(byte[].class), eq("KNOWLEDGE"), eq(ACTOR_ID));
        verify(fileStorage).activate(FILE_ID);
        verify(versions).insert(eq(result.versionId()), eq(SOURCE_ID), eq(3), eq(FILE_ID), any(byte[].class));
        verify(jobs).insert(eq(result.jobId()), eq(result.jobNo()), any(byte[].class),
                eq(result.versionId()), eq(ACTOR_ID));
    }

    @Test
    void storageFailureMarksFileFailedAndDoesNotCreateVersion() {
        doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "storage unavailable"))
                .when(fileStorage).put(anyString(), any(Path.class), eq("application/pdf"));

        assertThatThrownBy(() -> service.receive(SOURCE_ID, pdf(), ACTOR_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(fileStorage).fail(FILE_ID);
        verify(versions).sourceAvailable(SOURCE_ID);
        verifyNoInteractions(jobs);
    }

    @Test
    void rejectsUnsupportedExtensionBeforeWritingMetadata() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "guide.exe", "application/octet-stream", new byte[] {1, 2, 3});

        assertThatThrownBy(() -> service.receive(SOURCE_ID, file, ACTOR_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION));
        verify(versions).sourceAvailable(SOURCE_ID);
        verifyNoInteractions(fileStorage, jobs);
    }

    @Test
    void rejectsDeletedOrMissingSourceBeforeReadingFile() {
        when(versions.sourceAvailable(SOURCE_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.receive(SOURCE_ID, pdf(), ACTOR_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        verifyNoInteractions(fileStorage, jobs);
    }

    @Test
    void rejectsDuplicateContentBeforeCreatingFileMetadata() {
        when(versions.contentHashExists(eq(SOURCE_ID), any(byte[].class))).thenReturn(true);

        assertThatThrownBy(() -> service.receive(SOURCE_ID, pdf(), ACTOR_ID))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        verifyNoInteractions(fileStorage, jobs);
    }

    private MockMultipartFile pdf() {
        return new MockMultipartFile("file", "guide.pdf", "application/pdf", pdfBytes());
    }

    private byte[] pdfBytes() {
        return "%PDF-1.7\nknowledge test".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    }
}
