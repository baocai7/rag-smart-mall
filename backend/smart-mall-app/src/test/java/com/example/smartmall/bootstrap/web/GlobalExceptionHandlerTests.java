package com.example.smartmall.bootstrap.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.RateLimitException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.CannotCreateTransactionException;

class GlobalExceptionHandlerTests {

    @Test
    void rollbackFailurePreservesMaskedConnectionFailureAs503() {
        var exception = new org.springframework.transaction.TransactionSystemException("private rollback failure");
        exception.initApplicationException(new RecoverableDataAccessException("private jdbc credentials"));
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(exception);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result.getBody().code()).isEqualTo("ERR-009");
        assertThat(result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(result.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(result.getBody().message()).doesNotContain("private", "credentials");
    }

    @Test
    void rollbackWithConnectionSqlStateIs503WithoutOriginalApplicationException() {
        var exception = new org.springframework.transaction.TransactionSystemException("private rollback failure",
                new java.sql.SQLException("password=private", "08003"));
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(exception);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result.getBody().message()).doesNotContain("private");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"23000", "40001", "HY000"})
    void nonConnectionTransactionFailuresAreNotMisclassifiedAsUnavailable(String state) {
        var exception = new org.springframework.transaction.TransactionSystemException("private rollback failure",
                new java.sql.SQLException("private", state));
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(exception);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNull();
        assertThat(result.getBody().message()).isEqualTo("Unexpected server error.");
    }

    @Test
    void cyclicCauseChainTerminatesWithoutExposingDetails() {
        var first = new RuntimeException("private first");
        var second = new RuntimeException("private second", first);
        first.initCause(second);
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(
                new org.springframework.transaction.TransactionSystemException("private", first));
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    void rateLimitResponseIncludesRetryAfterAndIsNotCacheable() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleRateLimit(new RateLimitException(17));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("17");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.RATE_LIMITED.code());
    }

    @Test
    void unexpectedExceptionResponseDoesNotExposeExceptionDetails() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleUnexpectedException(
                new IllegalStateException("upstream secret=do-not-return"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().message()).isEqualTo("Unexpected server error.");
        assertThat(response.getBody().message()).doesNotContain("do-not-return");
    }

    @Test
    void unavailableDatabaseMapsToRetryableDependencyFailureWithoutLeakingDetails() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleDataSourceUnavailable(
                new DataAccessResourceFailureException("jdbc:mysql://private-host failed password=secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        assertThat(response.getBody().message()).isEqualTo("Database is temporarily unavailable. Please retry shortly.");
        assertThat(response.getBody().message()).doesNotContain("private-host", "secret");
    }

    @Test
    void transactionCreationFailureMapsToRetryableDependencyFailure() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleDataSourceUnavailable(
                new CannotCreateTransactionException("jdbc:mysql://private-host failed password=secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        assertThat(response.getBody().message()).doesNotContain("private-host", "secret");
    }

    @Test
    void connectionLostDuringQueryMapsToRetryableDependencyFailure() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleDataSourceUnavailable(
                new RecoverableDataAccessException("jdbc:mysql://private-host failed password=secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        assertThat(response.getBody().message()).isEqualTo(
                "Database is temporarily unavailable. Please retry shortly.");
    }

    @Test
    void dependencyApiExceptionAlsoGetsRetryAndNoStoreHeaders() {
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        var response = handler.handleApiException(new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Checkout preview storage is temporarily unavailable."));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        assertThat(response.getBody().message()).isEqualTo(
                "Checkout preview storage is temporarily unavailable.");
    }
}
