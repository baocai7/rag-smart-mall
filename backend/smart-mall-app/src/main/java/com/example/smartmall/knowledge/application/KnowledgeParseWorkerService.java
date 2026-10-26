package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeParseResultRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Executes only the parse stage for a worker-owned knowledge indexing lease. */
@Service
public class KnowledgeParseWorkerService {

    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeParseWorkerService.class);

    private final KnowledgeVersionDocumentService documentService;
    private final KnowledgeParseResultRepository resultRepository;

    public KnowledgeParseWorkerService(KnowledgeVersionDocumentService documentService,
            KnowledgeParseResultRepository resultRepository) {
        this.documentService = documentService;
        this.resultRepository = resultRepository;
    }

    public ParseWorkerResult process(KnowledgeIndexJobClaim claim, String workerId) {
        String normalizedWorkerId = normalizeWorkerId(workerId);
        if (claim == null || claim.versionId() <= 0 || claim.id() <= 0) {
            throw validation("A valid knowledge index job claim is required.");
        }
        if (claim.stage() != KnowledgeIndexStage.PENDING
                && claim.stage() != KnowledgeIndexStage.PARSE) {
            throw validation("Only pending or parse-stage knowledge jobs can be parsed.");
        }
        LocalDateTime startedAt = now();
        if (!resultRepository.markParsing(claim.id(), claim.versionId(), normalizedWorkerId, startedAt)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The knowledge index job lease is no longer valid for parsing.");
        }
        ParsedKnowledgeDocument document;
        try {
            document = documentService.parseVersion(claim.versionId());
        } catch (KnowledgeDocumentParseException exception) {
            recordFailure(claim, normalizedWorkerId, exception.code(), safeMessage(exception));
            return new ParseWorkerResult("FAILED", 0, 0);
        } catch (RuntimeException exception) {
            if (exception instanceof ApiException apiException
                    && apiException.errorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE) {
                // The executor owns bounded dependency retries; corrupt documents still fail below.
                throw apiException;
            }
            LOG.warn("knowledge_parse_worker_failed jobId={} versionId={} exceptionType={}",
                    Long.toUnsignedString(claim.id()), Long.toUnsignedString(claim.versionId()),
                    exception.getClass().getSimpleName());
            recordFailure(claim, normalizedWorkerId, "DOCUMENT_PARSE_FAILED", "Knowledge document could not be parsed.");
            return new ParseWorkerResult("FAILED", 0, 0);
        }
        if (document.requiresReview()) {
            if (!resultRepository.recordNeedsReview(claim.id(), claim.versionId(), normalizedWorkerId,
                    "DOCUMENT_NEEDS_REVIEW", "Knowledge document requires manual review.",
                    document.parserVersion(), document.pages().size(), document.charCount(), now())) {
                throw leaseConflict();
            }
            return new ParseWorkerResult("NEEDS_REVIEW", document.pages().size(), document.charCount());
        }
        if (!resultRepository.recordSuccess(claim.id(), claim.versionId(), normalizedWorkerId,
                document.parserVersion(), document.pages().size(), document.charCount(), now())) {
            throw leaseConflict();
        }
        return new ParseWorkerResult("INDEXING", document.pages().size(), document.charCount());
    }

    private void recordFailure(KnowledgeIndexJobClaim claim, String workerId,
            String code, String message) {
        if (!resultRepository.recordFailure(claim.id(), claim.versionId(), workerId,
                code, message, now())) {
            throw leaseConflict();
        }
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return "Knowledge document could not be parsed.";
        }
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }

    private String normalizeWorkerId(String workerId) {
        String normalized = workerId == null ? "" : workerId.trim();
        if (normalized.isEmpty() || normalized.length() > 128) {
            throw validation("workerId must contain 1 to 128 characters.");
        }
        return normalized;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException leaseConflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The knowledge index job lease is no longer valid.");
    }

    public record ParseWorkerResult(String versionStatus, int pageCount, int charCount) {
    }
}
