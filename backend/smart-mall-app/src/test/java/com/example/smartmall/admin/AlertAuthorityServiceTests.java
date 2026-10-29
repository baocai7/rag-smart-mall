package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.AlertEventService;
import com.example.smartmall.admin.domain.AlertEvent;
import com.example.smartmall.admin.domain.AlertEventRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;

class AlertAuthorityServiceTests {
    private final AlertEventRepository repository = mock(AlertEventRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final AlertEventService service = new AlertEventService(repository, new TraceIdGenerator(), principals);

    @ParameterizedTest
    @ValueSource(strings = {"list", "acknowledge", "close"})
    void missingPrincipalCannotReadOrMutateAlerts(String operation) {
        when(principals.current()).thenReturn(Optional.empty());

        assertError(operation, ErrorCode.UNAUTHORIZED);

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "acknowledge", "close"})
    void staleCachedPermissionDoesNotAuthorizeDatabaseDeniedActor(String operation) {
        principal();
        when(repository.findAuthorizedRole(7L)).thenReturn(null);

        assertError(operation, ErrorCode.ACCESS_DENIED);

        verify(repository, never()).find(any(), any(), any(), anyInt());
        verify(repository, never()).findById(anyLong());
        verify(repository, never()).acknowledge(anyLong(), anyLong());
        verify(repository, never()).close(anyLong());
        verifyNoAudit();
    }

    @Test
    void listDoesNotReleaseResultsAfterCurrentPermissionIsRevoked() {
        principal();
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN", null);
        when(repository.find(null, null, null, 50)).thenReturn(java.util.List.of(event("OPEN")));

        assertError("list", ErrorCode.ACCESS_DENIED);

        var order = inOrder(repository);
        order.verify(repository).findAuthorizedRole(7L);
        order.verify(repository).find(null, null, null, 50);
        order.verify(repository).findAuthorizedRole(7L);
        verifyNoAudit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"acknowledge", "close"})
    void finalPermissionRevocationRejectsMutationsBeforeSuccessAudit(String operation) {
        principal();
        prepareTransition(operation);
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN", null);

        assertError(operation, ErrorCode.ACCESS_DENIED);

        var order = inOrder(repository);
        order.verify(repository).findAuthorizedRole(7L);
        order.verify(repository).findById(19L);
        if (operation.equals("acknowledge")) order.verify(repository).acknowledge(19L, 7L);
        else order.verify(repository).close(19L);
        order.verify(repository).findAuthorizedRole(7L);
        verifyNoAudit();
        // Actual transaction rollback is verified separately by a database-backed test.
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "acknowledge", "close"})
    void unavailableInitialAuthorizationFailsClosedWithoutBusinessAccess(String operation) {
        principal();
        when(repository.findAuthorizedRole(7L)).thenThrow(new DataAccessResourceFailureException("private SQL detail"));

        assertThatThrownBy(() -> invoke(operation)).isInstanceOfSatisfying(ApiException.class, error -> {
            org.assertj.core.api.Assertions.assertThat(error.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            org.assertj.core.api.Assertions.assertThat(error.getMessage()).doesNotContain("private SQL detail");
        });

        verify(repository, never()).findById(anyLong());
        verify(repository, never()).find(any(), any(), any(), anyInt());
        verify(repository, never()).acknowledge(anyLong(), anyLong());
        verify(repository, never()).close(anyLong());
        verifyNoAudit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "acknowledge", "close"})
    void unavailableFinalAuthorizationDoesNotReturnSuccessOrAudit(String operation) {
        principal();
        prepareTransition(operation);
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN")
                .thenThrow(new DataAccessResourceFailureException("private SQL detail"));

        assertError(operation, ErrorCode.DEPENDENCY_UNAVAILABLE);

        verifyNoAudit();
    }

    @ParameterizedTest
    @ValueSource(strings = {"acknowledge", "close"})
    void auditUsesFinalActuallyAuthorizedRoleInsteadOfCachedRoleOrdering(String operation) {
        principal();
        prepareTransition(operation);
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN", "ALERT_OPERATOR");

        invoke(operation);

        verify(repository).appendAudit(eq(7L), eq("ALERT_OPERATOR"), anyString(),
                eq(operation.equals("acknowledge") ? "ALERT_ACKNOWLEDGED" : "ALERT_CLOSED"), eq(19L));
    }

    @Test
    void auditWriteFailureKeepsItsExistingFailureType() {
        principal();
        prepareTransition("acknowledge");
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");
        var failure = new DataIntegrityViolationException("synthetic audit rejection");
        doThrow(failure).when(repository).appendAudit(eq(7L), eq("PLATFORM_ADMIN"), anyString(),
                eq("ALERT_ACKNOWLEDGED"), eq(19L));

        assertThatThrownBy(() -> service.acknowledge(19L)).isSameAs(failure);
    }

    @ParameterizedTest
    @ValueSource(strings = {"acknowledge", "close"})
    void conditionalTransitionConflictDoesNotAppendAudit(String operation) {
        principal();
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");
        when(repository.findById(19L)).thenReturn(event(operation.equals("acknowledge") ? "OPEN" : "ACKNOWLEDGED"));

        assertError(operation, ErrorCode.STATE_CONFLICT);

        verifyNoAudit();
    }

    @Test
    void missingAlertRemainsNotFoundForAuthorizedActor() {
        principal();
        when(repository.findAuthorizedRole(7L)).thenReturn("PLATFORM_ADMIN");

        assertError("acknowledge", ErrorCode.RESOURCE_NOT_FOUND);

        verifyNoAudit();
    }

    private void principal() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7L,
                Set.of("CUSTOMER", "PLATFORM_ADMIN"), Set.of("alert:manage"))));
    }

    private void prepareTransition(String operation) {
        if (operation.equals("acknowledge")) {
            when(repository.findById(19L)).thenReturn(event("OPEN"), event("ACKNOWLEDGED"));
            when(repository.acknowledge(19L, 7L)).thenReturn(true);
        } else if (operation.equals("close")) {
            when(repository.findById(19L)).thenReturn(event("ACKNOWLEDGED"), event("CLOSED"));
            when(repository.close(19L)).thenReturn(true);
        }
    }

    private void assertError(String operation, ErrorCode expected) {
        assertThatThrownBy(() -> invoke(operation)).isInstanceOfSatisfying(ApiException.class,
                error -> org.assertj.core.api.Assertions.assertThat(error.errorCode()).isEqualTo(expected));
    }

    private void invoke(String operation) {
        switch (operation) {
            case "list" -> service.list(null, null, null, null);
            case "acknowledge" -> service.acknowledge(19L);
            case "close" -> service.close(19L);
            default -> throw new IllegalArgumentException(operation);
        }
    }

    private void verifyNoAudit() {
        verify(repository, never()).appendAudit(anyLong(), any(), any(), any(), anyLong());
    }

    private AlertEvent event(String status) {
        return new AlertEvent(19L, "MODEL_LATENCY", "CRITICAL", "MODEL_API", status,
                null, null, null, "Latency threshold exceeded", null, null, null,
                LocalDateTime.of(2026, 10, 28, 19, 0));
    }
}
