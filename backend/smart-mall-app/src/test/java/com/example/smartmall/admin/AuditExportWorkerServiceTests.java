package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.inOrder;

import com.example.smartmall.admin.application.AuditExportWorkerService;
import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.file.application.FileObjectStorageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class AuditExportWorkerServiceTests {

    @Test
    void failedArtifactIsRetriedWithoutDeletingMetadataWhenStorageFails() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        FileObjectStorageService storage = mock(FileObjectStorageService.class);
        when(storage.bucket()).thenReturn("audit-bucket");
        when(repository.findFailedExportArtifacts("audit-bucket", 50)).thenReturn(List.of(
                new AuditLogRepository.FailedExportArtifact(77L, 100L, "audit-export/77.csv")));
        org.mockito.Mockito.doThrow(new IllegalStateException("synthetic storage unavailable")).doNothing()
                .when(storage).delete("audit-export/77.csv");
        AuditExportWorkerService worker = new AuditExportWorkerService(repository, storage, new ObjectMapper());
        worker.cleanupFailedArtifacts();
        verify(repository, org.mockito.Mockito.never()).markFailedExportArtifactDeleted(77L, 100L, "audit-bucket");
        worker.cleanupFailedArtifacts();
        InOrder order = inOrder(storage, repository);
        order.verify(repository).failStaleExports(900, 50);
        order.verify(storage).delete("audit-export/77.csv");
        order.verify(repository).failStaleExports(900, 50);
        order.verify(storage).delete("audit-export/77.csv");
        order.verify(repository).markFailedExportArtifactDeleted(77L, 100L, "audit-bucket");
    }

    @Test
    void executionDeadlineMustBePositive() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new AuditExportWorkerService(
                mock(AuditLogRepository.class), mock(FileObjectStorageService.class), new ObjectMapper(), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writesFormulaSafeCsvAndRemovesArtifactWhenCompletionLosesRace() throws Exception {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        FileObjectStorageService storage = mock(FileObjectStorageService.class);
        AuditLogRepository.AuditExportJob job = new AuditLogRepository.AuditExportJob(
                77L, "{\"filters\":{}}", 9L);
        when(repository.claimApprovedExport(any())).thenReturn(job);
        when(repository.findForExport(any())).thenReturn(List.of(new AuditLogEntry(1L,
                "01ARZ3NDEKTSV4RRFFQ69G5FAV", 9L, "PLATFORM_ADMIN", "=HYPERLINK(\"x\")",
                " AUDIT", "+cmd", "@SUM(1)", "-1+2", null,
                LocalDateTime.of(2026, 10, 20, 0, 0))));
        when(storage.nextId()).thenReturn(100L);
        AtomicReference<String> generated = new AtomicReference<>();
        doAnswer(invocation -> {
            generated.set(Files.readString(invocation.getArgument(1, Path.class)));
            return null;
        }).when(storage).put(eq("audit-export/77.csv"), any(Path.class), eq("text/csv; charset=utf-8"));
        when(repository.completeExport(eq(77L), eq(100L), any())).thenReturn(false);
        AuditExportWorkerService worker = new AuditExportWorkerService(repository, storage, new ObjectMapper());

        worker.poll();

        verify(storage).put(eq("audit-export/77.csv"), any(Path.class), eq("text/csv; charset=utf-8"));
        String csv = generated.get();
        assertThat(csv).contains("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(csv).contains("\"'+cmd\"").contains("\"'@SUM(1)\"").contains("\"'-1+2\"");
        verify(storage).delete("audit-export/77.csv");
        verify(storage).deleteMetadata(100L);
        verify(storage).fail(100L);
        verify(repository).failExport(77L, "EXPORT_COMPLETION_CONFLICT");
    }

    @Test
    void expiredExportMetadataMustBeDeletedBeforeJobIsMarkedExpired() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        FileObjectStorageService storage = mock(FileObjectStorageService.class);
        when(repository.findExpiredExports(50)).thenReturn(List.of(
                new AuditLogRepository.ExpiredAuditExport(77L, 100L, "bucket", "audit-export/77.csv")));
        when(repository.markExpired(77L)).thenReturn(true);

        new AuditExportWorkerService(repository, storage, new ObjectMapper()).cleanupExpired();

        InOrder order = inOrder(storage, repository);
        order.verify(storage).delete("audit-export/77.csv");
        order.verify(storage).deleteMetadata(100L);
        order.verify(repository).markExpired(77L);
    }
}
