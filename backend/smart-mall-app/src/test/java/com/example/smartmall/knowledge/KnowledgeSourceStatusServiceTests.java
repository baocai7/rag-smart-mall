package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeSourceWriteService;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;

class KnowledgeSourceStatusServiceTests {

    private final KnowledgeSourceWriteRepository repository = mock(KnowledgeSourceWriteRepository.class);
    private final KnowledgeSourceWriteService service = new KnowledgeSourceWriteService(repository);

    @Test
    void togglesStatusWithOptimisticVersion() {
        KnowledgeSourceSummary current = source("ENABLED", 4);
        KnowledgeSourceSummary updated = source("DISABLED", 5);
        when(repository.findById(12L)).thenReturn(current, updated);
        when(repository.updateStatus(12L, "DISABLED", 4)).thenReturn(true);

        assertThat(service.updateStatus(12L, "disabled", 4)).isSameAs(updated);
        verify(repository).updateStatus(12L, "DISABLED", 4);
        verify(repository).failUnfinishedIndexJobs(eq(12L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsSameStatusAndInvalidStatusBeforeWriting() {
        when(repository.findById(12L)).thenReturn(source("ENABLED", 4));

        assertThatThrownBy(() -> service.updateStatus(12L, "enabled", 4))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        assertThatThrownBy(() -> service.updateStatus(12L, "ARCHIVED", 4))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void rejectsStaleVersion() {
        when(repository.findById(12L)).thenReturn(source("ENABLED", 5));

        assertThatThrownBy(() -> service.updateStatus(12L, "DISABLED", 4))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    private KnowledgeSourceSummary source(String status, int version) {
        return new KnowledgeSourceSummary(12L, "DOCS", null, "MANUAL", "Docs", null,
                status, version, 0L, null, null);
    }
}
