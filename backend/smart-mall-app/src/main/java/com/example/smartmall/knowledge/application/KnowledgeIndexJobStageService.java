package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStagePolicy;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists one guarded pipeline transition for a worker-owned knowledge index job. */
@Service
public class KnowledgeIndexJobStageService {

    private final KnowledgeIndexJobRepository repository;

    public KnowledgeIndexJobStageService(KnowledgeIndexJobRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public KnowledgeIndexStage advance(long jobId, KnowledgeIndexStage current,
            KnowledgeIndexStage next, int progressPercent) {
        KnowledgeIndexStagePolicy.advance(current, next);
        if (progressPercent < 0 || progressPercent > 100) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "progressPercent must be between 0 and 100.");
        }
        if (!repository.advanceStage(jobId, current, next, progressPercent)) {
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The knowledge index job stage changed before this transition was committed.");
        }
        return next;
    }
}
