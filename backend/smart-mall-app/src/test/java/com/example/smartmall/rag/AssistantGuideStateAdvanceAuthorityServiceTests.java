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

import com.example.smartmall.rag.application.GuideStateProperties;
import com.example.smartmall.rag.application.GuideStateService;
import com.example.smartmall.rag.application.GuideTurnProjectionService;
import com.example.smartmall.rag.domain.ChatSession;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.GuideSlots;
import com.example.smartmall.rag.domain.GuideStateSnapshot;
import com.example.smartmall.rag.domain.GuideStateStore;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.Clock;
import java.time.Duration;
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

class AssistantGuideStateAdvanceAuthorityServiceTests {
    static final String SESSION_NO = "01K80000000000000000000001";
    static final String REV = "00000000-0000-0000-0000-000000000001";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T09:00:00Z"), ZoneOffset.UTC);
    static final LocalDateTime NOW = LocalDateTime.ofInstant(CLOCK.instant(), ZoneOffset.UTC);
    static final ChatSession SESSION = new ChatSession(
            1, SESSION_NO, 7L, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
    static final GuideSlots SLOTS = new GuideSlots("7", null, null, "commute", java.util.Map.of(), java.util.List.of(), false);
    static final GuideStateSnapshot CURRENT = new GuideStateSnapshot(REV, 3, GuideSlots.empty(), true);
    static final GuideStateSnapshot NEXT = new GuideStateSnapshot(
            "00000000-0000-0000-0000-000000000002", 4, SLOTS, true);
    final RagConversationRepository sessions = mock(RagConversationRepository.class);
    final GuideStateStore store = mock(GuideStateStore.class);
    final GuideTurnProjectionService projections = mock(GuideTurnProjectionService.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final GuideStateService service = new GuideStateService(
            sessions, store, new GuideStateProperties(null, null), CLOCK, projections, principals);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(sessions.canManageOwnSession(7)).thenReturn(true);
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.of(SESSION));
        when(store.read(1L, USER)).thenReturn(CURRENT);
        when(store.compareAndSet(eq(1L), eq(USER), eq(REV), eq(SLOTS), eq(4), any(Duration.class)))
                .thenReturn(NEXT);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> advance(), ErrorCode.UNAUTHORIZED);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(sessions.canManageOwnSession(7)).thenReturn(false);
        expect(() -> advance(), ErrorCode.ACCESS_DENIED);
        verify(sessions, never()).findOwnedActiveSessionForUpdate(any(), any(ConversationOwner.class), any());
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.advance(SESSION_NO, new ConversationOwner(8L, null), REV, SLOTS), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void stillGrantedAdvanceSucceeds() {
        assertThat(service.advance(SESSION_NO, USER, REV, SLOTS)).isSameAs(NEXT);
        verify(sessions, times(3)).canManageOwnSession(7);
        verify(projections).reconcile(SESSION, USER);
        verify(store).compareAndSet(eq(1L), eq(USER), eq(REV), eq(SLOTS), eq(4), any(Duration.class));
    }

    @Test void guestAdvanceDoesNotRequireCurrentCustomerGrant() {
        var guestSession = new ChatSession(
                1, SESSION_NO, null, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(GUEST), eq(NOW)))
                .thenReturn(Optional.of(guestSession));
        when(store.read(1L, GUEST)).thenReturn(CURRENT);
        when(store.compareAndSet(eq(1L), eq(GUEST), eq(REV), eq(SLOTS), eq(4), any(Duration.class)))
                .thenReturn(NEXT);
        assertThat(service.advance(SESSION_NO, GUEST, REV, SLOTS)).isSameAs(NEXT);
        verify(sessions, never()).canManageOwnSession(anyLong());
    }

    @Test void advanceThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(sessions.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(SESSION);
        });
        expect(() -> advance(), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void advanceThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(sessions.canManageOwnSession(anyLong())).thenReturn(true);
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(SESSION);
        });
        expect(() -> advance(), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void missingSessionThenRevocationIsDeniedNotNotFound() {
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        when(sessions.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> advance(), ErrorCode.ACCESS_DENIED);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void stillGrantedMissingSessionIsNotFound() {
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                .thenReturn(Optional.empty());
        expect(() -> advance(), ErrorCode.RESOURCE_NOT_FOUND);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void invalidSessionOrSlotsAreRejectedBeforeWrite() {
        expect(() -> service.advance("NOT-AN-ID", USER, REV, SLOTS), ErrorCode.VALIDATION_FAILED);
        expect(() -> service.advance(SESSION_NO, USER, REV, null), ErrorCode.VALIDATION_FAILED);
        verify(sessions, never()).canManageOwnSession(anyLong());
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(sessions.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> advance(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(projections, never()).reconcile(any(), any());
        verify(store, never()).compareAndSet(anyLong(), any(), any(), any(), anyInt(), any());
    }

    void advance() {
        service.advance(SESSION_NO, USER, REV, SLOTS);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
