package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeVersionPage;
import com.example.smartmall.knowledge.domain.KnowledgeVersionQuery;
import com.example.smartmall.knowledge.domain.KnowledgeVersionRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeVersionQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;
    private static final Set<String> STATUSES = Set.of(
            "UPLOADED", "PARSING", "INDEXING", "ACTIVE", "FAILED", "NEEDS_REVIEW", "DISABLED");

    private final KnowledgeVersionRepository repository;

    public KnowledgeVersionQueryService(KnowledgeVersionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public KnowledgeVersionPage list(String sourceId, String status, String page, String size) {
        return repository.findPage(new KnowledgeVersionQuery(
                parseId(sourceId),
                parseStatus(status),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE)));
    }

    private long parseId(String value) {
        if (value == null || value.isBlank()) {
            throw validation("sourceId is required.");
        }
        try {
            return Long.parseUnsignedLong(value.trim());
        } catch (NumberFormatException exception) {
            throw validation("sourceId must be an unsigned integer within the supported ID range.");
        }
    }

    private String parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw validation("status must be a valid knowledge version status.");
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
