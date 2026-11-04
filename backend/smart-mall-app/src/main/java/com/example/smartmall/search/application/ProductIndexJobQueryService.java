package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.ProductIndexJobPage;
import com.example.smartmall.search.domain.ProductIndexJobQuery;
import com.example.smartmall.search.domain.ProductIndexJobRepository;
import com.example.smartmall.search.domain.ProductIndexJobRetryPolicy;
import com.example.smartmall.search.domain.ProductIndexJobRetryResult;
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
import com.example.smartmall.search.domain.ProductIndexJobSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductIndexJobQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;
    private static final Set<String> JOB_TYPES = Set.of("PRODUCT_UPSERT", "PRODUCT_DELETE");
    private static final Set<String> STATUSES = Set.of(
            "PENDING", "RUNNING", "RETRY_WAIT", "SUCCEEDED", "FAILED", "CANCELLED");
    private static final Set<String> STAGES = Set.of(
            "PENDING", "PARSE", "SPLIT", "EMBED", "WRITE_ES", "VERIFY", "SWITCH_ALIAS", "DONE");

    private final ProductIndexJobRepository repository;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traces;
    private final Clock clock;

    public ProductIndexJobQueryService(ProductIndexJobRepository repository, CurrentPrincipalProvider principals,
            TraceIdGenerator traces, Clock clock) {
        this.repository = repository;
        this.principals = principals;
        this.traces = traces;
        this.clock = clock;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public ProductIndexJobPage list(String productId, String jobType, String status, String stage,
            String page, String size) {
        var query = new ProductIndexJobQuery(
                parseOptionalId(productId, "productId"),
                parseEnum(jobType, JOB_TYPES, "jobType"),
                parseEnum(status, STATUSES, "status"),
                parseEnum(stage, STAGES, "stage"),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE));
        try {
            long actor = authorize();
            var result = repository.findPage(query);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public ProductIndexJobSummary detail(String jobId) {
        long id = parseRequiredId(jobId, "jobId");
        try {
            long actor = authorize();
            ProductIndexJobSummary detail = repository.findDetail(id);
            if (detail == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product index job was not found.");
            }
            recheck(actor);
            return detail;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public ProductIndexJobRetryResult retry(String jobId) {
        long id = parseRequiredId(jobId, "jobId");
        try {
            long actor = authorize();
            ProductIndexJobRetryState state = repository.findRetryState(id);
            if (state == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product index job was not found.");
            }
            if (!ProductIndexJobRetryPolicy.canRetry(
                    state.status(), state.outboxStatus(), state.retryCount(), state.maxRetry())) {
                throw conflict();
            }
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
            LocalDateTime nextRetryAt = now.plus(ProductIndexJobRetryPolicy.delayBeforeRetry(state.retryCount()));
            if (!repository.scheduleRetry(id, state.retryCount(), nextRetryAt)) {
                throw conflict();
            }
            // READ_COMMITTED observes a committed revocation after the locked queue changes.
            if (authorize() != actor) {
                throw denied();
            }
            repository.auditRetry(actor, TraceContext.currentTraceId().orElseGet(traces::next),
                    id, state.retryCount() + 1, nextRetryAt);
            return new ProductIndexJobRetryResult(id, "RETRY_WAIT", nextRetryAt);
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!repository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current product index task permission is required.");
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The product index job is not failed or has exhausted its retry budget.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Product index jobs are currently unavailable.");
    }

    private Long parseOptionalId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long parsed = Long.parseUnsignedLong(value.trim());
            // Database IDs are signed BIGINT values. Reject unsigned values that
            // overflow into a negative long instead of allowing a lookup with a
            // value that cannot exist in the persisted identifier range.
            if (parsed <= 0) {
                throw new NumberFormatException("identifier is outside the supported range");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an unsigned integer within the supported ID range.");
        }
    }

    private long parseRequiredId(String value, String field) {
        Long parsed = parseOptionalId(value, field);
        if (parsed == null) {
            throw validation(field + " is required.");
        }
        return parsed;
    }

    private String parseEnum(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw validation(field + " must be a valid product index job value.");
        }
        return normalized;
    }

    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(value.trim());
            if (number < 1 || number > maximum) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
