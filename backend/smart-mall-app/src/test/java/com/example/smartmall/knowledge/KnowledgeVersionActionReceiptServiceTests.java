package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.knowledge.application.KnowledgeVersionActionReceiptService;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.TransactionSystemException;

class KnowledgeVersionActionReceiptServiceTests {
    final KnowledgeVersionLifecycleRepository publishers = mock(KnowledgeVersionLifecycleRepository.class);
    final KnowledgeVersionActionReceiptRepository receipts = mock(KnowledgeVersionActionReceiptRepository.class);
    final KnowledgeVersionActionReceiptService service = new KnowledgeVersionActionReceiptService(publishers, receipts);
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN"), Set.of("knowledge:manage"));
    final KnowledgeVersionActionConsent consent = new KnowledgeVersionActionConsent(2, 4,
            KnowledgeVersionActionConsent.Operation.DISABLE, "DISABLE_KNOWLEDGE_VERSION:2:4", null);

    @Test void observeUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository.class
                .getMethod("observe", long.class, KnowledgeVersionActionConsent.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test void missingActorStopsBeforeAnyRead() {
        code(() -> service.observe(null, consent), ErrorCode.UNAUTHORIZED);
        code(() -> service.observe(new CurrentPrincipal(0, Set.of(), Set.of()), consent), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(publishers, receipts);
    }
    @Test void missingConsentStopsBeforeAnyRead() {
        code(() -> service.observe(actor, null), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(publishers, receipts);
    }
    @Test void cachedPrincipalCannotReplaceCurrentPublicationGrant() {
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(receipts);
    }
    @Test void rechecksCurrentAuthorityAfterReadingWithoutChangingObservation() {
        when(publishers.currentPublisherRole(7)).thenReturn("PRODUCT_OPERATOR", "PLATFORM_ADMIN");
        var observed = new KnowledgeVersionActionObservation("UNCONFIRMED", null, "ACTIVE", 4);
        when(receipts.observe(7, consent)).thenReturn(observed);
        assertThat(service.observe(actor, consent)).isSameAs(observed);
        var order = inOrder(publishers, receipts);
        order.verify(publishers).currentPublisherRole(7);
        order.verify(receipts).observe(7, consent);
        order.verify(publishers).currentPublisherRole(7);
        verifyNoMoreInteractions(publishers, receipts);
    }
    @Test void revocationAfterReadingWithholdsReceipt() {
        when(publishers.currentPublisherRole(7)).thenReturn("PRODUCT_OPERATOR", null);
        when(receipts.observe(7, consent)).thenReturn(new KnowledgeVersionActionObservation("COMMITTED", null, "DISABLED", 5));
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
    }
    @Test void databaseOutageNeverBecomesUnconfirmed() {
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        when(receipts.observe(7, consent)).thenThrow(new DataAccessResourceFailureException("synthetic private JDBC detail"));
        code(() -> service.observe(actor, consent), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void finalAuthorizationOutageWithholdsReceipt() {
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN").thenThrow(new TransactionSystemException("synthetic connection"));
        code(() -> service.observe(actor, consent), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void missingObserveThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(receipts.observe(7, consent)).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        });
        when(publishers.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
    }
    @Test void missingObserveWhenStillAuthorizedIsNotFound() {
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        when(receipts.observe(7, consent)).thenThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."));
        code(() -> service.observe(actor, consent), ErrorCode.RESOURCE_NOT_FOUND);
    }
    @Test void missingObserveKeepsOriginalNotFoundMessage() {
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        when(receipts.observe(7, consent)).thenThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."));
        assertThatThrownBy(() -> service.observe(actor, consent)).isInstanceOf(ApiException.class)
                .hasMessage("Knowledge version was not found.");
    }
    @Test void missingObserveThenAuthorizationLookupFailureIsUnavailable() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(receipts.observe(7, consent)).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        });
        when(publishers.currentPublisherRole(7)).thenAnswer(i -> {
            if (after.get()) throw new DataAccessResourceFailureException("synthetic private JDBC detail");
            return "PLATFORM_ADMIN";
        });
        code(() -> service.observe(actor, consent), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void inconsistentObserveIsNotConvertedToNotFound() {
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        when(receipts.observe(7, consent)).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge action result is inconsistent."));
        code(() -> service.observe(actor, consent), ErrorCode.STATE_CONFLICT);
        verify(publishers, times(1)).currentPublisherRole(7);
    }
    @Test void foundObserveWhenStillAuthorizedReturnsObservation() {
        var observed = new KnowledgeVersionActionObservation("UNCONFIRMED", null, "ACTIVE", 4);
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        when(receipts.observe(7, consent)).thenReturn(observed);
        assertThat(service.observe(actor, consent)).isSameAs(observed);
    }
    @Test void missingObserveDoesNotReadTwiceWhenRevoked() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(receipts.observe(7, consent)).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        });
        when(publishers.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
        verify(receipts, times(1)).observe(7, consent);
    }
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable work, ErrorCode code) {
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(failure -> {
            assertThat(((ApiException) failure).errorCode()).isEqualTo(code);
            assertThat(failure.getMessage()).doesNotContain("synthetic", "JDBC");
        });
    }
}
