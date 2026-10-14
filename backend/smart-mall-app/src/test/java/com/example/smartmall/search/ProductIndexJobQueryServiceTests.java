package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.ProductIndexJobQueryService;
import com.example.smartmall.search.domain.ProductIndexJobPage;
import com.example.smartmall.search.domain.ProductIndexJobQuery;
import com.example.smartmall.search.domain.ProductIndexJobRepository;
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.assertj.core.api.ThrowableAssert;

class ProductIndexJobQueryServiceTests {

    private final ProductIndexJobRepository repository = mock(ProductIndexJobRepository.class);
    private ProductIndexJobQueryService service;

    @BeforeEach
    void setUp() {
        service = new ProductIndexJobQueryService(repository);
        when(repository.findPage(any())).thenReturn(new ProductIndexJobPage(List.of(), 0, 1, 20));
    }

    @Test
    void normalizesFiltersAndAppliesSafePaginationDefaults() {
        service.list("88142002", " product_upsert ", " failed ", " write_es ", null, null);

        verify(repository).findPage(new ProductIndexJobQuery(
                88142002L, "PRODUCT_UPSERT", "FAILED", "WRITE_ES", 1, 20));
    }

    @Test
    void acceptsExplicitPaginationWithinBounds() {
        service.list(null, null, null, null, "3", "100");

        verify(repository).findPage(new ProductIndexJobQuery(null, null, null, null, 3, 100));
    }

    @Test
    void rejectsInvalidFiltersIdsAndPagination() {
        assertValidation(() -> service.list(null, "KNOWLEDGE_INDEX", null, null, null, null));
        assertValidation(() -> service.list(null, null, "INDEXING", null, null, null));
        assertValidation(() -> service.list(null, null, null, "UNKNOWN", null, null));
        assertValidation(() -> service.list(null, null, null, null, "0", null));
        assertValidation(() -> service.list(null, null, null, null, null, "101"));
        assertValidation(() -> service.list("not-a-number", null, null, null, null, null));
        assertValidation(() -> service.list("9223372036854775808", null, null, null, null, null));
        assertValidation(() -> service.detail("0"));
        assertValidation(() -> service.detail("18446744073709551615"));
        assertValidation(() -> service.detail(null));
    }

    @Test
    void retriesOnlyFailedProductJobWithDeadOutboxAndRemainingBudget() {
        when(repository.findRetryState(88146004L)).thenReturn(
                new ProductIndexJobRetryState("FAILED", 1, 3, "DEAD"));
        when(repository.scheduleRetry(eq(88146004L), eq(1), any())).thenReturn(true);

        var result = service.retry("88146004");

        assertThat(result.jobId()).isEqualTo(88146004L);
        assertThat(result.status()).isEqualTo("RETRY_WAIT");
        assertThat(result.nextRetryAt()).isNotNull();
        verify(repository).scheduleRetry(eq(88146004L), eq(1), any());
    }

    @Test
    void rejectsRetryWhenStateIsNotEligible() {
        for (ProductIndexJobRetryState state : List.of(
                new ProductIndexJobRetryState("RUNNING", 1, 3, "DEAD"),
                new ProductIndexJobRetryState("FAILED", 1, 3, "RETRY_WAIT"),
                new ProductIndexJobRetryState("FAILED", 3, 3, "DEAD"))) {
            when(repository.findRetryState(88146004L)).thenReturn(state);

            assertThatThrownBy(() -> service.retry("88146004"))
                    .isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            .isEqualTo(ErrorCode.STATE_CONFLICT));
        }
        verify(repository, org.mockito.Mockito.never()).scheduleRetry(anyLong(), anyInt(), any());
    }

    @Test
    void mapsDatabaseCasMissToStateConflict() {
        when(repository.findRetryState(88146004L)).thenReturn(
                new ProductIndexJobRetryState("FAILED", 1, 3, "DEAD"));
        when(repository.scheduleRetry(eq(88146004L), eq(1), any())).thenReturn(false);

        assertThatThrownBy(() -> service.retry("88146004"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    @Test
    void rejectsMissingDetailWithoutLeakingRepositoryErrors() {
        when(repository.findDetail(88146004L)).thenReturn(null);

        assertThatThrownBy(() -> service.detail("88146004"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private void assertValidation(ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
