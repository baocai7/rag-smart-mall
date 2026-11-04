package com.example.smartmall.knowledge.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeSourceWriteService {

    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_-]{0,63}");
    private static final Set<String> TYPES = Set.of(
            "MANUAL", "FAQ", "PRODUCT_SPEC", "AFTER_SALE_POLICY", "OTHER");

    private final KnowledgeSourceWriteRepository repository;

    private final KnowledgeManagementAuthorization authorization;
    private final TraceIdGenerator traces;
    private final Clock clock;

    public KnowledgeSourceWriteService(KnowledgeSourceWriteRepository repository,
            KnowledgeManagementAuthorization authorization, TraceIdGenerator traces, Clock clock) {
        this.repository=repository;this.authorization=authorization;this.traces=traces;this.clock=clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public KnowledgeSourceSummary create(String codeValue, String productIdValue,
            String typeValue, String titleValue, String descriptionValue) {
        String code = codeValue == null ? "" : codeValue.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw invalid("sourceCode must match [A-Z][A-Z0-9_-]{0,63}.");
        }
        String type = typeValue == null ? "" : typeValue.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) {
            throw invalid("sourceType is not supported.");
        }
        String title = titleValue == null ? "" : titleValue.trim();
        if (title.isEmpty() || title.length() > 255) {
            throw invalid("title must contain 1 to 255 characters.");
        }
        String description = descriptionValue == null ? null : descriptionValue.trim();
        if (description != null && description.length() > 1000) {
            throw invalid("description must not exceed 1000 characters.");
        }
        if (description != null && description.isEmpty()) {
            description = null;
        }
        Long productId = parseProductId(productIdValue);
        try {
            var actor = authorization.requireManager();
            if (productId != null && !repository.productAvailable(productId)) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
            }
            long id = IdWorker.getId();
            try {
                repository.insert(id, code, productId, type, title, description, actor.userId());
            } catch (DuplicateKeyException exception) {
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge source code already exists.");
            }
            return finish(actor, null, repository.findById(id), "KNOWLEDGE_SOURCE_CREATED");
        } catch (DataAccessException | TransactionException exception) {
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public KnowledgeSourceSummary updateProduct(long sourceId, String productIdValue,
            int expectedVersion) {
        if (sourceId <= 0 || expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            throw invalid("sourceId and version must be valid non-negative values.");
        }
        Long productId = parseProductId(productIdValue);
        try {
            var actor = authorization.requireManager();
            KnowledgeSourceSummary current = repository.findById(sourceId);
            if (current == null) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            if (current.version() != expectedVersion) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            if (repository.hasVersion(sourceId)) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Knowledge source product cannot change after a version is received.");
            }
            if (productId != null && !repository.productAvailable(productId)) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
            }
            if (!repository.updateProduct(sourceId, productId, expectedVersion)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            return finish(actor, current, repository.findById(sourceId), "KNOWLEDGE_SOURCE_PRODUCT_UPDATED");
        } catch (DataAccessException | TransactionException exception) {
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public KnowledgeSourceSummary updateMetadata(long sourceId, String typeValue, String titleValue,
            String descriptionValue, int expectedVersion) {
        if (sourceId <= 0 || expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            throw invalid("sourceId and version must be valid non-negative values.");
        }
        String type = typeValue == null ? "" : typeValue.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) {
            throw invalid("sourceType is not supported.");
        }
        String title = titleValue == null ? "" : titleValue.trim();
        if (title.isEmpty() || title.length() > 255) {
            throw invalid("title must contain 1 to 255 characters.");
        }
        String description = descriptionValue == null ? null : descriptionValue.trim();
        if (description != null && description.length() > 1000) {
            throw invalid("description must not exceed 1000 characters.");
        }
        if (description != null && description.isEmpty()) {
            description = null;
        }
        try {
            var actor = authorization.requireManager();
            KnowledgeSourceSummary current = repository.findById(sourceId);
            if (current == null) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            if (current.version() != expectedVersion) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            if (repository.hasVersion(sourceId)) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Knowledge source metadata cannot change after a version is received.");
            }
            if (!repository.updateMetadata(sourceId, type, title, description, expectedVersion)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            return finish(actor, current, repository.findById(sourceId), "KNOWLEDGE_SOURCE_METADATA_UPDATED");
        } catch (DataAccessException | TransactionException exception) {
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public KnowledgeSourceSummary updateStatus(long sourceId, String statusValue,
            int expectedVersion) {
        if (sourceId <= 0 || expectedVersion < 0 || expectedVersion == Integer.MAX_VALUE) {
            throw invalid("sourceId and version must be valid non-negative values.");
        }
        String status = statusValue == null ? "" : statusValue.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ENABLED", "DISABLED").contains(status)) {
            throw invalid("status must be ENABLED or DISABLED.");
        }
        try {
            var actor = authorization.requireManager();
            KnowledgeSourceSummary current = repository.findById(sourceId);
            if (current == null) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            if (current.version() != expectedVersion) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            if (status.equals(current.status())) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source already has this status.");
            }
            if (!repository.updateStatus(sourceId, status, expectedVersion)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Knowledge source was changed by another request.");
            }
            if ("DISABLED".equals(status)) {
                repository.failUnfinishedIndexJobs(sourceId, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
            }
            return finish(actor, current, repository.findById(sourceId), "KNOWLEDGE_SOURCE_STATUS_UPDATED");
        } catch (DataAccessException | TransactionException exception) {
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    private KnowledgeSourceSummary finish(KnowledgeManagementAuthorization.Manager actor,
            KnowledgeSourceSummary before,KnowledgeSourceSummary after,String action) {
        if(after==null)throw new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge source changed during the request.");
        var current=authorization.recheck(actor);
        repository.auditSource(current.userId(),current.role(),TraceContext.currentTraceId().orElseGet(traces::next),
                action,before,after);
        authorization.recheck(actor);
        return after;
    }

    private Long parseProductId(String value) {
        if (value == null) {
            return null;
        }
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw invalid("productId must be a positive integer within the supported ID range.");
        }
    }

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
