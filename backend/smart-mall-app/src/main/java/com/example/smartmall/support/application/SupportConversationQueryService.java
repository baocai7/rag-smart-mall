package com.example.smartmall.support.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.support.domain.SupportConversationPage;
import com.example.smartmall.support.domain.SupportConversationQuery;
import com.example.smartmall.support.domain.SupportConversationRepository;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupportConversationQueryService {
    private static final Set<String> INTENTS = Set.of("KNOWLEDGE", "SEARCH", "REALTIME_PRODUCT",
            "ORDER", "DELIVERY", "MIXED", "HUMAN", "UNKNOWN");
    private final SupportConversationRepository repository;
    private final CurrentPrincipalProvider principals;

    public SupportConversationQueryService(SupportConversationRepository repository,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public SupportConversationPage list(String from, String to, String intent, String satisfaction,
            String knowledgeHit, String toolFailed, String status, String page, String size) {
        LocalDateTime start = time(from, "from"), end = time(to, "to");
        if (start != null && end != null && start.isAfter(end)) {
            throw validation("from must not be after to.");
        }
        var query=new SupportConversationQuery(start, end,
                code(intent, INTENTS, "intent"),
                code(satisfaction, Set.of("POSITIVE", "NEGATIVE", "UNRATED"), "satisfaction"),
                bool(knowledgeHit, "knowledgeHit"), bool(toolFailed, "toolFailed"),
                code(status, Set.of("ACTIVE", "CLOSED"), "status"),
                number(page, 1, 10_000, "page"), number(size, 20, 100, "size"));
        try {
            long actor=principals.current().filter(p -> p.userId()>0).orElseThrow(() ->
                    new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
            authorize(actor);
            SupportConversationPage result=repository.findPage(query);
            authorize(actor);
            return result;
        } catch (TransactionException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Conversation queue is currently unavailable.");
        }
    }

    private void authorize(long actor) {
        final boolean allowed;
        try {
            allowed=repository.canReadCurrent(actor);
        } catch (DataAccessException failure) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Conversation queue authorization is temporarily unavailable.");
        }
        if (!allowed) throw new ApiException(ErrorCode.ACCESS_DENIED,
                "Current conversation queue permission is required.");
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private String code(String value, Set<String> allowed, String field) {
        String normalized = clean(value);
        if (normalized == null) return null;
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) throw validation(field + " is unsupported.");
        return normalized;
    }
    private Boolean bool(String value, String field) {
        String normalized = clean(value);
        if (normalized == null) return null;
        if (normalized.equalsIgnoreCase("true")) return true;
        if (normalized.equalsIgnoreCase("false")) return false;
        throw validation(field + " must be true or false.");
    }
    private int number(String value, int fallback, int max, String field) {
        String normalized = clean(value);
        if (normalized == null) return fallback;
        try {
            int number = Integer.parseInt(normalized);
            if (number < 1 || number > max) throw new NumberFormatException();
            return number;
        } catch (NumberFormatException ex) {
            throw validation(field + " is outside the supported range.");
        }
    }
    private LocalDateTime time(String value, String field) {
        String normalized = clean(value);
        if (normalized == null) return null;
        try { return LocalDateTime.parse(normalized); }
        catch (DateTimeParseException ex) { throw validation(field + " must be an ISO local date-time."); }
    }
    private ApiException validation(String message) { return new ApiException(ErrorCode.VALIDATION_FAILED, message); }
}
