package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeIndexJobStageService;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStageException;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobStageServiceTests {

    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    private final KnowledgeIndexJobStageService service = new KnowledgeIndexJobStageService(repository);

    @Test
    void advancesOneStageWithCompareAndSet() {
        when(repository.advanceStage(eq(88146004L), eq("worker-a"),
                eq(KnowledgeIndexStage.PENDING), eq(KnowledgeIndexStage.PARSE), eq(15),
                org.mockito.ArgumentMatchers.any())).thenReturn(true);

        assertThat(service.advance(88146004L, "worker-a", KnowledgeIndexStage.PENDING,
                KnowledgeIndexStage.PARSE, 15)).isEqualTo(KnowledgeIndexStage.PARSE);
        verify(repository).advanceStage(eq(88146004L), eq("worker-a"),
                eq(KnowledgeIndexStage.PENDING), eq(KnowledgeIndexStage.PARSE), eq(15),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsSkippedStageBeforeWriting() {
        assertThatThrownBy(() -> service.advance(88146004L, "worker-a", KnowledgeIndexStage.PARSE,
                KnowledgeIndexStage.EMBED, 35))
                .isInstanceOf(KnowledgeIndexStageException.class);
    }

    @Test
    void reportsCompareAndSetConflict() {
        when(repository.advanceStage(eq(88146004L), eq("worker-a"),
                eq(KnowledgeIndexStage.PENDING), eq(KnowledgeIndexStage.PARSE), eq(15),
                org.mockito.ArgumentMatchers.any())).thenReturn(false);

        assertThatThrownBy(() -> service.advance(88146004L, "worker-a", KnowledgeIndexStage.PENDING,
                KnowledgeIndexStage.PARSE, 15))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    @Test
    void rejectsInvalidProgressBeforeWriting() {
        assertThatThrownBy(() -> service.advance(88146004L, "worker-a", KnowledgeIndexStage.PENDING,
                KnowledgeIndexStage.PARSE, 101))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
