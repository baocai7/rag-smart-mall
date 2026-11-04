package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class AssistantSessionClaimAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    final RagConversationRepository repository = mock(RagConversationRepository.class);
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final RagConversationService service = new RagConversationService(
            repository, traces, new ObjectMapper(),
            Clock.fixed(Instant.parse("2026-11-02T07:00:00Z"), ZoneOffset.UTC), principals);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(7)).thenReturn(true);
        when(repository.claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any())).thenReturn(true);
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> claim(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).claimGuestSession(any(), any(), anyLong(), any(), any());
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).claimGuestSession(any(), any(), anyLong(), any(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.claimSession(SESSION_NO, GUEST, new ConversationOwner(8L, null)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).claimGuestSession(any(), any(), anyLong(), any(), any());
    }

    @Test void stillGrantedClaimSucceeds() {
        service.claimSession(SESSION_NO, GUEST, USER);
        verify(repository, times(2)).canManageOwnSession(7);
        verify(repository).claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any());
    }

    @Test void claimThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any()))
                .thenAnswer(invocation -> {
                    after.set(true);
                    return true;
                });
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(repository).claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any());
    }

    @Test void claimThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any()))
                .thenAnswer(invocation -> {
                    id.set(8);
                    return true;
                });
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingSessionThenRevocationIsDeniedNotNotFound() {
        when(repository.claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any())).thenReturn(false);
        when(repository.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
    }

    @Test void stillGrantedMissingSessionIsNotFound() {
        when(repository.claimGuestSession(eq(SESSION_NO), eq(GUEST), eq(7L), any(), any())).thenReturn(false);
        expect(() -> claim(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void invalidSessionIdIsRejectedBeforeWrite() {
        expect(() -> service.claimSession("NOT-AN-ID", GUEST, USER), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).claimGuestSession(any(), any(), anyLong(), any(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> claim(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).claimGuestSession(any(), any(), anyLong(), any(), any());
    }

    void claim() {
        service.claimSession(SESSION_NO, GUEST, USER);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
