package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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

class AssistantChatGenerationAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final String ASSISTANT_NO = "01K80000000000000000000004";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T12:20:00Z"), ZoneOffset.UTC);
    static final LocalDateTime NOW = LocalDateTime.ofInstant(CLOCK.instant(), ZoneOffset.UTC);
    static final ChatSession SESSION = new ChatSession(
            1, SESSION_NO, 7L, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
    static final ChatMessage PENDING = new ChatMessage(
            12, ASSISTANT_NO, 1, 1, ChatSenderType.ASSISTANT, null, "",
            ChatMessageStatus.PENDING, "01K80000000000000000000003", 0, null, NOW);
    final RagConversationRepository repository = mock(RagConversationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final RagConversationService service = new RagConversationService(
            repository, mock(TraceIdGenerator.class), new ObjectMapper(), CLOCK, principals);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(7)).thenReturn(true);
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.of(SESSION));
        when(repository.findGuideAssistant(1L, ASSISTANT_NO)).thenReturn(Optional.of(PENDING));
        when(repository.transitionMessage(eq(ASSISTANT_NO), eq(ChatMessageStatus.PENDING),
                eq(ChatMessageStatus.STREAMING), eq(""), any(), eq(0), nullable(String.class), eq(NOW)))
                .thenReturn(true);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> claim(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findOwnedActiveSessionForUpdate(any(), any(ConversationOwner.class), any());
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedActiveSessionForUpdate(any(), any(ConversationOwner.class), any());
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.claimOrdinaryGeneration(SESSION_NO, ASSISTANT_NO, new ConversationOwner(8L, null)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void stillGrantedClaimSucceeds() {
        assertThat(service.claimOrdinaryGeneration(SESSION_NO, ASSISTANT_NO, USER)).isSameAs(PENDING);
        verify(repository, times(3)).canManageOwnSession(7);
        verify(repository).transitionMessage(eq(ASSISTANT_NO), eq(ChatMessageStatus.PENDING),
                eq(ChatMessageStatus.STREAMING), eq(""), any(), eq(0), nullable(String.class), eq(NOW));
    }

    @Test void guestClaimDoesNotRequireCurrentCustomerGrant() {
        var guestSession = new ChatSession(
                1, SESSION_NO, null, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(GUEST), eq(NOW)))
                .thenReturn(Optional.of(guestSession));
        assertThat(service.claimOrdinaryGeneration(SESSION_NO, ASSISTANT_NO, GUEST)).isSameAs(PENDING);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository).transitionMessage(eq(ASSISTANT_NO), eq(ChatMessageStatus.PENDING),
                eq(ChatMessageStatus.STREAMING), eq(""), any(), eq(0), nullable(String.class), eq(NOW));
    }

    @Test void claimThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(SESSION);
        });
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void claimThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(SESSION);
        });
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void missingSessionThenRevocationIsDeniedNotNotFound() {
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        when(repository.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void stillGrantedMissingSessionIsNotFound() {
        when(repository.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        expect(() -> claim(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void invalidSessionOrMessageIsRejectedBeforeWrite() {
        expect(() -> service.claimOrdinaryGeneration("NOT-AN-ID", ASSISTANT_NO, USER), ErrorCode.VALIDATION_FAILED);
        expect(() -> service.claimOrdinaryGeneration(SESSION_NO, "NOT-AN-ID", USER), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> claim(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).transitionMessage(any(), any(), any(), any(), any(), anyInt(), any(), any());
    }

    void claim() {
        service.claimOrdinaryGeneration(SESSION_NO, ASSISTANT_NO, USER);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
