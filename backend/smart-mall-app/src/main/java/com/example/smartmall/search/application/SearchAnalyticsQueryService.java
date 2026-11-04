package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.SearchAnalyticsPage;
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
import com.example.smartmall.search.domain.SearchAnalyticsRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SearchAnalyticsQueryService {
    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;
    private static final Set<String> OUTCOMES = Set.of(
            "SUCCESS", "NO_RESULTS", "DEGRADED", "INDEX_STALE", "SEARCH_UNAVAILABLE");
    private static final Set<String> MODES = Set.of("BM25", "HYBRID", "BM25_FALLBACK");
    private static final String FINGERPRINT_PATTERN = "hmac:v1:[0-9a-f]{64}";

    private final SearchAnalyticsRepository repository;
    private final CurrentPrincipalProvider principals;

    public SearchAnalyticsQueryService(SearchAnalyticsRepository repository, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public SearchAnalyticsPage list(String from, String to, String queryFingerprint,
            String outcome, String mode, String page, String size) {
        LocalDateTime parsedFrom = parseTime(from, "from");
        LocalDateTime parsedTo = parseTime(to, "to");
        if (parsedFrom != null && parsedTo != null && parsedFrom.isAfter(parsedTo)) {
            throw validation("from must be earlier than or equal to to.");
        }
        String fingerprint = blankToNull(queryFingerprint);
        if (fingerprint != null && !fingerprint.matches(FINGERPRINT_PATTERN)) {
            throw validation("queryFingerprint must be a versioned HMAC fingerprint.");
        }
        var query = new SearchAnalyticsQuery(parsedFrom, parsedTo, fingerprint,
                parseEnum(outcome, OUTCOMES, "outcome"), parseEnum(mode, MODES, "mode"),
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Search analytics are currently unavailable.");
    }

    private LocalDateTime parseTime(String value, String field) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(normalized);
        } catch (DateTimeParseException exception) {
            throw validation(field + " must be an ISO-8601 local date-time.");
        }
    }

    private String parseEnum(String value, Set<String> allowed, String field) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            return null;
        }
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw validation(field + " must be a supported search analytics value.");
        }
        return normalized;
    }

    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        String normalized = blankToNull(value);
        if (normalized == null) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(normalized);
            if (number < 1 || number > maximum) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
