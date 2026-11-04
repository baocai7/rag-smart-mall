package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.ChatSession;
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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class AssistantSessionListAuthorityServiceTests {
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 7, 0);
    static final ChatSession SESSION = new ChatSession(41L, "01K80000000000000000000001", 7L, null,
            "New session", "ACTIVE", NOW, NOW.plusDays(30), 0, NOW, NOW);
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
        when(repository.findOwnedActiveSessions(eq(USER), eq(20))).thenReturn(List.of(SESSION));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeRead() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> list(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findOwnedActiveSessions(any(), anyInt());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedActiveSessions(any(), anyInt());
    }

    @Test void actorMismatchIsDeniedBeforeRead() {
        expect(() -> service.listSessions(new ConversationOwner(8L, null), 20), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedActiveSessions(any(), anyInt());
    }

    @Test void stillGrantedListSucceeds() {
        assertThat(service.listSessions(USER, 20)).containsExactly(SESSION);
        verify(repository, times(2)).canManageOwnSession(7);
        verify(repository).findOwnedActiveSessions(eq(USER), eq(20));
    }

    @Test void guestListDoesNotRequireCurrentCustomerGrant() {
        when(repository.findOwnedActiveSessions(eq(GUEST), eq(20))).thenReturn(List.of());
        assertThat(service.listSessions(GUEST, 20)).isEmpty();
        verify(repository).findOwnedActiveSessions(eq(GUEST), eq(20));
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void listThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.findOwnedActiveSessions(eq(USER), eq(20))).thenAnswer(invocation -> {
            after.set(true);
            return List.of(SESSION);
        });
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
        verify(repository).findOwnedActiveSessions(eq(USER), eq(20));
    }

    @Test void listThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.findOwnedActiveSessions(eq(USER), eq(20))).thenAnswer(invocation -> {
            id.set(8);
            return List.of(SESSION);
        });
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
    }

    @Test void invalidLimitIsRejectedBeforeRead() {
        expect(() -> service.listSessions(USER, 0), ErrorCode.VALIDATION_FAILED);
        expect(() -> service.listSessions(USER, 51), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).findOwnedActiveSessions(any(), anyInt());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> list(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).findOwnedActiveSessions(any(), anyInt());
    }

    void list() {
        service.listSessions(USER, 20);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
