package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.indexing.KnowledgeVersionIndexVerificationPort;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KnowledgeVersionPublicationServiceTests {
    final KnowledgeVersionLifecycleRepository repository = mock(KnowledgeVersionLifecycleRepository.class);
    final KnowledgeVersionIndexVerificationPort verification = mock(KnowledgeVersionIndexVerificationPort.class);
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("R6"), Set.of("knowledge:manage"));
    final KnowledgeVersionPublicationService service = new KnowledgeVersionPublicationService(repository, verification,
            Clock.fixed(Instant.parse("2026-10-19T05:00:00Z"), ZoneOffset.UTC), new TraceIdGenerator());

    @BeforeEach void currentAuthority() { when(repository.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN"); }

    @Test
    void validatesEsBeforeAtomicActivation() {
        var candidate = candidate("INDEXING", 1);
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate));
        when(verification.verify(eq("3"), eq("2"), eq(1), anyList())).thenReturn(true);
        service.publish(2, 4, actor, false, consent(2,4,"PUBLISH"));
        var order = inOrder(verification, repository);
        order.verify(verification).verify(eq("3"), eq("2"), eq(1), anyList());
        order.verify(repository).activate(eq(candidate), eq(4), eq(7L), anyString(), eq(false), any(), eq(consent(2,4,"PUBLISH")));
    }

    @Test
    void incompleteOrUnfinishedIndexCannotReachEsOrActivation() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 0)));
        assertCode(() -> service.publish(2, 4, actor, false, consent(2,4,"PUBLISH")), ErrorCode.STATE_CONFLICT);
        verifyNoInteractions(verification);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }

    @Test
    void staleSourceVersionStopsBeforeEsRequest() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        assertCode(() -> service.publish(2, 3, actor, false, consent(2,3,"PUBLISH")), ErrorCode.STATE_CONFLICT);
        verifyNoInteractions(verification);
    }

    @Test
    void invalidReadBackCannotActivate() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        when(verification.verify(anyString(), anyString(), anyInt(), anyList())).thenReturn(false);
        assertCode(() -> service.publish(2, 4, actor, false, consent(2,4,"PUBLISH")), ErrorCode.STATE_CONFLICT);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }

    @Test
    void esFailureIsUnavailableWithoutLeakingProviderDetails() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        when(verification.verify(anyString(), anyString(), anyInt(), anyList()))
                .thenThrow(new IllegalStateException("sensitive upstream response"));
        assertThatThrownBy(() -> service.publish(2, 4, actor, false, consent(2,4,"PUBLISH"))).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("sensitive").hasNoCause();
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }

    @Test
    void rollbackRequiresPreviouslyDisabledVerifiedVersion() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("DISABLED", 1)));
        when(verification.verify(anyString(), anyString(), anyInt(), anyList())).thenReturn(true);
        service.publish(2, 4, actor, true, consent(2,4,"ROLLBACK"));
        verify(repository).activate(any(), eq(4), eq(7L), anyString(), eq(true), any(), eq(consent(2,4,"ROLLBACK")));
    }

    @Test
    void disablingDoesNotDependOnEsAvailability() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("ACTIVE", 1)));
        service.disable(2, 4, actor, consent(2,4,"DISABLE"));
        verify(repository).disable(eq(2L), eq(4), eq(7L), anyString(), any(), eq(consent(2,4,"DISABLE")));
        verifyNoInteractions(verification);
    }

    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    void cachedPrincipalCannotReplaceCurrentPublicationAuthority(String operation) {
        when(repository.currentPublisherRole(7)).thenReturn(null);
        assertCode(() -> act(operation,actor),ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(verification);
        verify(repository,never()).findPublication(anyLong());
    }

    @Test void missingActorRequiresAuthentication() {
        assertCode(() -> act("publish",null),ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(verification);
    }

    @Test void authorizationDatabaseFailureIsSanitized() {
        when(repository.currentPublisherRole(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL details"));
        assertThatThrownBy(() -> act("publish",actor)).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private").hasNoCause();
    }

    @ParameterizedTest @ValueSource(strings={"publish","disable"})
    void finalTransactionFailuresAreSanitized(String operation) {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING",1)));
        when(verification.verify(anyString(),anyString(),anyInt(),anyList())).thenReturn(true);
        var failure=new org.springframework.dao.DataAccessResourceFailureException("private audit SQL");
        when(repository.activate(any(),anyInt(),anyLong(),anyString(),anyBoolean(),any(),any())).thenThrow(failure);
        when(repository.disable(anyLong(),anyInt(),anyLong(),anyString(),any(),any())).thenThrow(failure);
        assertThatThrownBy(() -> act(operation,actor)).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private").hasNoCause();
    }

    @Test void rejectsSourceVersionThatCannotBeIncrementedWithinSupportedRange() {
        assertCode(() -> service.publish(2,Integer.MAX_VALUE,actor,false,null),ErrorCode.VALIDATION_FAILED);
        assertCode(() -> service.disable(2,Integer.MAX_VALUE,actor,null),ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(verification);
    }

    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    void missingConfirmationCannotReachAuthorityOrStorage(String action){
        if(action.equals("disable"))assertCode(()->service.disable(2,4,actor,null),ErrorCode.VALIDATION_FAILED);
        else assertCode(()->service.publish(2,4,actor,action.equals("rollback"),null),ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(verification);verify(repository,never()).currentPublisherRole(anyLong());
    }
    @ParameterizedTest @ValueSource(strings={"target","version","operation"})
    void validConsentForDifferentRequestCannotBeReused(String mismatch){
        var confirmation=consent(mismatch.equals("target")?3:2,mismatch.equals("version")?5:4,mismatch.equals("operation")?"ROLLBACK":"PUBLISH");
        assertCode(()->service.publish(2,4,actor,false,confirmation),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(verification);verify(repository,never()).currentPublisherRole(anyLong());
    }
    @Test void invalidPublishVersionIdIsRejectedBeforeAuthorization() {
        assertCode(() -> service.publish(0, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).currentPublisherRole(anyLong());
        verify(repository, never()).findPublication(anyLong());
    }
    @Test void missingPublishThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        assertCode(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(verification);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    @Test void missingRollbackThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        assertCode(() -> service.publish(2, 4, actor, true, consent(2, 4, "ROLLBACK")), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(verification);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    @Test void foundPublishThenCurrentGrantRevocationWithholdsEs() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.of(candidate("INDEXING", 1)); });
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        assertCode(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(verification);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    @Test void missingPublishWhenStillAuthorizedIsNotFound() {
        when(repository.findPublication(2)).thenReturn(Optional.empty());
        assertCode(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.RESOURCE_NOT_FOUND);
        verifyNoInteractions(verification);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    @Test void missingRollbackWhenStillAuthorizedIsNotFound() {
        when(repository.findPublication(2)).thenReturn(Optional.empty());
        assertCode(() -> service.publish(2, 4, actor, true, consent(2, 4, "ROLLBACK")), ErrorCode.RESOURCE_NOT_FOUND);
        verifyNoInteractions(verification);
    }
    @Test void publishLookupFailureIsSanitized() {
        when(repository.findPublication(2)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH"))).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private");
        verifyNoInteractions(verification);
    }
    @Test void invalidDisableVersionIdIsRejectedBeforeAuthorization() {
        assertCode(() -> service.disable(0, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).currentPublisherRole(anyLong());
        verify(repository, never()).findPublication(anyLong());
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    @Test void missingDisableThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        assertCode(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(verification);
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    @Test void foundDisableThenCurrentGrantRevocationWithholdsWrite() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.of(candidate("ACTIVE", 1)); });
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        assertCode(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(verification);
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    @Test void missingDisableWhenStillAuthorizedIsNotFound() {
        when(repository.findPublication(2)).thenReturn(Optional.empty());
        assertCode(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.RESOURCE_NOT_FOUND);
        verifyNoInteractions(verification);
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    @Test void foundDisableWhenStillAuthorizedReachesRepository() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("ACTIVE", 1)));
        service.disable(2, 4, actor, consent(2, 4, "DISABLE"));
        verify(repository).disable(eq(2L), eq(4), eq(7L), anyString(), any(), eq(consent(2, 4, "DISABLE")));
        verifyNoInteractions(verification);
    }
    @Test void disableLookupFailureIsSanitized() {
        when(repository.findPublication(2)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE"))).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private");
        verifyNoInteractions(verification);
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    @Test void foundDisableThenAuthorizationLookupFailureIsSanitized() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.of(candidate("ACTIVE", 1)); });
        when(repository.currentPublisherRole(7)).thenAnswer(i -> {
            if (after.get()) throw new org.springframework.dao.DataAccessResourceFailureException("private SQL");
            return "PLATFORM_ADMIN";
        });
        assertThatThrownBy(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE"))).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private");
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }

    private KnowledgeVersionActionConsent consent(long id,int sourceVersion,String action){var op=KnowledgeVersionActionConsent.Operation.valueOf(action);return new KnowledgeVersionActionConsent(id,sourceVersion,op,op.text(id,sourceVersion),op==KnowledgeVersionActionConsent.Operation.ROLLBACK?"Synthetic verified rollback":null);}
    private void act(String operation,CurrentPrincipal principal) {
        if(operation.equals("disable"))service.disable(2,4,principal,consent(2,4,"DISABLE"));
        else service.publish(2,4,principal,operation.equals("rollback"),consent(2,4,operation.toUpperCase(Locale.ROOT)));
    }

    private static KnowledgeVersionPublication candidate(String status, int indexVersion) {
        return new KnowledgeVersionPublication(2, 3, 4, status, "ENABLED", indexVersion, 1,
                List.of(new KnowledgeIndexedChunk(1, 1, 1, 4, "a".repeat(64), "2:1")));
    }

    private void assertCode(Runnable work, ErrorCode code) {
        assertThatThrownBy(work::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
