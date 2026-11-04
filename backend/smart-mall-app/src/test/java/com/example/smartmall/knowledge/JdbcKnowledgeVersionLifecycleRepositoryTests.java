package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
import com.example.smartmall.knowledge.domain.KnowledgeVersionPublication;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionLifecycleRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcKnowledgeVersionLifecycleRepositoryTests {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final JdbcKnowledgeVersionLifecycleRepository repository = spy(new JdbcKnowledgeVersionLifecycleRepository(jdbc));
    final LocalDateTime now = LocalDateTime.parse("2026-11-02T01:00:00");
    final KnowledgeVersionActionConsent consent = consent(9, 0);

    @BeforeEach void granted() { doReturn("PLATFORM_ADMIN").when(repository).currentPublisherRole(7L); }

    @Test void missingDisableThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        org.mockito.Mockito.doAnswer(i -> { after.set(true); return Optional.empty(); }).when(repository).findPublication(9L);
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.ACCESS_DENIED);
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    @Test void missingDisableWhenStillAuthorizedIsNotFound() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    @Test void missingDisableKeepsOriginalNotFoundMessage() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        assertThatThrownBy(() -> repository.disable(9, 0, 7, "trace", now, consent))
                .isInstanceOf(ApiException.class).hasMessage("Knowledge version was not found.");
    }

    @Test void actorWithoutCurrentGrantIsDeniedBeforeFind() {
        doReturn(null).when(repository).currentPublisherRole(7L);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findPublication(9L);
    }

    @Test void invalidConsentIsRejectedBeforePublisher() {
        var other = consent(8, 0);
        expect(() -> repository.disable(9, 0, 7, "trace", now, other), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).currentPublisherRole(7L);
        verify(repository, never()).findPublication(9L);
    }

    @Test void missingDisableRechecksTheSameActor() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, times(2)).currentPublisherRole(7L);
        verify(repository, never()).currentPublisherRole(8L);
    }

    @Test void missingDisableDoesNotTouchJdbcWrites() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    @Test void missingActivateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        org.mockito.Mockito.doAnswer(i -> { after.set(true); return Optional.empty(); }).when(repository).findPublication(9L);
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.ACCESS_DENIED);
        verify(repository, times(2)).currentPublisherRole(7L);
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    @Test void missingActivateWhenStillAuthorizedIsNotFound() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    @Test void missingActivateKeepsOriginalNotFoundMessage() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        assertThatThrownBy(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()))
                .isInstanceOf(ApiException.class).hasMessage("Knowledge version was not found.");
    }

    @Test void missingActivateActorWithoutCurrentGrantIsDeniedBeforeFind() {
        doReturn(null).when(repository).currentPublisherRole(7L);
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findPublication(9L);
    }

    @Test void invalidActivateConsentIsRejectedBeforePublisher() {
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, consent), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).currentPublisherRole(7L);
        verify(repository, never()).findPublication(9L);
    }

    @Test void missingActivateRechecksTheSameActor() {
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, times(2)).currentPublisherRole(7L);
        verify(repository, never()).currentPublisherRole(8L);
    }

    @Test void missingRollbackActivateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        org.mockito.Mockito.doAnswer(i -> { after.set(true); return Optional.empty(); }).when(repository).findPublication(9L);
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        expect(() -> repository.activate(verified(), 0, 7, "trace", true, now, rollbackConsent()), ErrorCode.ACCESS_DENIED);
        verify(repository, times(2)).currentPublisherRole(7L);
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    @Test void missingSourceLockThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        missingSourceQuery(() -> { after.set(true); return java.util.List.of(); });
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.ACCESS_DENIED);
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    @Test void missingSourceLockWhenStillAuthorizedIsNotFound() {
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        missingSourceQuery(java.util.List::of);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    @Test void missingSourceLockKeepsOriginalNotFoundMessage() {
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        missingSourceQuery(java.util.List::of);
        assertThatThrownBy(() -> repository.disable(9, 0, 7, "trace", now, consent))
                .isInstanceOf(ApiException.class).hasMessage("Knowledge version was not found.");
    }

    @Test void missingSourceLockRechecksTheSameActor() {
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        missingSourceQuery(java.util.List::of);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, times(2)).currentPublisherRole(7L);
        verify(repository, never()).currentPublisherRole(8L);
    }

    @Test void missingSourceLockDoesNotWrite() {
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        missingSourceQuery(java.util.List::of);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        org.mockito.Mockito.verify(jdbc, never()).update(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(Object[].class));
    }

    @Test void missingActivateSourceLockThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        doReturn(Optional.of(verified())).when(repository).findPublication(9L);
        missingSourceQuery(() -> { after.set(true); return java.util.List.of(); });
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.ACCESS_DENIED);
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    @Test void missingSourceLockQueriesFoundSourceId() {
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        missingSourceQuery(java.util.List::of);
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        org.mockito.Mockito.verify(jdbc).query(org.mockito.ArgumentMatchers.contains("FOR UPDATE"),
                org.mockito.ArgumentMatchers.any(org.springframework.jdbc.core.RowMapper.class),
                org.mockito.ArgumentMatchers.eq(3L));
    }

    KnowledgeVersionActionConsent consent(long id, int sourceVersion) {
        var op = KnowledgeVersionActionConsent.Operation.DISABLE;
        return new KnowledgeVersionActionConsent(id, sourceVersion, op, op.text(id, sourceVersion), null);
    }
    KnowledgeVersionActionConsent publishConsent() {
        var op = KnowledgeVersionActionConsent.Operation.PUBLISH;
        return new KnowledgeVersionActionConsent(9, 0, op, op.text(9, 0), null);
    }
    KnowledgeVersionActionConsent rollbackConsent() {
        var op = KnowledgeVersionActionConsent.Operation.ROLLBACK;
        return new KnowledgeVersionActionConsent(9, 0, op, op.text(9, 0), "Synthetic verified rollback");
    }
    @Test void activateUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = JdbcKnowledgeVersionLifecycleRepository.class.getMethod(
                "activate", KnowledgeVersionPublication.class, int.class, long.class,
                String.class, boolean.class, LocalDateTime.class, KnowledgeVersionActionConsent.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test void disableUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = JdbcKnowledgeVersionLifecycleRepository.class.getMethod(
                "disable", long.class, int.class, long.class, String.class,
                LocalDateTime.class, KnowledgeVersionActionConsent.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    KnowledgeVersionPublication verified() {
        return new KnowledgeVersionPublication(9, 3, 0, "INDEXING", "ENABLED", 1, 1,
                java.util.List.of(new KnowledgeIndexedChunk(1, 1, 1, 4, "a".repeat(64), "9:1")));
    }
    KnowledgeVersionPublication active() {
        return new KnowledgeVersionPublication(9, 3, 0, "ACTIVE", "ENABLED", 1, 0, java.util.List.of());
    }
    @SuppressWarnings("unchecked")
    void missingSourceQuery(java.util.function.Supplier<java.util.List<?>> rows) {
        org.mockito.Mockito.when(jdbc.query(org.mockito.ArgumentMatchers.contains("FOR UPDATE"),
                org.mockito.ArgumentMatchers.any(org.springframework.jdbc.core.RowMapper.class),
                org.mockito.ArgumentMatchers.eq(3L))).thenAnswer(i -> rows.get());
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
