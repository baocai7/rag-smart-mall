package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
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

class AssistantMessageAppendAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final String MESSAGE_NO = "01K80000000000000000000002";
    static final String TRACE_ID = "01K80000000000000000000003";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 9, 20);
    static final ChatSession SESSION = new ChatSession(
            1, SESSION_NO, 7L, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
    static final ChatMessage WRITTEN = new ChatMessage(
            11, MESSAGE_NO, 1, 0, ChatSenderType.USER, 7L, "hi",
            ChatMessageStatus.COMPLETED, TRACE_ID, 0, null, NOW);
    final RagConversationRepository repository = mock(RagConversationRepository.class);
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final RagConversationService service = new RagConversationService(
            repository, traces, new ObjectMapper(),
            Clock.fixed(Instant.parse("2026-11-02T09:20:00Z"), ZoneOffset.UTC), principals);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(7)).thenReturn(true);
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.of(SESSION));
        when(traces.next()).thenReturn(MESSAGE_NO);
        when(repository.appendMessage(anyLong(), eq(MESSAGE_NO), eq(SESSION), eq(ChatSenderType.USER),
                eq(7L), eq("hi"), any(), eq(ChatMessageStatus.COMPLETED), nullable(String.class),
                eq(0), nullable(String.class), eq(NOW))).thenReturn(WRITTEN);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> append(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> append(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedActiveSessionForUpdate(any(), any(ConversationOwner.class), any());
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.appendMessage(SESSION_NO, new ConversationOwner(8L, null),
                ChatSenderType.USER, "hi", null, TRACE_ID, 0, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void stillGrantedAppendSucceeds() {
        assertThat(service.appendMessage(SESSION_NO, USER, ChatSenderType.USER, "hi", null, TRACE_ID, 0, null))
                .isSameAs(WRITTEN);
        verify(repository, times(3)).canManageOwnSession(7);
        verify(repository).appendMessage(anyLong(), eq(MESSAGE_NO), eq(SESSION), eq(ChatSenderType.USER),
                eq(7L), eq("hi"), any(), eq(ChatMessageStatus.COMPLETED), eq(TRACE_ID), eq(0),
                nullable(String.class), eq(NOW));
    }

    @Test void guestAppendDoesNotRequireCurrentCustomerGrant() {
        var guestSession = new ChatSession(
                1, SESSION_NO, null, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(GUEST), eq(NOW)))
                .thenReturn(Optional.of(guestSession));
        when(repository.appendMessage(anyLong(), eq(MESSAGE_NO), eq(guestSession), eq(ChatSenderType.USER),
                eq(null), eq("hi"), any(), eq(ChatMessageStatus.COMPLETED), nullable(String.class),
                eq(0), nullable(String.class), eq(NOW))).thenReturn(WRITTEN);
        assertThat(service.appendMessage(SESSION_NO, GUEST, ChatSenderType.USER, "hi", null, TRACE_ID, 0, null))
                .isSameAs(WRITTEN);
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void appendThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(SESSION);
        });
        expect(() -> append(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void appendThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(SESSION);
        });
        expect(() -> append(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void missingSessionThenRevocationIsDeniedNotNotFound() {
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        when(repository.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> append(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void stillGrantedMissingSessionIsNotFound() {
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        expect(() -> append(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void invalidSessionOrMessageIsRejectedBeforeWrite() {
        expect(() -> service.appendMessage("NOT-AN-ID", USER, ChatSenderType.USER, "hi", null, TRACE_ID, 0, null),
                ErrorCode.VALIDATION_FAILED);
        expect(() -> service.appendMessage(SESSION_NO, USER, ChatSenderType.USER, " ", null, TRACE_ID, 0, null),
                ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> append(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).appendMessage(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    void append() {
        service.appendMessage(SESSION_NO, USER, ChatSenderType.USER, "hi", null, TRACE_ID, 0, null);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
