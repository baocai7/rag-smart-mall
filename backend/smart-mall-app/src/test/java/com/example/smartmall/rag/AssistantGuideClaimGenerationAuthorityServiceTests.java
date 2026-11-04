package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.GuideStateProperties;
import com.example.smartmall.rag.application.GuideTurnProjectionService;
import com.example.smartmall.rag.application.GuideTurnTransactionService;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ChatSession;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.GuideSlots;
import com.example.smartmall.rag.domain.GuideStateSnapshot;
import com.example.smartmall.rag.domain.GuideStateStore;
import com.example.smartmall.rag.domain.GuideTurnCommit;
import com.example.smartmall.rag.domain.GuideTurnCommitRepository;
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

class AssistantGuideClaimGenerationAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final String REV = "00000000-0000-0000-0000-000000000001";
    static final String REQUEST = "00000000-0000-0000-0000-000000000002";
    static final String ASSISTANT_NO = "01K80000000000000000000004";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T09:30:00Z"), ZoneOffset.UTC);
    static final LocalDateTime NOW = LocalDateTime.ofInstant(CLOCK.instant(), ZoneOffset.UTC);
    static final GuideStateSnapshot SNAPSHOT = new GuideStateSnapshot(REV, 1, GuideSlots.empty(), true);
    static final ChatSession SESSION = new ChatSession(
            1, SESSION_NO, 7L, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
    static final ChatMessage PENDING = new ChatMessage(
            12, ASSISTANT_NO, 1, 1, ChatSenderType.ASSISTANT, null, "",
            ChatMessageStatus.PENDING, "01K80000000000000000000003", 0, null, NOW);
    static final GuideTurnCommit APPLIED = new GuideTurnCommit(
            91, 1, REQUEST, "hash", REV, SNAPSHOT, "01K80000000000000000000002", ASSISTANT_NO,
            GuideTurnCommit.ProjectionStatus.APPLIED, NOW.plusMinutes(30));
    final RagConversationRepository sessions = mock(RagConversationRepository.class);
    final RagConversationService conversations = mock(RagConversationService.class);
    final GuideTurnCommitRepository commits = mock(GuideTurnCommitRepository.class);
    final GuideStateStore states = mock(GuideStateStore.class);
    final GuideTurnProjectionService projections = mock(GuideTurnProjectionService.class);
    final TraceIdGenerator ids = mock(TraceIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final GuideTurnTransactionService service = new GuideTurnTransactionService(
            sessions, conversations, commits, states, projections, new GuideStateProperties(null, null),
            new ObjectMapper(), ids, CLOCK, principals);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(sessions.canManageOwnSession(7)).thenReturn(true);
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.of(SESSION));
        when(commits.find(eq(1L), any(), eq(REQUEST))).thenReturn(Optional.of(APPLIED));
        when(states.read(1L, USER)).thenReturn(SNAPSHOT);
        when(sessions.findGuideAssistant(1L, ASSISTANT_NO)).thenReturn(Optional.of(PENDING));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> claim(), ErrorCode.UNAUTHORIZED);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(sessions.canManageOwnSession(7)).thenReturn(false);
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(sessions, never()).findOwnedActiveSessionForUpdate(any(), any(ConversationOwner.class), any());
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.claimGeneration(SESSION_NO, new ConversationOwner(8L, null), REQUEST),
                ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void stillGrantedClaimSucceeds() {
        assertThat(service.claimGeneration(SESSION_NO, USER, REQUEST).claimed()).isTrue();
        verify(sessions, times(4)).canManageOwnSession(7);
        verify(projections).reconcile(SESSION, USER);
        verify(conversations).transitionAssistantMessage(ASSISTANT_NO, ChatMessageStatus.PENDING,
                ChatMessageStatus.STREAMING, "", 0, null);
    }

    @Test void guestClaimDoesNotRequireCurrentCustomerGrant() {
        var guestSession = new ChatSession(
                1, SESSION_NO, null, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(GUEST), eq(NOW)))
                .thenReturn(Optional.of(guestSession));
        when(states.read(1L, GUEST)).thenReturn(SNAPSHOT);
        assertThat(service.claimGeneration(SESSION_NO, GUEST, REQUEST).claimed()).isTrue();
        verify(sessions, never()).canManageOwnSession(anyLong());
        verify(conversations).transitionAssistantMessage(ASSISTANT_NO, ChatMessageStatus.PENDING,
                ChatMessageStatus.STREAMING, "", 0, null);
    }

    @Test void claimThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(sessions.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(SESSION);
        });
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void claimThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(sessions.canManageOwnSession(anyLong())).thenReturn(true);
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(SESSION);
        });
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void missingSessionThenRevocationIsDeniedNotNotFound() {
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        when(sessions.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> claim(), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void stillGrantedMissingSessionIsNotFound() {
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        expect(() -> claim(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void invalidSessionOrRequestIsRejectedBeforeWrite() {
        expect(() -> service.claimGeneration("NOT-AN-ID", USER, REQUEST), ErrorCode.VALIDATION_FAILED);
        expect(() -> service.claimGeneration(SESSION_NO, USER, "not-a-uuid"), ErrorCode.VALIDATION_FAILED);
        verify(sessions, never()).canManageOwnSession(anyLong());
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(sessions.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> claim(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(projections, never()).reconcile(any(), any());
        verify(conversations, never()).transitionAssistantMessage(any(), any(), any(), any(), anyInt(), any());
    }

    void claim() {
        service.claimGeneration(SESSION_NO, USER, REQUEST);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
