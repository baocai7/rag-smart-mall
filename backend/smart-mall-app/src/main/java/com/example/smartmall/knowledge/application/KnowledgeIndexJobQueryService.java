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

    public KnowledgeIndexJobQueryService(KnowledgeIndexJobRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public KnowledgeIndexJobPage list(String versionId, String status, String stage,
            String page, String size) {
        return repository.findPage(new KnowledgeIndexJobQuery(
                parseOptionalId(versionId, "versionId"),
                parseEnum(status, STATUSES, "status"),
                parseEnum(stage, STAGES, "stage"),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE)));
    }

    @Transactional(readOnly = true)
    public KnowledgeIndexJobSummary detail(String jobId) {
        long id = parseRequiredId(jobId, "jobId");
        var detail = repository.findDetail(id);
        if (detail == null) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Knowledge index job was not found.");
        }
        return detail;
    }

    @Transactional
    public KnowledgeIndexJobRetryResult retry(String jobId) {
        long id = parseRequiredId(jobId, "jobId");
        KnowledgeIndexJobRetryState state = repository.findRetryState(id);
        if (state == null || !KnowledgeIndexRetryPolicy.canRetry(
                state.status(), state.retryCount(), state.maxRetry())) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The index job is not failed or has exhausted its retry budget.");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime nextRetryAt = now.plus(
                KnowledgeIndexRetryPolicy.delayBeforeRetry(state.retryCount()));
        if (!repository.scheduleRetry(id, state.retryCount(), nextRetryAt)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The index job is not failed or has exhausted its retry budget.");
        }
        return new KnowledgeIndexJobRetryResult(id, "RETRY_WAIT", nextRetryAt);
    }

    private Long parseOptionalId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseUnsignedLong(value.trim());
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
