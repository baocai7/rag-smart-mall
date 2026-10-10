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
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryState;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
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

    @Test
    void acceptsRetryAndReturnsRetryWait() {
        when(repository.findRetryState(88146004L)).thenReturn(
                new KnowledgeIndexJobRetryState("FAILED", 1, 3));
        when(repository.scheduleRetry(org.mockito.ArgumentMatchers.eq(88146004L),
                org.mockito.ArgumentMatchers.eq(1),
                org.mockito.ArgumentMatchers.any())).thenReturn(true);

        var result = service.retry("88146004");

        assertThat(result.jobId()).isEqualTo(88146004L);
        assertThat(result.status()).isEqualTo("RETRY_WAIT");
        assertThat(result.nextRetryAt()).isNotNull();
    }

    @Test
    void returnsDetailForAnExistingJob() {
        var expected = new KnowledgeIndexJobSummary(
                88146004L, "KB-QUERY-IT-004", 88042002L, "PARSE", "FAILED",
                20, 1, 3, "DOCUMENT_PARSE_FAILED", "Unable to parse document",
                null, null, null, null);
        when(repository.findDetail(88146004L)).thenReturn(expected);

        assertThat(service.detail("88146004")).isEqualTo(expected);
    }

    @Test
    void rejectsDetailWhenJobDoesNotExist() {
        when(repository.findDetail(88146004L)).thenReturn(null);

        assertThatThrownBy(() -> service.detail("88146004"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Test
    void rejectsRetryWhenDatabaseCasDoesNotMatch() {
        when(repository.findRetryState(88146004L)).thenReturn(
                new KnowledgeIndexJobRetryState("FAILED", 1, 3));
        when(repository.scheduleRetry(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any())).thenReturn(false);

        assertThatThrownBy(() -> service.retry("88146004"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }
}
