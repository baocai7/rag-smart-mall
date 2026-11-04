package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.domain.ChatMessage;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.ChatSession;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagConversationRepository;
import com.example.smartmall.rag.domain.RagFeedbackReason;
import com.example.smartmall.rag.domain.RagMessageFeedback;
import com.example.smartmall.rag.domain.RagMessageView;
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RagConversationServiceTests {

    private static final String SESSION_NO = "01K80000000000000000000001";
    private static final String MESSAGE_NO = "01K80000000000000000000002";
    private static final String TRACE_ID = "01K80000000000000000000003";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 14, 12, 0);

    @Mock
    private RagConversationRepository repository;
    @Mock
    private TraceIdGenerator idGenerator;
    @Mock
    private CurrentPrincipalProvider principals;

    private RagConversationService service;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(principals.current()).thenReturn(Optional.of(
                new CurrentPrincipal(7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        org.mockito.Mockito.lenient().when(repository.canManageOwnSession(7)).thenReturn(true);
        service = new RagConversationService(repository, idGenerator, new ObjectMapper(),
                Clock.fixed(Instant.parse("2026-10-14T12:00:00Z"), ZoneOffset.UTC), principals);
    }

    @Test
    void createsGuestSessionWithThirtyDayExpiryAndDefaultTitle() {
        ConversationOwner owner = guestOwner();
        when(idGenerator.next()).thenReturn(SESSION_NO);
        ChatSession created = session(41L, owner);
        when(repository.createSession(any(Long.class), eq(SESSION_NO), eq(owner), eq(null),
                eq("New session"), eq(NOW), eq(NOW.plusDays(30)))).thenReturn(created);

        ChatSession result = service.createSession(owner, null, "  ");

        assertThat(result).isSameAs(created);
        verify(repository).createSession(any(Long.class), eq(SESSION_NO), eq(owner), eq(null),
                eq("New session"), eq(NOW), eq(NOW.plusDays(30)));
    }

    @Test
    void rejectsMissingOrAmbiguousOwner() {
        assertThatThrownBy(() -> service.createSession(null, null, null))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> service.createSession(
                new ConversationOwner(7L, new byte[32]), null, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).createSession(any(Long.class), any(), any(), any(), any(), any(), any());
    }

    @Test
    void validatesProductTitleContentTraceMetadataAndTokenCount() {
        ConversationOwner owner = guestOwner();
        assertValidation(() -> service.createSession(owner, "0", null));
        assertValidation(() -> service.createSession(owner, "1", "x".repeat(256)));
        when(idGenerator.next()).thenReturn(SESSION_NO);
        when(repository.createSession(any(Long.class), any(), any(), eq(1L), any(), any(), any()))
                .thenReturn(session(42L, owner));
        service.createSession(owner, "1", "valid");
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, " ", null,
                TRACE_ID, 0, null));
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null,
                "bad-trace", 0, null));
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null,
                TRACE_ID, -1, null));
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null,
                TRACE_ID, 0, "[]"));
        assertValidation(() -> service.appendMessage("42", owner, ChatSenderType.USER, "hello", null,
                TRACE_ID, 0, null));
    }

    @Test
    void appendsUserMessageWithOwnerAndDefaultsStatus() {
        ConversationOwner owner = new ConversationOwner(7L, null);
        ChatSession session = session(43L, owner);
        ChatMessage expected = new ChatMessage(11L, MESSAGE_NO, 43L, 0, ChatSenderType.USER, 7L,
                "hello", ChatMessageStatus.COMPLETED, TRACE_ID, 3, "{\"source\":\"test\"}", NOW);
        when(idGenerator.next()).thenReturn(MESSAGE_NO);
        when(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).thenReturn(Optional.of(session));
        when(repository.appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(7L), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(TRACE_ID), eq(3),
                eq("{\"source\":\"test\"}"), eq(NOW))).thenReturn(expected);

        ChatMessage result = service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, " hello ", null,
                TRACE_ID, 3, "{\"source\":\"test\"}");

        assertThat(result).isSameAs(expected);
        verify(repository).appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(7L), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(TRACE_ID), eq(3),
                eq("{\"source\":\"test\"}"), eq(NOW));
    }

    @Test
    void appendsGuestMessageWithoutSenderUserId() {
        ConversationOwner owner = guestOwner();
        ChatSession session = session(44L, owner);
        when(idGenerator.next()).thenReturn(MESSAGE_NO);
        when(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).thenReturn(Optional.of(session));
        when(repository.appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(null), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(null), eq(0),
                eq(null), eq(NOW))).thenReturn(new ChatMessage(12L, MESSAGE_NO, 44L, 0, ChatSenderType.USER,
                        null, "hello", ChatMessageStatus.COMPLETED, null, 0, null, NOW));

        ChatMessage result = service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null, null, 0, null);

        assertThat(result.senderUserId()).isNull();
        verify(repository).appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(null), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(null), eq(0), eq(null),
                eq(NOW));
    }

    @Test
    void hidesMissingOrWrongOwnerSessionAsNotFound() {
        ConversationOwner owner = guestOwner();
        when(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null, null, 0, null))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).appendMessage(any(Long.class), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test
    void ownerHashAccessorCannotMutateOwner() {
        byte[] hash = new byte[32];
        hash[0] = 1;
        ConversationOwner owner = new ConversationOwner(null, hash);
        byte[] exposed = owner.guestKeyHash();
        exposed[0] = 9;

        assertThat(owner.guestKeyHash()[0]).isEqualTo((byte) 1);
        hash[0] = 8;
        assertThat(owner.guestKeyHash()[0]).isEqualTo((byte) 1);
    }

    @Test
    void listsOwnedSessionsWithBoundedLimit() {
        ConversationOwner owner = new ConversationOwner(7L, null);
        ChatSession session = session(46L, owner);
        when(repository.findOwnedActiveSessions(owner, 20)).thenReturn(java.util.List.of(session));

        assertThat(service.listSessions(owner, 20)).containsExactly(session);
        verify(repository).findOwnedActiveSessions(owner, 20);
        assertValidation(() -> service.listSessions(owner, 0));
        assertValidation(() -> service.listSessions(owner, 51));
    }

    @Test
    void softDeletesOwnedSessionAndHidesWrongOwner() {
        ConversationOwner owner = new ConversationOwner(7L, null);
        when(repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)).thenReturn(true);

        service.deleteSession(SESSION_NO, owner);

        verify(repository).softDeleteOwnedSession(SESSION_NO, owner, NOW);
        when(repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)).thenReturn(false);
        assertThatThrownBy(() -> service.deleteSession(SESSION_NO, owner))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void claimsOnlyAnActiveGuestSessionForAnAuthenticatedUser() {
        ConversationOwner guest = guestOwner();
        ConversationOwner user = new ConversationOwner(7L, null);
        when(idGenerator.next()).thenReturn(TRACE_ID);
        when(repository.claimGuestSession(SESSION_NO, guest, 7L, TRACE_ID, NOW)).thenReturn(true);

        service.claimSession(SESSION_NO, guest, user);

        verify(repository).claimGuestSession(SESSION_NO, guest, 7L, TRACE_ID, NOW);
        when(repository.claimGuestSession(SESSION_NO, guest, 7L, TRACE_ID, NOW)).thenReturn(false);
        assertThatThrownBy(() -> service.claimSession(SESSION_NO, guest, user))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void rejectsClaimWithoutBothGuestProofAndJwtOwner() {
        ConversationOwner guest = guestOwner();
        assertThatThrownBy(() -> service.claimSession(SESSION_NO, guest, guest))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        assertThatThrownBy(() -> service.claimSession(SESSION_NO, null, new ConversationOwner(7L, null)))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        verify(repository, never()).claimGuestSession(any(), any(), any(Long.class), any(), any());
    }

    @Test
    void savesAuthenticatedFeedbackWithNormalizedValues() {
        ConversationOwner owner = new ConversationOwner(7L, null);
        RagMessageFeedback expected = new RagMessageFeedback(91L, MESSAGE_NO, 92L, 7L, 1,
                RagFeedbackReason.NOT_RELEVANT, "too broad", NOW);
        when(repository.saveOwnedFeedback(MESSAGE_NO, owner, 1, RagFeedbackReason.NOT_RELEVANT,
                "too broad", NOW)).thenReturn(expected);

        RagMessageFeedback result = service.saveFeedback("  " + MESSAGE_NO.toLowerCase() + "  ", owner,
                1, " not_relevant ", "  too broad  ");

        assertThat(result).isSameAs(expected);
        verify(repository).saveOwnedFeedback(MESSAGE_NO, owner, 1, RagFeedbackReason.NOT_RELEVANT,
                "too broad", NOW);
    }

    @Test
    void savesGuestFeedbackThroughTheSameOwnerScopedRepository() {
        ConversationOwner guest = guestOwner();
        var expected = new RagMessageFeedback(91L, MESSAGE_NO, 92L, null, -1,
                RagFeedbackReason.FACTUAL_ERROR, "incorrect", NOW);
        when(repository.saveOwnedFeedback(MESSAGE_NO, guest, -1, RagFeedbackReason.FACTUAL_ERROR,
                "incorrect", NOW)).thenReturn(expected);
        assertThat(service.saveFeedback(MESSAGE_NO, guest, -1, "FACTUAL_ERROR", " incorrect "))
                .isSameAs(expected);
    }

    @Test
    void rejectsInvalidFeedbackBeforeRepository() {
        assertValidation(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(7L, null), 0, null, null));
        assertValidation(() -> service.saveFeedback("not-a-message", new ConversationOwner(7L, null), 1, null, null));
        assertValidation(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(7L, null), 1,
                "not-supported", null));
        assertValidation(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(7L, null), 1,
                null, "contains api_key material"));
        verify(repository, never()).saveOwnedFeedback(any(), any(), any(Integer.class), any(), any(), any());
    }

    @Test
    void listsOwnedMessagesWithOneLookaheadAndValidatesLimit() {
        ConversationOwner owner = new ConversationOwner(7L, null);
        RagMessageView message = new RagMessageView(MESSAGE_NO, 0, ChatSenderType.ASSISTANT, "answer",
                ChatMessageStatus.COMPLETED, NOW, java.util.List.of(),null);
        when(repository.findOwnedMessages(SESSION_NO, owner, 21, NOW)).thenReturn(java.util.List.of(message));

        assertThat(service.listMessages("  " + SESSION_NO.toLowerCase() + " ", owner, 20))
                .containsExactly(message);
        verify(repository).findOwnedMessages(SESSION_NO, owner, 21, NOW);
        assertValidation(() -> service.listMessages(SESSION_NO, owner, 0));
        assertValidation(() -> service.listMessages(SESSION_NO, owner, 101));
        assertValidation(() -> service.listMessages("bad", owner, 20));
    }

    @Test
    void resolvesOnlyAnOwnedAssistantStreamByValidatedTraceId() {
        ConversationOwner owner = new ConversationOwner(7L, null);
        RagOwnedAssistantStream expected = new RagOwnedAssistantStream(TRACE_ID, SESSION_NO, MESSAGE_NO,
                ChatMessageStatus.STREAMING);
        when(repository.findOwnedAssistantStream(TRACE_ID, owner, NOW)).thenReturn(Optional.of(expected));

        assertThat(service.findOwnedAssistantStream(TRACE_ID.toLowerCase(), owner)).isSameAs(expected);
        verify(repository).findOwnedAssistantStream(TRACE_ID, owner, NOW);

        when(repository.findOwnedAssistantStream(TRACE_ID, owner, NOW)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findOwnedAssistantStream(TRACE_ID, owner))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        assertValidation(() -> service.findOwnedAssistantStream("bad-trace", owner));
    }

    private ConversationOwner guestOwner() {
        byte[] hash = new byte[32];
        hash[0] = 7;
        return new ConversationOwner(null, hash);
    }

    private ChatSession session(long id, ConversationOwner owner) {
        return new ChatSession(id, SESSION_NO, owner.userId(), null, "New session", "ACTIVE", NOW, NOW.plusDays(30),
                0, NOW, NOW);
    }

    private void assertValidation(org.assertj.core.api.ThrowableAssert.ThrowingCallable executable) {
        assertThatThrownBy(executable).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }
}
