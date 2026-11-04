package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.AlertEventService;
import com.example.smartmall.admin.domain.AlertEvent;
import com.example.smartmall.admin.domain.AlertEventRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AlertEventServiceTests {
    private final AlertEventRepository repository = mock(AlertEventRepository.class);
    private final AlertEventService service = new AlertEventService(repository, new TraceIdGenerator(),
            () -> Optional.of(new CurrentPrincipal(7L, Set.of("PLATFORM_ADMIN"), Set.of("alert:manage"))));

    AlertEventServiceTests() {
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");
    }

    @Test
    void normalizesAndBoundsAlertListFilters() {
        when(repository.find("OPEN", "CRITICAL", "REDIS", 20)).thenReturn(List.of());
        assertThat(service.list(" open ", "critical", "redis", "20")).isEmpty();
        verify(repository).find("OPEN", "CRITICAL", "REDIS", 20);

        assertThatThrownBy(() -> service.list("UNKNOWN", null, null, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(null, null, null, "101"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void invalidStatusIsRejectedBeforeAuthorization() {
        invalid("UNKNOWN", null, null, null);
    }
    @Test
    void invalidSeverityIsRejectedBeforeAuthorization() {
        invalid(null, "LOUD", null, null);
    }
    @Test
    void invalidComponentIsRejectedBeforeAuthorization() {
        invalid(null, null, "CPU", null);
    }
    @Test
    void invalidLimitIsRejectedBeforeAuthorization() {
        invalid(null, null, null, "0");
    }
    @Test
    void nonNumericLimitIsRejectedBeforeAuthorization() {
        invalid(null, null, null, "ten");
    }
    @Test
    void listThenIdentityChangeWithholdsPage() {
        when(repository.find(null, null, null, 50)).thenAnswer(i -> {
            when(repository.findAuthorizedRole(7L)).thenReturn(null);
            return List.of();
        });
        assertThatThrownBy(() -> service.list(null, null, null, null)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    @Test
    void missingAlertThenCurrentGrantRevocationIsDeniedNotNotFound() {
        when(repository.findById(19L)).thenAnswer(i -> {
            when(repository.findAuthorizedRole(7L)).thenReturn(null);
            return null;
        });
        assertThatThrownBy(() -> service.acknowledge(19L)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).acknowledge(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
    }
    private void invalid(String status, String severity, String component, String limit) {
        assertThatThrownBy(() -> service.list(status, severity, component, limit)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(repository, never()).findAuthorizedRole(org.mockito.ArgumentMatchers.anyLong());
        verify(repository, never()).find(any(), any(), any(), anyInt());
    }

    @Test
    void acknowledgesOnlyOpenAlertsAndAuditsTheTransition() {
        AlertEvent open = event("OPEN");
        AlertEvent acknowledged = event("ACKNOWLEDGED");
        when(repository.findById(19L)).thenReturn(open, acknowledged);
        when(repository.acknowledge(19L, 7L)).thenReturn(true);
        assertThat(service.acknowledge(19L).status())
                .isEqualTo("ACKNOWLEDGED");
        verify(repository).appendAudit(org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq("ALERT_ACKNOWLEDGED"), org.mockito.ArgumentMatchers.eq(19L));

        when(repository.findById(20L)).thenReturn(event("CLOSED"));
        assertThatThrownBy(() -> service.acknowledge(20L))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void onlyAcknowledgedAlertsCanBeClosed() {
        AlertEvent acknowledged = event("ACKNOWLEDGED");
        AlertEvent closed = event("CLOSED");
        when(repository.findById(19L)).thenReturn(acknowledged, closed);
        when(repository.close(19L)).thenReturn(true);

        assertThat(service.close(19L).status()).isEqualTo("CLOSED");
        verify(repository).appendAudit(org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq("ALERT_CLOSED"), org.mockito.ArgumentMatchers.eq(19L));
    }

    private AlertEvent event(String status) {
        return new AlertEvent(19L, "MODEL_LATENCY", "CRITICAL", "MODEL_API", status,
                null, null, null, "Latency threshold exceeded", null, null, null, LocalDateTime.now());
    }
}
