package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobResultRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
import com.example.smartmall.knowledge.domain.KnowledgeIndexRetryPolicy;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeIndexJobCompletionService {
    private final KnowledgeIndexJobResultRepository results;
    private final KnowledgeChunkWriteRepository chunks;
    private final Clock clock;

    public KnowledgeIndexJobCompletionService(KnowledgeIndexJobResultRepository results,
            KnowledgeChunkWriteRepository chunks, Clock clock) {
        this.results = results;
        this.chunks = chunks;
        this.clock = clock;
    }

    @Transactional
    public void registerVerified(KnowledgeIndexJobClaim claim, String workerId, long sourceId,
            List<KnowledgeIndexedChunk> verifiedChunks) {
        var now = now();
        if (!results.lockOwnedVerification(claim.id(), claim.versionId(), sourceId, workerId, now)) {
            throw conflict();
        }
        chunks.registerIndexed(sourceId, claim.versionId(), verifiedChunks, now);
    }

    @Transactional
    public void succeed(KnowledgeIndexJobClaim claim, String workerId, int indexVersion) {
        if (indexVersion < 1 || !results.succeed(claim.id(), claim.versionId(), workerId, indexVersion, now())) {
            throw conflict();
        }
    }

    @Transactional
    public boolean retryAfterDependencyFailure(KnowledgeIndexJobClaim claim, String workerId, String errorCode) {
        var now = now();
        String message = "Knowledge indexing dependency is temporarily unavailable. Retry is limited by the job budget.";
        if (results.scheduleDependencyRetry(claim.id(), claim.versionId(), workerId, claim.retryCount(),
                errorCode, message, now, now.plus(KnowledgeIndexRetryPolicy.delayBeforeRetry(claim.retryCount())))) {
            return true;
        }
        // Exhausted budgets become terminal; lease checks also fence late workers in this fallback.
        return results.fail(claim.id(), claim.versionId(), workerId, errorCode, message, now);
    }

    @Transactional
    public boolean fail(KnowledgeIndexJobClaim claim, String workerId, String errorCode) {
        // Messages are fixed local text; provider exceptions and content are never persisted.
        return results.fail(claim.id(), claim.versionId(), workerId, errorCode,
                "Knowledge indexing failed. Check the error code and retry after resolving the cause.", now());
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The knowledge index job lease or verification state is no longer valid.");
    }
}
