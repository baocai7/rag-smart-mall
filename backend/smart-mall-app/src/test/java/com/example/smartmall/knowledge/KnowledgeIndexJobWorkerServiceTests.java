package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeIndexJobWorkerService;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobWorkerServiceTests {

    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    private final KnowledgeIndexJobWorkerService service =
            new KnowledgeIndexJobWorkerService(repository);

    @Test
    void claimsWithNormalizedWorkerAndBoundedLimit() {
        when(repository.claimBatch(eq("worker-a"), eq(2), any(), any()))
                .thenReturn(List.of(new KnowledgeIndexJobClaim(7L, "KB-7", 8L,
                        KnowledgeIndexStage.PARSE, 0, null)));

        assertThat(service.claim(" worker-a ", 2)).hasSize(1);
        verify(repository).claimBatch(eq("worker-a"), eq(2), any(), any());
    }

    @Test
    void rejectsInvalidWorkerAndBatchBeforeRepositoryCall() {
        assertThatThrownBy(() -> service.claim(" ", 1))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> service.claim("worker-a", 101))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsHeartbeatWhenLeaseWasLost() {
        when(repository.heartbeat(eq(7L), eq("worker-a"), any(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.heartbeat(7L, "worker-a"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }
}
