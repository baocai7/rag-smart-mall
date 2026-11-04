package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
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
import java.util.Optional;
import java.util.Set;
import java.time.*;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobQueryServiceTests {

    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final Instant now = Instant.parse("2026-10-28T12:00:00.123456Z");
    private KnowledgeIndexJobQueryService service;

    @BeforeEach
    void setUp() {
        service = new KnowledgeIndexJobQueryService(repository, principals, new TraceIdGenerator(), Clock.fixed(now, ZoneOffset.UTC));
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.findPage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new KnowledgeIndexJobPage(List.of(), 0, 1, 20));
    }

    @Test
    void retryUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = KnowledgeIndexJobQueryService.class.getMethod("retry", String.class)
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
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findPage(any());
    }

    @Test void invalidStatusIsRejectedBeforeAuthorization() {
        invalidList(null, "UNKNOWN", null, null, null);
    }
    @Test void invalidStageIsRejectedBeforeAuthorization() {
        invalidList(null, null, "INDEXING", null, null);
    }
    @Test void invalidPageIsRejectedBeforeAuthorization() {
        invalidList(null, null, null, "0", null);
    }
    @Test void invalidSizeIsRejectedBeforeAuthorization() {
        invalidList(null, null, null, null, "101");
    }
    @Test void invalidVersionIdIsRejectedBeforeAuthorization() {
        invalidList("0", null, null, null, null);
    }
    @Test void invalidJobIdIsRejectedBeforeAuthorization() {
        expectCode(() -> service.detail("0"), ErrorCode.VALIDATION_FAILED);
        expectCode(() -> service.retry("0"), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findDetail(anyLong());
        verify(repository, never()).findRetryState(anyLong());
    }
    @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        when(repository.findDetail(1L)).thenAnswer(i -> {
            when(repository.mayManage(7)).thenReturn(false);
            return null;
        });
        expectCode(() -> service.detail("1"), ErrorCode.ACCESS_DENIED);
    }
    private void invalidList(String versionId, String status, String stage, String page, String size) {
        expectCode(() -> service.list(versionId, status, stage, page, size), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findPage(any());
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
        assertThat(result.nextRetryAt()).isEqualTo(LocalDateTime.ofInstant(now, ZoneOffset.UTC).withNano(123000000).plusSeconds(60));
        verify(repository).auditRetry(eq(7L), anyString(), eq(88146004L), eq(2), eq(result.nextRetryAt()));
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

    @Test void rejectsMissingPrincipalBeforeAnyDatabaseLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expectCode(() -> service.list(null, null, null, null, null), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).mayManage(anyLong());
    }

    @Test void rejectsCurrentPermissionRevocationForAllOperations() {
        when(repository.mayManage(7)).thenReturn(false);
        expectCode(() -> service.list(null, null, null, null, null), ErrorCode.ACCESS_DENIED);
        expectCode(() -> service.detail("1"), ErrorCode.ACCESS_DENIED);
        expectCode(() -> service.retry("1"), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findDetail(anyLong());
        verify(repository, never()).findRetryState(anyLong());
    }

    @ParameterizedTest @ValueSource(strings={"0", "-1", "9223372036854775808", "18446744073709551615"})
    void rejectsIdsOutsidePositiveSignedLongRange(String id) {
        expectCode(() -> service.list(id, null, null, null, null), ErrorCode.VALIDATION_FAILED);
        expectCode(() -> service.detail(id), ErrorCode.VALIDATION_FAILED);
        expectCode(() -> service.retry(id), ErrorCode.VALIDATION_FAILED);
        verify(repository, never()).findDetail(anyLong());
        verify(repository, never()).findRetryState(anyLong());
        verify(repository, never()).findPage(any());
    }

    @Test void acceptsMaximumSupportedId() {
        service.list("9223372036854775807", null, null, null, null);
        verify(repository).findPage(new KnowledgeIndexJobQuery(Long.MAX_VALUE,null,null,1,20));
    }

    @Test void missingRetryTargetIsNotFound() {
        expectCode(() -> service.retry("1"), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).scheduleRetry(anyLong(), anyInt(), any());
    }

    @Test void permissionRevokedAfterCasPreventsAudit() {
        when(repository.findRetryState(1)).thenReturn(new KnowledgeIndexJobRetryState("FAILED",1,3));
        when(repository.scheduleRetry(eq(1L),eq(1),any())).thenReturn(true);
        when(repository.mayManage(7)).thenReturn(true,false);
        expectCode(() -> service.retry("1"), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
    }

    @Test void auditFailureIsSanitizedAndPropagatedForTransactionRollback() {
        when(repository.findRetryState(1)).thenReturn(new KnowledgeIndexJobRetryState("FAILED",1,3));
        when(repository.scheduleRetry(eq(1L),eq(1),any())).thenReturn(true);
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL detail"))
                .when(repository).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
        expectCode(() -> service.retry("1"), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    @Test void currentAuthorizationDatabaseFailureIsSanitized() {
        when(repository.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL detail"));
        expectCode(() -> service.list(null,null,null,null,null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        expectCode(() -> service.detail("1"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        expectCode(() -> service.retry("1"), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    private void expectCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(error -> {
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        });
    }
}
