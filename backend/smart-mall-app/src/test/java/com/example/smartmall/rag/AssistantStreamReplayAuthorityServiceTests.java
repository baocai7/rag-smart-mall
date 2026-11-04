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
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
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

class AssistantStreamReplayAuthorityServiceTests {
    static final String TRACE_ID = "01K80000000000000000000003";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final RagOwnedAssistantStream STREAM = new RagOwnedAssistantStream(
            TRACE_ID, "01K80000000000000000000001", "01K80000000000000000000002",
            ChatMessageStatus.COMPLETED);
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
        when(repository.findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any())).thenReturn(Optional.of(STREAM));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeRead() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> replay(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findOwnedAssistantStream(any(), any(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> replay(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedAssistantStream(any(), any(), any());
    }

    @Test void actorMismatchIsDeniedBeforeRead() {
        expect(() -> service.findOwnedAssistantStream(TRACE_ID, new ConversationOwner(8L, null)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findOwnedAssistantStream(any(), any(), any());
    }

    @Test void stillGrantedReplaySucceeds() {
        assertThat(service.findOwnedAssistantStream(TRACE_ID, USER)).isSameAs(STREAM);
        verify(repository, times(2)).canManageOwnSession(7);
        verify(repository).findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any());
    }

    @Test void guestReplayDoesNotRequireCurrentCustomerGrant() {
        when(repository.findOwnedAssistantStream(eq(TRACE_ID), eq(GUEST), any())).thenReturn(Optional.of(STREAM));
        assertThat(service.findOwnedAssistantStream(TRACE_ID, GUEST)).isSameAs(STREAM);
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void replayThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any())).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(STREAM);
        });
        expect(() -> replay(), ErrorCode.ACCESS_DENIED);
        verify(repository).findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any());
    }

    @Test void replayThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any())).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(STREAM);
        });
        expect(() -> replay(), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingStreamThenRevocationIsDeniedNotNotFound() {
        when(repository.findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any())).thenReturn(Optional.empty());
        when(repository.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> replay(), ErrorCode.ACCESS_DENIED);
    }

    @Test void stillGrantedMissingStreamIsNotFound() {
        when(repository.findOwnedAssistantStream(eq(TRACE_ID), eq(USER), any())).thenReturn(Optional.empty());
        expect(() -> replay(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void invalidTraceIdIsRejectedBeforeRead() {
        expect(() -> service.findOwnedAssistantStream("NOT-AN-ID", USER), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).findOwnedAssistantStream(any(), any(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> replay(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).findOwnedAssistantStream(any(), any(), any());
    }

    void replay() {
        service.findOwnedAssistantStream(TRACE_ID, USER);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
