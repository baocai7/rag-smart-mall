package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Internal worker boundary for claiming and renewing knowledge index jobs. */
@Service
public class KnowledgeIndexJobWorkerService {

    static final int DEFAULT_LEASE_SECONDS = 60;
    static final int MAX_BATCH_SIZE = 100;

    private final KnowledgeIndexJobRepository repository;
    private final Duration leaseDuration;

    @Autowired
    public KnowledgeIndexJobWorkerService(KnowledgeIndexJobRepository repository) {
        this(repository, Duration.ofSeconds(DEFAULT_LEASE_SECONDS));
    }

    KnowledgeIndexJobWorkerService(KnowledgeIndexJobRepository repository, Duration leaseDuration) {
        if (leaseDuration == null || leaseDuration.isZero() || leaseDuration.isNegative()) {
            throw new IllegalArgumentException("leaseDuration must be positive");
        }
        this.repository = repository;
        this.leaseDuration = leaseDuration;
    }

    @Transactional
    public List<KnowledgeIndexJobClaim> claim(String workerId, int limit) {
        String normalizedWorkerId = normalizeWorkerId(workerId);
        if (limit < 1 || limit > MAX_BATCH_SIZE) {
            throw validation("limit must be between 1 and " + MAX_BATCH_SIZE + ".");
        }
        LocalDateTime now = now();
        return repository.claimBatch(normalizedWorkerId, limit, now, now.plus(leaseDuration));
    }

    @Transactional
    public void heartbeat(long jobId, String workerId) {
        String normalizedWorkerId = normalizeWorkerId(workerId);
        LocalDateTime now = now();
        if (!repository.heartbeat(jobId, normalizedWorkerId, now, now.plus(leaseDuration))) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The knowledge index job lease is no longer owned by this worker.");
        }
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
}
