package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.AuditLogService;
import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogQuery;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.file.application.FileObjectStorageService;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuditLogServiceTests {
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final FileObjectStorageService files = mock(FileObjectStorageService.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final AuditLogService service = new AuditLogService(repository, new ObjectMapper(),
            new TraceIdGenerator(), files, principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayRead(7)).thenReturn(true);
    }

    @Test
    void returnsOpaqueCursorOnlyWhenAnotherPageExists(){
        LocalDateTime now=LocalDateTime.of(2026,10,20,1,2,3,123_000_000);
        when(repository.find(any())).thenReturn(List.of(entry(3,now),entry(2,now.minusSeconds(1)),entry(1,now.minusSeconds(2))));
        var page=service.list(null,null,null,null,null,null,null,null,null,"2");
        assertThat(page.items()).hasSize(2);
        assertThat(page.hasMore()).isTrue();
        assertThat(page.nextCursor()).isNotBlank();
        verify(repository).find(org.mockito.ArgumentMatchers.argThat(q -> q.limit()==3));
    }

    @Test
    void rejectsMalformedCursorAndInvalidRangeBeforeQuery(){
        assertThatThrownBy(()->service.list(null,null,null,null,null,null,null,null,"bad","10"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.list(null,null,null,null,null,null,"2026-10-21T00:00:00","2026-10-20T00:00:00",null,null))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void recordsReasonAndExplicitConfirmationAsAnExportJob(){
        doNothing().when(repository).appendExportRequest(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.eq(7L),org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
        var request=service.requestExport(7,Set.of("PLATFORM_ADMIN"),"Quarterly security review evidence collection",
                "EXPORT AUDIT LOGS",null,null,null,null,null,null,null,null);
        assertThat(Long.parseUnsignedLong(request.requestId())).isPositive();
        assertThat(request.status()).isEqualTo("PENDING");
        verify(repository).appendExportRequest(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.eq(7L),org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"),
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.contains("Quarterly security"),
                org.mockito.ArgumentMatchers.matches("[a-f0-9]{64}"));
    }

    @Test
    void rejectsShortExportReason(){
        assertThatThrownBy(()->service.requestExport(7,Set.of(),"too short","EXPORT AUDIT LOGS",null,null,null,null,null,null,null,null))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void requiresExactHighRiskConfirmation(){
        assertThatThrownBy(()->service.requestExport(7,Set.of(),
                "Quarterly security review evidence collection","EXPORT",null,null,null,null,null,null,null,null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.requestExport(7,Set.of(),
                "Quarterly security review evidence collection"," EXPORT AUDIT LOGS ",null,null,null,null,null,null,null,null))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).find(any());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeQuery() {
        when(repository.mayRead(7)).thenReturn(false);
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).find(any());
    }

    @Test
    void listReadThenCurrentGrantRevocationWithholdsPage() {
        var after = new AtomicBoolean();
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        when(repository.find(any())).thenAnswer(i -> {
            after.set(true);
            return List.of(entry(3, LocalDateTime.of(2026, 10, 20, 1, 2, 3)));
        });
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenIdentityChangeWithholdsPage() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayRead(anyLong())).thenReturn(true);
        when(repository.find(any())).thenAnswer(i -> {
            id.set(8);
            return List.of();
        });
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        assertCode(() -> service.list(null, null, null, null, null, null, null, null, null, null),
                ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).find(any());
    }

    @Test
    void rejectsMalformedExportRequestIdBeforeQuery() {
        assertValidation(() -> service.exportRequest(null));
        assertValidation(() -> service.exportRequest(" "));
        assertValidation(() -> service.exportRequest("0"));
        assertValidation(() -> service.exportRequest("bad"));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsBeforeExportRequestQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.exportRequest("996200"), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeExportRequestQuery() {
        when(repository.mayRead(7)).thenReturn(false);
        assertCode(() -> service.exportRequest("996200"), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
    }

    @Test
    void exportRequestReadThenCurrentGrantRevocationWithholdsDetail() {
        var after = new AtomicBoolean();
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        when(repository.findExportRequest(996200L)).thenAnswer(i -> {
            after.set(true);
            return export(996200L);
        });
        assertCode(() -> service.exportRequest("996200"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingExportRequestReadThenRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        when(repository.findExportRequest(996299L)).thenAnswer(i -> {
            after.set(true);
            return null;
        });
        assertCode(() -> service.exportRequest("996299"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void exportRequestReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        when(repository.findExportRequest(996200L)).thenReturn(export(996200L));
        assertCode(() -> service.exportRequest("996200"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findExportRequest(996200L);
    }

    @Test
    void absentAuthenticationStopsBeforeExportAppend() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> request(), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).appendExportRequest(anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeExportAppend() {
        when(repository.mayRead(7)).thenReturn(false);
        assertCode(() -> request(), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).appendExportRequest(anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void exportAppendThenCurrentGrantRevocationWithholdsRequest() {
        var after = new AtomicBoolean();
        when(repository.mayRead(7)).thenAnswer(i -> !after.get());
        org.mockito.Mockito.doAnswer(i -> {
            after.set(true);
            return null;
        }).when(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
        assertCode(() -> request(), ErrorCode.ACCESS_DENIED);
        verify(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void exportAppendThenIdentityChangeWithholdsRequest() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayRead(anyLong())).thenReturn(true);
        org.mockito.Mockito.doAnswer(i -> {
            id.set(8);
            return null;
        }).when(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
        assertCode(() -> request(), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void exportAppendThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        assertCode(() -> request(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).appendExportRequest(anyLong(), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void rejectsMalformedDecisionIdAndShortReasonBeforeQuery() {
        assertValidation(() -> service.decideExport(null, 8, true, "Reviewed for incident investigation"));
        assertValidation(() -> service.decideExport("bad", 8, true, "Reviewed for incident investigation"));
        assertValidation(() -> service.decideExport("996200", 8, true, "no"));
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void absentAuthenticationStopsBeforeDecision() {
        reviewer();
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> decide(), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeDecision() {
        reviewer();
        when(repository.mayExport(8)).thenReturn(false);
        assertCode(() -> decide(), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findExportRequest(anyLong());
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void decideWriteThenCurrentGrantRevocationWithholdsResult() {
        reviewer();
        var after = new AtomicBoolean();
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        when(repository.findExportRequest(996200L)).thenReturn(export(996200L));
        when(repository.decideExport(org.mockito.ArgumentMatchers.eq(996200L), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return true;
                });
        assertCode(() -> decide(), ErrorCode.ACCESS_DENIED);
        verify(repository).decideExport(org.mockito.ArgumentMatchers.eq(996200L), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void missingDecisionThenRevocationIsDeniedNotNotFound() {
        reviewer();
        var after = new AtomicBoolean();
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        when(repository.findExportRequest(996299L)).thenAnswer(i -> {
            after.set(true);
            return null;
        });
        assertCode(() -> service.decideExport("996299", 8, true, "Reviewed for incident investigation"),
                ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).decideExport(anyLong(), anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void decideWriteThenAuthorizationDependencyFailureIsUnavailable() {
        reviewer();
        when(repository.mayExport(8)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        when(repository.findExportRequest(996200L)).thenReturn(export(996200L));
        when(repository.decideExport(anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        assertCode(() -> decide(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).decideExport(anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsMalformedDownloadIdBeforeQuery() {
        assertValidation(() -> service.downloadExport(null, 8));
        assertValidation(() -> service.downloadExport("bad", 8));
        verify(repository, org.mockito.Mockito.never()).findExportDownload(anyLong());
        verifyNoInteractions(files);
    }

    @Test
    void absentAuthenticationStopsBeforeDownload() {
        reviewer();
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> download(), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).findExportDownload(anyLong());
        verifyNoInteractions(files);
    }

    @Test
    void currentDatabaseRevocationStopsBeforeDownload() {
        reviewer();
        when(repository.mayExport(8)).thenReturn(false);
        assertCode(() -> download(), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findExportDownload(anyLong());
        verifyNoInteractions(files);
    }

    @Test
    void downloadMarkThenCurrentGrantRevocationWithholdsFile() {
        reviewer();
        var after = new AtomicBoolean();
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        when(repository.findExportDownload(996210L)).thenReturn(artifact());
        when(files.get("audit-export/996210.csv")).thenReturn(new ByteArrayInputStream(new byte[] { 1 }));
        when(repository.markDownloaded(org.mockito.ArgumentMatchers.eq(996210L),
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return true;
                });
        assertCode(() -> download(), ErrorCode.ACCESS_DENIED);
        verify(repository).markDownloaded(org.mockito.ArgumentMatchers.eq(996210L),
                org.mockito.ArgumentMatchers.eq(8L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void missingDownloadThenRevocationIsDeniedNotConflict() {
        reviewer();
        var after = new AtomicBoolean();
        when(repository.mayExport(8)).thenAnswer(i -> !after.get());
        when(repository.findExportDownload(996299L)).thenAnswer(i -> {
            after.set(true);
            return null;
        });
        assertCode(() -> service.downloadExport("996299", 8), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).markDownloaded(anyLong(), anyLong(),
                org.mockito.ArgumentMatchers.any());
        verifyNoInteractions(files);
    }

    @Test
    void downloadMarkThenAuthorizationDependencyFailureIsUnavailable() {
        reviewer();
        when(repository.mayExport(8)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        when(repository.findExportDownload(996210L)).thenReturn(artifact());
        when(files.get("audit-export/996210.csv")).thenReturn(new ByteArrayInputStream(new byte[] { 1 }));
        when(repository.markDownloaded(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        assertCode(() -> download(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).markDownloaded(anyLong(), anyLong(), org.mockito.ArgumentMatchers.any());
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    private void assertValidation(Runnable action) {
        assertCode(action, ErrorCode.VALIDATION_FAILED);
    }

    private AuditLogService.ExportRequestResult request() {
        return service.requestExport(7, Set.of("PLATFORM_ADMIN"),
                "Quarterly security review evidence collection", "EXPORT AUDIT LOGS",
                null, null, null, null, null, null, null, null);
    }

    private void reviewer() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
        when(repository.mayExport(8)).thenReturn(true);
    }

    private AuditLogService.ExportDecisionResult decide() {
        return service.decideExport("996200", 8, true, "Reviewed for incident investigation");
    }

    private AuditLogService.ExportDownload download() {
        return service.downloadExport("996210", 8);
    }

    private AuditLogRepository.AuditExportDownload artifact() {
        return new AuditLogRepository.AuditExportDownload(996210L, "audit-export/996210.csv",
                "text/csv", "export.csv", 12);
    }

    private AuditLogEntry entry(long id,LocalDateTime at){return new AuditLogEntry(id,"01ARZ3NDEKTSV4RRFFQ69G5FAV",7L,"PLATFORM_ADMIN","TEST_ACTION","TEST","1","SUCCESS",null,null,at);}

    private com.example.smartmall.admin.domain.AuditExportRequest export(long id) {
        return new com.example.smartmall.admin.domain.AuditExportRequest(id, "AUD-EXP-" + id, "PENDING", 0,
                7L, null, LocalDateTime.of(2026, 10, 20, 12, 0), null);
    }
}
