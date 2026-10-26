package com.example.smartmall.bootstrap.web;

import com.example.smartmall.shared.error.ApiErrorResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.error.FieldViolation;
import com.example.smartmall.shared.error.RateLimitException;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ErrorHttpStatusMapper statusMapper;

    public GlobalExceptionHandler(ErrorHttpStatusMapper statusMapper) {
        this.statusMapper = statusMapper;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception) {
        List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                .map(this::toViolation)
                .toList();
        return response(ErrorCode.VALIDATION_FAILED, "Request validation failed.", violations);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException exception) {
        List<FieldViolation> violations = exception.getConstraintViolations().stream()
                .map(violation -> new FieldViolation(
                        violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return response(ErrorCode.VALIDATION_FAILED, "Request validation failed.", violations);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableRequest() {
        return response(ErrorCode.REQUEST_NOT_READABLE, "Request body is invalid.", List.of());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingRequestPart(
            MissingServletRequestPartException exception) {
        return response(
                ErrorCode.VALIDATION_FAILED,
                "Required multipart field is missing: " + exception.getRequestPartName(),
                List.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleMaxUploadSizeExceeded() {
        return response(
                ErrorCode.BUSINESS_RULE_VIOLATION,
                "The uploaded file must not exceed 10 MiB.",
                List.of());
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException exception) {
        return response(exception.errorCode(), exception.getMessage(), List.of());
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, RecoverableDataAccessException.class,
            CannotCreateTransactionException.class})
    public ResponseEntity<ApiErrorResponse> handleDataSourceUnavailable(
            Exception exception) {
        log.warn("database_dependency_unavailable type={}", exception.getClass().getSimpleName());
        return response(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Database is temporarily unavailable. Please retry shortly.", List.of());
    }

    @ExceptionHandler(RateLimitException.class)
    public ResponseEntity<ApiErrorResponse> handleRateLimit(RateLimitException exception) {
        return ResponseEntity
                .status(statusMapper.status(exception.errorCode()))
                .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiErrorResponse.of(exception.errorCode(), exception.getMessage(), List.of()));
    }

    @ExceptionHandler(TransactionSystemException.class)
    public ResponseEntity<ApiErrorResponse> handleTransactionSystemException(TransactionSystemException exception) {
        // Rollback on a disconnected JDBC connection can mask the original data-access failure.
        var pending = new java.util.ArrayDeque<Throwable>();
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        pending.add(exception);
        while (!pending.isEmpty()) {
            Throwable failure = pending.removeFirst();
            if (!seen.add(failure)) continue;
            if (failure instanceof DataAccessResourceFailureException
                    || failure instanceof RecoverableDataAccessException
                    || failure instanceof CannotCreateTransactionException
                    || (failure instanceof java.sql.SQLException sql
                        && sql.getSQLState() != null && sql.getSQLState().startsWith("08"))) {
                return handleDataSourceUnavailable(exception);
            }
            if (failure.getCause() != null) pending.add(failure.getCause());
            if (failure instanceof TransactionSystemException transaction
                    && transaction.getApplicationException() != null) {
                pending.add(transaction.getApplicationException());
            }
        }
        return handleUnexpectedException(exception);
    }

    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthorizationDenied() {
        return response(ErrorCode.ACCESS_DENIED, "Access is denied.", List.of());
    }

    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void handleDisconnectedAsyncRequest() {
        // The servlet transport is already unusable. SSE callbacks own cancellation;
        // attempting a JSON error here fails again on the closed event-stream response.
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception exception) {
        // Exception messages and stack traces may contain request data or upstream credentials.
        log.error("Unhandled application exception type={}", exception.getClass().getSimpleName());
        return response(ErrorCode.INTERNAL_ERROR, "Unexpected server error.", List.of());
    }

    private FieldViolation toViolation(FieldError error) {
        String message = error.getDefaultMessage() == null ? "Invalid value." : error.getDefaultMessage();
        return new FieldViolation(error.getField(), message);
    }

    private ResponseEntity<ApiErrorResponse> response(
            ErrorCode errorCode,
            String message,
            List<FieldViolation> violations) {
        var response = ResponseEntity.status(statusMapper.status(errorCode));
        if (errorCode == ErrorCode.DEPENDENCY_UNAVAILABLE) {
            response.header(HttpHeaders.RETRY_AFTER, "1")
                    .header(HttpHeaders.CACHE_CONTROL, "no-store");
        }
        return response.body(ApiErrorResponse.of(errorCode, message, violations));
    }
}
