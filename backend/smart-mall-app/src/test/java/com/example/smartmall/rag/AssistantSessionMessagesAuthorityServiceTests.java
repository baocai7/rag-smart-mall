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
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.rag.domain.RagMessageView;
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

class AssistantSessionMessagesAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 7, 0);
    static final RagMessageView MESSAGE = new RagMessageView("01K80000000000000000000002", 0,
            ChatSenderType.ASSISTANT, "answer", ChatMessageStatus.COMPLETED, NOW, List.of(), null);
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
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any())).thenReturn(List.of(MESSAGE));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeRead() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> messages(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> messages(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    @Test void actorMismatchIsDeniedBeforeRead() {
        expect(() -> service.listMessages(SESSION_NO, new ConversationOwner(8L, null), 50),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    @Test void stillGrantedMessagesSucceed() {
        assertThat(service.listMessages(SESSION_NO, USER, 50)).containsExactly(MESSAGE);
        verify(repository, times(2)).canManageOwnSession(7);
        verify(repository).findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any());
    }

    @Test void guestMessagesDoNotRequireCurrentCustomerGrant() {
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(GUEST), eq(51), any())).thenReturn(List.of());
        assertThat(service.listMessages(SESSION_NO, GUEST, 50)).isEmpty();
        verify(repository).findOwnedMessages(eq(SESSION_NO), eq(GUEST), eq(51), any());
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void messagesThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any())).thenAnswer(invocation -> {
            after.set(true);
            return List.of(MESSAGE);
        });
        expect(() -> messages(), ErrorCode.ACCESS_DENIED);
        verify(repository).findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any());
    }

    @Test void messagesThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any())).thenAnswer(invocation -> {
            id.set(8);
            return List.of(MESSAGE);
        });
        expect(() -> messages(), ErrorCode.ACCESS_DENIED);
    }

    @Test void invalidLimitIsRejectedBeforeRead() {
        expect(() -> service.listMessages(SESSION_NO, USER, 0), ErrorCode.VALIDATION_FAILED);
        expect(() -> service.listMessages(SESSION_NO, USER, 101), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    @Test void invalidSessionIdIsRejectedBeforeRead() {
        expect(() -> service.listMessages("NOT-AN-ID", USER, 50), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> messages(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    void messages() {
        service.listMessages(SESSION_NO, USER, 50);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
