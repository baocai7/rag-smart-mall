package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeIndexJobQueryService;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobQueryServiceTests {

    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    private KnowledgeIndexJobQueryService service;

    @BeforeEach
    void setUp() {
        service = new KnowledgeIndexJobQueryService(repository);
        when(repository.findPage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new KnowledgeIndexJobPage(List.of(), 0, 1, 20));
    }

    @Test
    void normalizesSupportedFiltersAndUsesBoundedDefaults() {
        service.list("88142002", " retry_wait ", "write_es", null, "50");

        verify(repository).findPage(new KnowledgeIndexJobQuery(
                88142002L, "RETRY_WAIT", "WRITE_ES", 1, 50));
    }

    @Test
    void rejectsUnknownStatusStageAndOutOfRangePageSize() {
        assertThatThrownBy(() -> service.list(null, "UNKNOWN", null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> service.list(null, null, "INDEXING", null, null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(null, null, null, "0", null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(null, null, null, null, "101"))
                .isInstanceOf(ApiException.class);
    }
}
