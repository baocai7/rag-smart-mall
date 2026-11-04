package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.search.application.ProductIndexJobQueryService;
import com.example.smartmall.search.domain.ProductIndexJobPage;
import com.example.smartmall.search.domain.ProductIndexJobQuery;
import com.example.smartmall.search.domain.ProductIndexJobRepository;
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
import com.example.smartmall.search.domain.ProductIndexJobSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;
import java.util.Optional;
import java.util.Set;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.assertj.core.api.ThrowableAssert;

class ProductIndexJobQueryServiceTests {

    private final ProductIndexJobRepository repository = mock(ProductIndexJobRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final Instant now = Instant.parse("2026-10-28T09:00:00Z");
    private ProductIndexJobQueryService service;

    @BeforeEach
    void setUp() {
        service = new ProductIndexJobQueryService(repository,principals,new TraceIdGenerator(),Clock.fixed(now,ZoneOffset.UTC));
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.findPage(any())).thenReturn(new ProductIndexJobPage(List.of(), 0, 1, 20));
    }

    @Test
    void retryUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductIndexJobQueryService.class.getMethod("retry", String.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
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
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findPage(any());
        verify(repository, never()).findDetail(anyLong());
    }

    @Test void invalidJobTypeIsRejectedBeforeAuthorization() {
        invalidList(null, "KNOWLEDGE_INDEX", null, null, null, null);
    }
    @Test void invalidStatusIsRejectedBeforeAuthorization() {
        invalidList(null, null, "INDEXING", null, null, null);
    }
    @Test void invalidStageIsRejectedBeforeAuthorization() {
        invalidList(null, null, null, "UNKNOWN", null, null);
    }
    @Test void invalidPageIsRejectedBeforeAuthorization() {
        invalidList(null, null, null, null, "0", null);
    }
    @Test void invalidSizeIsRejectedBeforeAuthorization() {
        invalidList(null, null, null, null, null, "101");
    }
    @Test void invalidProductIdIsRejectedBeforeAuthorization() {
        invalidList("0", null, null, null, null, null);
    }
    @Test void invalidJobIdIsRejectedBeforeAuthorization() {
        assertValidation(() -> service.detail("0"));
        assertValidation(() -> service.retry("0"));
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findDetail(anyLong());
        verify(repository, never()).findRetryState(anyLong());
    }
    private void invalidList(String productId, String jobType, String status, String stage, String page, String size) {
        assertValidation(() -> service.list(productId, jobType, status, stage, page, size));
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findPage(any());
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
        assertThat(result.nextRetryAt()).isEqualTo(LocalDateTime.ofInstant(now,ZoneOffset.UTC).plusSeconds(60));
        verify(repository).scheduleRetry(eq(88146004L), eq(1), any());
        verify(repository).auditRetry(eq(7L),org.mockito.ArgumentMatchers.matches("[0-9A-HJKMNP-TV-Z]{26}"),eq(88146004L),eq(2),eq(result.nextRetryAt()));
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

    @Test void absentAuthenticationStopsBeforeRepositoryAccess() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(()->service.retry("88146004"),ErrorCode.UNAUTHORIZED);
        verify(repository,org.mockito.Mockito.never()).findRetryState(anyLong());
    }
    @Test void currentDatabaseRevocationStopsAllThreeActionsDespiteSignedClaims() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.ACCESS_DENIED);
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
        assertCode(()->service.retry("88146004"),ErrorCode.ACCESS_DENIED);
        verify(repository,org.mockito.Mockito.never()).findRetryState(anyLong());
    }
    @Test void missingRetryTargetMatchesDocumentedNotFound() {
        assertCode(()->service.retry("88146004"),ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository,org.mockito.Mockito.never()).auditRetry(anyLong(),any(),anyLong(),anyInt(),any());
    }
    @Test void authorityRevokedAfterQueueUpdatePreventsAuditAndSuccessfulResponse() {
        when(repository.findRetryState(88146004L)).thenReturn(new ProductIndexJobRetryState("FAILED",1,3,"DEAD"));
        when(repository.scheduleRetry(eq(88146004L),eq(1),any())).thenReturn(true);
        when(repository.mayManage(7)).thenReturn(true,false);
        assertCode(()->service.retry("88146004"),ErrorCode.ACCESS_DENIED);
        verify(repository,org.mockito.Mockito.never()).auditRetry(anyLong(),any(),anyLong(),anyInt(),any());
    }
    @Test void failedAuditCannotReturnAcceptedAndItsDetailsAreSanitized() {
        when(repository.findRetryState(88146004L)).thenReturn(new ProductIndexJobRetryState("FAILED",1,3,"DEAD"));
        when(repository.scheduleRetry(eq(88146004L),eq(1),any())).thenReturn(true);
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("private database details"))
                .when(repository).auditRetry(anyLong(),any(),anyLong(),anyInt(),any());
        assertThatThrownBy(()->service.retry("88146004")).isInstanceOf(ApiException.class)
                .hasMessage("Product index jobs are currently unavailable.");
    }
    @Test void unavailableCurrentAuthorizationFailsClosedWithDependencyCode() {
        when(repository.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository,org.mockito.Mockito.never()).findPage(any());
    }
    @Test void listReadThenCurrentGrantRevocationWithholdsPage() {
        var after=new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i->!after.get());
        when(repository.findPage(any())).thenAnswer(i->{after.set(true);return new ProductIndexJobPage(List.of(),1,1,20);});
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.ACCESS_DENIED);
    }
    @Test void listReadThenIdentityChangeWithholdsPage() {
        var id=new AtomicLong(7);
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of(),Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findPage(any())).thenAnswer(i->{id.set(8);return new ProductIndexJobPage(List.of(),0,1,20);});
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.ACCESS_DENIED);
    }
    @Test void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findPage(any());
    }
    @Test void detailReadThenCurrentGrantRevocationWithholdsView() {
        var after=new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i->!after.get());
        when(repository.findDetail(88146004L)).thenAnswer(i->{after.set(true);return new ProductIndexJobSummary(88146004L,"PI", "PRODUCT_UPSERT",1L,null,"WRITE_ES","FAILED",70,1,3,4L,null,null,null,null,null,null);});
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
    }
    @Test void detailReadThenIdentityChangeWithholdsView() {
        var id=new AtomicLong(7);
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of(),Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findDetail(88146004L)).thenAnswer(i->{id.set(8);return new ProductIndexJobSummary(88146004L,"PI", "PRODUCT_UPSERT",1L,null,"WRITE_ES","FAILED",70,1,3,4L,null,null,null,null,null,null);});
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
    }
    @Test void missingDetailReadThenCurrentGrantRevocationIsDeniedNotFound() {
        var after=new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i->!after.get());
        when(repository.findDetail(88146004L)).thenAnswer(i->{after.set(true);return null;});
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
    }
    private void assertCode(Runnable action,ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));
    }

    private void assertValidation(ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
