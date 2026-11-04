package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryResult;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryState;
import com.example.smartmall.knowledge.domain.KnowledgeIndexRetryPolicy;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import java.util.Locale;
import java.util.Set;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeIndexJobQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;
    private static final Set<String> STATUSES = Set.of(
            "PENDING", "RUNNING", "RETRY_WAIT", "SUCCEEDED", "FAILED", "CANCELLED");
    private static final Set<String> STAGES = Set.of(
            "PENDING", "PARSE", "SPLIT", "EMBED", "WRITE_ES", "VERIFY", "SWITCH_ALIAS", "DONE");

    private final KnowledgeIndexJobRepository repository;
    private final CurrentPrincipalProvider principals;
    private final TraceIdGenerator traces;
    private final Clock clock;

    public KnowledgeIndexJobQueryService(KnowledgeIndexJobRepository repository, CurrentPrincipalProvider principals,
            TraceIdGenerator traces, Clock clock) {
        this.repository = repository;
        this.principals = principals;
        this.traces = traces;
        this.clock = clock;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeIndexJobPage list(String versionId, String status, String stage,
            String page, String size) {
        var query = new KnowledgeIndexJobQuery(
                parseOptionalId(versionId, "versionId"),
                parseEnum(status, STATUSES, "status"),
                parseEnum(stage, STAGES, "stage"),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE));
        try {
            long actor=authorize();
            var result=repository.findPage(query);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeIndexJobSummary detail(String jobId) {
        long id = parseRequiredId(jobId, "jobId");
        try {
            long actor=authorize();
            KnowledgeIndexJobSummary detail = repository.findDetail(id);
            if (detail == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge index job was not found.");
            }
            recheck(actor);
            return detail;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeIndexJobRetryResult retry(String jobId) {
        long id = parseRequiredId(jobId, "jobId");
        try {
            long actor = authorize();
            KnowledgeIndexJobRetryState state = repository.findRetryState(id);
            if (state == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge index job was not found.");
            }
            if (!KnowledgeIndexRetryPolicy.canRetry(
                    state.status(), state.retryCount(), state.maxRetry())) {
                throw conflict();
            }
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
            LocalDateTime nextRetryAt = now.plus(KnowledgeIndexRetryPolicy.delayBeforeRetry(state.retryCount()));
            if (!repository.scheduleRetry(id, state.retryCount(), nextRetryAt)) {
                throw conflict();
            }
            // READ_COMMITTED observes a committed revocation after the locked queue changes.
            if (authorize() != actor) {
                throw denied();
            }
            repository.auditRetry(actor, TraceContext.currentTraceId().orElseGet(traces::next),
                    id, state.retryCount() + 1, nextRetryAt);
            recheck(actor);
            return new KnowledgeIndexJobRetryResult(id, "RETRY_WAIT", nextRetryAt);
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if(authorize()!=actor)throw denied();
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge index task permission is required.");
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The knowledge index job or source is not retryable, or its retry budget is exhausted.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge index jobs are currently unavailable.");
    }

    private Long parseOptionalId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long parsed = Long.parseUnsignedLong(value.trim());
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
            throw validation(field + " must be a valid knowledge index job value.");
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
