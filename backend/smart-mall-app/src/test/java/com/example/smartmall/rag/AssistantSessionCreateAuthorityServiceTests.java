package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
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
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class AssistantSessionCreateAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 7, 0);
    static final ChatSession SESSION = new ChatSession(41L, SESSION_NO, 7L, null, "New session",
            "ACTIVE", NOW, NOW.plusDays(30), 0, NOW, NOW);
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
        when(traces.next()).thenReturn(SESSION_NO);
        when(repository.createSession(anyLong(), eq(SESSION_NO), eq(USER), nullable(Long.class),
                eq("New session"), any(), any())).thenReturn(SESSION);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> create(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).createSession(anyLong(), any(), any(), any(), any(), any(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).createSession(anyLong(), any(), any(), any(), any(), any(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.createSession(new ConversationOwner(8L, null), null, null),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).createSession(anyLong(), any(), any(), any(), any(), any(), any());
    }

    @Test void stillGrantedCreateSucceeds() {
        assertThat(service.createSession(USER, null, null)).isSameAs(SESSION);
        verify(repository, times(2)).canManageOwnSession(7);
        verify(repository).createSession(anyLong(), eq(SESSION_NO), eq(USER), nullable(Long.class),
                eq("New session"), any(), any());
    }

    @Test void guestCreateDoesNotRequireCurrentCustomerGrant() {
        var guestSession = new ChatSession(42L, SESSION_NO, null, null, "New session", "ACTIVE",
                NOW, NOW.plusDays(30), 0, NOW, NOW);
        when(repository.createSession(anyLong(), eq(SESSION_NO), eq(GUEST), nullable(Long.class),
                eq("New session"), any(), any())).thenReturn(guestSession);
        assertThat(service.createSession(GUEST, null, null)).isSameAs(guestSession);
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void createThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.createSession(anyLong(), eq(SESSION_NO), eq(USER), nullable(Long.class),
                eq("New session"), any(), any())).thenAnswer(invocation -> {
            after.set(true);
            return SESSION;
        });
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        verify(repository).createSession(anyLong(), eq(SESSION_NO), eq(USER), nullable(Long.class),
                eq("New session"), any(), any());
    }

    @Test void createThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.createSession(anyLong(), eq(SESSION_NO), eq(USER), nullable(Long.class),
                eq("New session"), any(), any())).thenAnswer(invocation -> {
            id.set(8);
            return SESSION;
        });
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
    }

    @Test void invalidProductIdIsRejectedBeforeWrite() {
        expect(() -> service.createSession(USER, "0", null), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).createSession(anyLong(), any(), any(), any(), any(), any(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> create(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).createSession(anyLong(), any(), any(), any(), any(), any(), any());
    }

    void create() {
        service.createSession(USER, null, null);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
