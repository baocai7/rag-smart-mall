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
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.rag.domain.RagFeedbackReason;
import com.example.smartmall.rag.domain.RagMessageFeedback;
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

class AssistantFeedbackAuthorityServiceTests {
    static final String MESSAGE_NO = "01K80000000000000000000002";
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 7, 0);
    static final RagMessageFeedback SAVED = new RagMessageFeedback(91L, MESSAGE_NO, 92L, 7L, 1, null, null, NOW);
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
        when(repository.saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any())).thenReturn(SAVED);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> feedback(), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).saveOwnedFeedback(any(), any(), anyInt(), any(), any(), any());
    }

    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        when(repository.canManageOwnSession(7)).thenReturn(false);
        expect(() -> feedback(), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).saveOwnedFeedback(any(), any(), anyInt(), any(), any(), any());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(8L, null), 1, null, null),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).saveOwnedFeedback(any(), any(), anyInt(), any(), any(), any());
    }

    @Test void stillGrantedFeedbackSucceeds() {
        assertThat(service.saveFeedback(MESSAGE_NO, USER, 1, null, null)).isSameAs(SAVED);
        verify(repository, times(2)).canManageOwnSession(7);
        verify(repository).saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any());
    }

    @Test void guestFeedbackDoesNotRequireCurrentCustomerGrant() {
        var guestSaved = new RagMessageFeedback(91L, MESSAGE_NO, 92L, null, 1, null, null, NOW);
        when(repository.saveOwnedFeedback(eq(MESSAGE_NO), eq(GUEST), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any())).thenReturn(guestSaved);
        assertThat(service.saveFeedback(MESSAGE_NO, GUEST, 1, null, null)).isSameAs(guestSaved);
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    @Test void feedbackThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        when(repository.saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any())).thenAnswer(invocation -> {
            after.set(true);
            return SAVED;
        });
        expect(() -> feedback(), ErrorCode.ACCESS_DENIED);
        verify(repository).saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any());
    }

    @Test void feedbackThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        when(repository.saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any())).thenAnswer(invocation -> {
            id.set(8);
            return SAVED;
        });
        expect(() -> feedback(), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingMessageThenRevocationIsDeniedNotNotFound() {
        when(repository.saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any())).thenThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                "Assistant message was not found."));
        when(repository.canManageOwnSession(7)).thenReturn(true, false);
        expect(() -> feedback(), ErrorCode.ACCESS_DENIED);
    }

    @Test void stillGrantedMissingMessageIsNotFound() {
        when(repository.saveOwnedFeedback(eq(MESSAGE_NO), eq(USER), eq(1), nullable(RagFeedbackReason.class),
                nullable(String.class), any())).thenThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                "Assistant message was not found."));
        expect(() -> feedback(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void invalidMessageIdIsRejectedBeforeWrite() {
        expect(() -> service.saveFeedback("NOT-AN-ID", USER, 1, null, null), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).canManageOwnSession(anyLong());
        verify(repository, never()).saveOwnedFeedback(any(), any(), anyInt(), any(), any(), any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> feedback(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).saveOwnedFeedback(any(), any(), anyInt(), any(), any(), any());
    }

    void feedback() {
        service.saveFeedback(MESSAGE_NO, USER, 1, null, null);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
