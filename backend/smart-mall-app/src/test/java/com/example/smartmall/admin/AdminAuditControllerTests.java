package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.api.AdminAuditController;
import com.example.smartmall.admin.application.AuditLogService;
import com.example.smartmall.admin.domain.AuditExportRequest;
import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogPage;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.lang.reflect.Method;
import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminAuditControllerTests {
    private final AuditLogService service = mock(AuditLogService.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final AdminAuditController controller = new AdminAuditController(service, principals);

    @Test
    void mapsListFiltersEntriesAndUnsignedIdentifiers() {
        var entry = new AuditLogEntry(Long.MIN_VALUE, "trace-1", Long.MIN_VALUE,
                "PLATFORM_ADMIN", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS",
                "{\"before\":1}", "{\"after\":2}", LocalDateTime.parse("2026-10-20T12:34:56"));
        when(service.list("7", "product_update", "product", "42", "SUCCESS", "trace-1",
                "2026-10-20T00:00:00", "2026-10-20T23:59:59", "cursor", "25"))
                .thenReturn(new AuditLogPage(List.of(entry), true, "next"));

        var response = controller.list("7", "product_update", "product", "42", "SUCCESS", "trace-1",
                "2026-10-20T00:00:00", "2026-10-20T23:59:59", "cursor", "25");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        var page = response.getBody().data();
        assertThat(page.hasMore()).isTrue();
        assertThat(page.nextCursor()).isEqualTo("next");
        assertThat(page.items()).containsExactly(new AdminAuditController.AuditEntryResponse(
                Long.toUnsignedString(Long.MIN_VALUE), "trace-1", Long.toUnsignedString(Long.MIN_VALUE),
                "PLATFORM_ADMIN", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS",
                "{\"before\":1}", "{\"after\":2}", LocalDateTime.parse("2026-10-20T12:34:56")));
        verify(service).list("7", "product_update", "product", "42", "SUCCESS", "trace-1",
                "2026-10-20T00:00:00", "2026-10-20T23:59:59", "cursor", "25");
    }

    @Test
    void requestExportUsesCurrentPrincipalAndReturnsAccepted() {
        var principal = new CurrentPrincipal(7L, Set.of("PLATFORM_ADMIN"), Set.of("audit:read"));
        when(principals.current()).thenReturn(Optional.of(principal));
        var result = new AuditLogService.ExportRequestResult("18446744073709551614", "PENDING");
        when(service.requestExport(7L, Set.of("PLATFORM_ADMIN"), "Quarterly security review evidence collection",
                "EXPORT AUDIT LOGS", "7", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS", "trace-1",
                "2026-10-20T00:00:00", "2026-10-20T23:59:59")).thenReturn(result);

        var response = controller.requestExport(
                new AdminAuditController.ExportRequest("Quarterly security review evidence collection",
                        "EXPORT AUDIT LOGS"),
                "7", "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS", "trace-1",
                "2026-10-20T00:00:00", "2026-10-20T23:59:59");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().data()).isEqualTo(result);
        verify(service).requestExport(7L, Set.of("PLATFORM_ADMIN"),
                "Quarterly security review evidence collection", "EXPORT AUDIT LOGS", "7",
                "PRODUCT_UPDATE", "PRODUCT", "42", "SUCCESS", "trace-1",
                "2026-10-20T00:00:00", "2026-10-20T23:59:59");
    }

    @Test
    void mapsExportRequestAndUnsignedRelatedIdentifiers() {
        var request = new AuditExportRequest(Long.MIN_VALUE, "JOB-1", "READY", 100,
                Long.MIN_VALUE, Long.MIN_VALUE, LocalDateTime.parse("2026-10-20T12:34:56"),
                LocalDateTime.parse("2026-10-20T12:35:56"));
        when(service.exportRequest("18446744073709551615")).thenReturn(request);

        var response = controller.exportRequest("18446744073709551615");

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().data()).isEqualTo(new AdminAuditController.ExportRequestResponse(
                Long.toUnsignedString(Long.MIN_VALUE), "JOB-1", "READY", 100,
                Long.toUnsignedString(Long.MIN_VALUE), Long.toUnsignedString(Long.MIN_VALUE),
                LocalDateTime.parse("2026-10-20T12:34:56"), LocalDateTime.parse("2026-10-20T12:35:56")));
        verify(service).exportRequest("18446744073709551615");
    }

    @Test
    void decisionUsesCurrentReviewerAndPassesApprovalChoice() {
        when(principals.current()).thenReturn(Optional.of(
                new CurrentPrincipal(9L, Set.of("PLATFORM_ADMIN"), Set.of("audit:export"))));
        var result = new AuditLogService.ExportDecisionResult("15", "APPROVED");
        when(service.decideExport("15", 9L, true, "Reviewed for incident investigation"))
                .thenReturn(result);

        var response = controller.decideExport("15",
                new AdminAuditController.ExportDecision(true, "Reviewed for incident investigation"));

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().data()).isEqualTo(result);
        verify(service).decideExport("15", 9L, true, "Reviewed for incident investigation");
    }

    @Test
    void downloadUsesCurrentActorAndReturnsSafeAttachmentHeaders() throws java.io.IOException {
        when(principals.current()).thenReturn(Optional.of(
                new CurrentPrincipal(9L, Set.of("PLATFORM_ADMIN"), Set.of("audit:export"))));
        var stream = new ByteArrayInputStream("csv".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        when(service.downloadExport("15", 9L))
                .thenReturn(new AuditLogService.ExportDownload(stream, "text/csv", "audit\"logs.csv", 3));

        var response = controller.downloadExport("15");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType().toString()).isEqualTo("text/csv");
        assertThat(response.getHeaders().getContentLength()).isEqualTo(3);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getHeaders().getFirst("Content-Disposition"))
                .isEqualTo("attachment; filename=\"auditlogs.csv\"");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getInputStream()).isSameAs(stream);
        verify(service).downloadExport("15", 9L);
    }

    @Test
    void protectsReadAndExportOperationsWithExpectedAuthorities() throws NoSuchMethodException {
        assertThat(preAuthorize("list", String.class, String.class, String.class, String.class,
                String.class, String.class, String.class, String.class, String.class, String.class).value())
                .isEqualTo("hasAuthority('audit:read')");
        assertThat(preAuthorize("requestExport", AdminAuditController.ExportRequest.class,
                String.class, String.class, String.class, String.class, String.class, String.class,
                String.class, String.class).value()).isEqualTo("hasAuthority('audit:read')");
        assertThat(preAuthorize("exportRequest", String.class).value())
                .isEqualTo("hasAuthority('audit:read')");
        assertThat(preAuthorize("decideExport", String.class, AdminAuditController.ExportDecision.class)
                .value()).isEqualTo("hasAuthority('audit:export')");
        assertThat(preAuthorize("downloadExport", String.class).value())
                .isEqualTo("hasAuthority('audit:export')");
    }

    private PreAuthorize preAuthorize(String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Method method = AdminAuditController.class.getDeclaredMethod(methodName, parameterTypes);
        return method.getAnnotation(PreAuthorize.class);
    }
}
