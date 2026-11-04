package com.example.smartmall.faq.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.faq.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FaqService {

    private static final Set<String> STATUSES = Set.of("ENABLED", "DISABLED");
    private final FaqRepository repository;
    private final Clock clock;
    private final TraceIdGenerator traceIds;
    private final CurrentPrincipalProvider principals;

    public FaqService(FaqRepository repository, Clock clock, TraceIdGenerator traceIds,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.clock = clock;
        this.traceIds = traceIds;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public FaqPage list(String productIdValue, String statusValue,
            String pageValue, String sizeValue) {
        Long productId = optionalId(productIdValue, "productId");
        String status = optionalStatus(statusValue);
        int page = bounded(pageValue, "page", 1, 10_000);
        int size = bounded(sizeValue, "size", 20, 100);
        try {
            long actor = authorize();
            FaqPage result = repository.findPage(productId, status, page, size);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public FaqDetail detail(String faqId) {
        long parsed = id(faqId, "faqId");
        try {
            long actor = authorize();
            FaqDetail result;
            try {
                result = repository.findDetail(parsed);
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                recheck(actor);
                throw missing;
            }
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public FaqDetail create(String productIdValue, String titleValue,
            String questionValue, String answerValue, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, CurrentPrincipal actor) {
        validateActor(actor);
        Long productId = optionalId(productIdValue, "productId");
        String title = text(titleValue, "title", 255);
        String question = text(questionValue, "question", 1000);
        String answer = text(answerValue, "answer", 60_000);
        validateWindow(effectiveFrom, effectiveTo);
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            if (productId != null && !repository.productExists(productId)) {
                recheck(authorized);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
            }
            long faqId = IdWorker.getId();
            long versionId = IdWorker.getId();
            String code = "F" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 30).toUpperCase(Locale.ROOT);
            FaqDetail result = repository.create(faqId, code, productId, title, versionId,
                    question, answer, effectiveFrom, effectiveTo, actor.userId(),
                    role(actor), traceId(), now());
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public FaqDetail createDraftVersion(String faqIdValue, int expectedFaqVersion,
            String questionValue, String answerValue, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, CurrentPrincipal actor) {
        validateActor(actor);
        long faqId = id(faqIdValue, "faqId");
        validateExpectedVersion(expectedFaqVersion);
        String question = text(questionValue, "question", 1000);
        String answer = text(answerValue, "answer", 60_000);
        validateWindow(effectiveFrom, effectiveTo);
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            FaqDetail result;
            try {
                result = repository.createDraftVersion(faqId, expectedFaqVersion,
                        IdWorker.getId(), question, answer, effectiveFrom, effectiveTo,
                        actor.userId(), role(actor), traceId(), now());
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                recheck(authorized);
                throw missing;
            }
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public FaqDetail updateDraft(String faqIdValue, String versionIdValue,
            int expectedFaqVersion, String questionValue, String answerValue,
            LocalDateTime effectiveFrom, LocalDateTime effectiveTo, CurrentPrincipal actor) {
        validateActor(actor);
        long faqId = id(faqIdValue, "faqId");
        long versionId = id(versionIdValue, "versionId");
        validateExpectedVersion(expectedFaqVersion);
        String question = text(questionValue, "question", 1000);
        String answer = text(answerValue, "answer", 60_000);
        validateWindow(effectiveFrom, effectiveTo);
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            FaqDetail result;
            try {
                result = repository.updateDraft(faqId, versionId, expectedFaqVersion,
                        question, answer, effectiveFrom, effectiveTo, actor.userId(),
                        role(actor), traceId(), now());
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                recheck(authorized);
                throw missing;
            }
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public FaqDetail submit(String faqIdValue, String versionIdValue,
            int expectedFaqVersion, CurrentPrincipal actor) {
        validateActor(actor);
        long faqId = id(faqIdValue, "faqId");
        long versionId = id(versionIdValue, "versionId");
        validateExpectedVersion(expectedFaqVersion);
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            FaqDetail result;
            try {
                result = repository.submit(faqId, versionId, expectedFaqVersion,
                        actor.userId(), role(actor), traceId(), now());
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                recheck(authorized);
                throw missing;
            }
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public FaqApprovalResult approve(String faqIdValue, String versionIdValue,
            int expectedFaqVersion, CurrentPrincipal actor) {
        validateActor(actor);
        long faqId = id(faqIdValue, "faqId");
        long versionId = id(versionIdValue, "versionId");
        validateExpectedVersion(expectedFaqVersion);
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            FaqDetail observed;
            try {
                observed = repository.findDetail(faqId);
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                recheck(authorized);
                throw missing;
            }
            FaqVersionSummary version = observed.versions().stream()
                    .filter(candidate -> candidate.id() == versionId)
                    .findFirst().orElse(null);
            if (version == null) {
                recheck(authorized);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ version was not found.");
            }
            String inlineContent = "Question\n" + version.question().strip()
                    + "\n\nAnswer\n" + version.answer().strip();
            byte[] contentHash = digest(inlineContent.getBytes(StandardCharsets.UTF_8));
            long knowledgeVersionId = IdWorker.getId();
            long indexJobId = IdWorker.getId();
            String indexJobNo = "KB" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 30);
            byte[] idempotencyKey = digest(("FAQ:" + Long.toUnsignedString(versionId)
                    + ":" + HexFormat.of().formatHex(contentHash)).getBytes(StandardCharsets.UTF_8));
            FaqApprovalResult result = repository.approveAndEnqueue(faqId, versionId, expectedFaqVersion,
                    IdWorker.getId(), knowledgeVersionId, indexJobId, indexJobNo,
                    idempotencyKey, inlineContent, contentHash, actor.userId(), role(actor),
                    traceId(), now());
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    private String text(String value, String field, int max) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > max) {
            throw invalid(field + " must contain 1 to " + max + " characters.");
        }
        return normalized;
    }

    private void validateWindow(LocalDateTime from, LocalDateTime to) {
        if (from != null && to != null && !to.isAfter(from)) {
            throw invalid("effectiveTo must be later than effectiveFrom.");
        }
    }

    private void validateActor(CurrentPrincipal actor) {
        if (actor == null || actor.userId() <= 0) throw invalid("A valid actor is required.");
    }

    private void validateExpectedVersion(int version) {
        if (version < 0) throw invalid("expectedFaqVersion must be non-negative.");
    }

    private Long optionalId(String value, String field) {
        return value == null || value.isBlank() ? null : id(value, field);
    }

    private long id(String value, String field) {
        try {
            long parsed = Long.parseUnsignedLong(value == null ? "" : value.strip());
            if (parsed <= 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException exception) {
            throw invalid(field + " must be a positive integer within the supported ID range.");
        }
    }

    private String optionalStatus(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.strip().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) throw invalid("status must be ENABLED or DISABLED.");
        return normalized;
    }

    private int bounded(String value, String field, int fallback, int maximum) {
        if (value == null || value.isBlank()) return fallback;
        try {
            int parsed = Integer.parseInt(value.strip());
            if (parsed < 1 || parsed > maximum) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException exception) {
            throw invalid(field + " must be between 1 and " + maximum + ".");
        }
    }

    private byte[] digest(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private String traceId() {
        return TraceContext.currentTraceId().orElseGet(traceIds::next);
    }

    private String role(CurrentPrincipal actor) {
        return actor.roles().stream().sorted().findFirst().orElse("UNKNOWN");
    }

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!repository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current FAQ permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "FAQ is currently unavailable.");
    }
}
