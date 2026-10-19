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

class KnowledgeVersionPublicationServiceTests {
    final KnowledgeVersionLifecycleRepository repository = mock(KnowledgeVersionLifecycleRepository.class);
    final KnowledgeVersionIndexVerificationPort verification = mock(KnowledgeVersionIndexVerificationPort.class);
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("R6"), Set.of("knowledge:manage"));
    final KnowledgeVersionPublicationService service = new KnowledgeVersionPublicationService(repository, verification,
            Clock.fixed(Instant.parse("2026-10-19T05:00:00Z"), ZoneOffset.UTC), new TraceIdGenerator());

    @Test
    void validatesEsBeforeAtomicActivation() {
        var candidate = candidate("INDEXING", 1);
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate));
        when(verification.verify(eq("3"), eq("2"), eq(1), anyList())).thenReturn(true);
        service.publish(2, 4, actor, false);
        var order = inOrder(verification, repository);
        order.verify(verification).verify(eq("3"), eq("2"), eq(1), anyList());
        order.verify(repository).activate(eq(candidate), eq(4), eq(7L), eq("R6"), anyString(), eq(false), any());
    }

    @Test
    void incompleteOrUnfinishedIndexCannotReachEsOrActivation() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 0)));
        assertCode(() -> service.publish(2, 4, actor, false), ErrorCode.STATE_CONFLICT);
        verifyNoInteractions(verification);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyString(), anyBoolean(), any());
    }

    @Test
    void staleSourceVersionStopsBeforeEsRequest() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        assertCode(() -> service.publish(2, 3, actor, false), ErrorCode.STATE_CONFLICT);
        verifyNoInteractions(verification);
    }

    @Test
    void invalidReadBackCannotActivate() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        when(verification.verify(anyString(), anyString(), anyInt(), anyList())).thenReturn(false);
        assertCode(() -> service.publish(2, 4, actor, false), ErrorCode.STATE_CONFLICT);
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyString(), anyBoolean(), any());
    }

    @Test
    void esFailureIsUnavailableWithoutLeakingProviderDetails() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        when(verification.verify(anyString(), anyString(), anyInt(), anyList()))
                .thenThrow(new IllegalStateException("sensitive upstream response"));
        assertThatThrownBy(() -> service.publish(2, 4, actor, false)).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("sensitive").hasNoCause();
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyString(), anyBoolean(), any());
    }

    @Test
    void rollbackRequiresPreviouslyDisabledVerifiedVersion() {
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("DISABLED", 1)));
        when(verification.verify(anyString(), anyString(), anyInt(), anyList())).thenReturn(true);
        service.publish(2, 4, actor, true);
        verify(repository).activate(any(), eq(4), eq(7L), eq("R6"), anyString(), eq(true), any());
    }

    @Test
    void disablingDoesNotDependOnEsAvailability() {
        service.disable(2, 4, actor);
        verify(repository).disable(eq(2L), eq(4), eq(7L), eq("R6"), anyString(), any());
        verifyNoInteractions(verification);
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
