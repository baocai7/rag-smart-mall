package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;
import java.util.Optional;

public interface KnowledgeVersionLifecycleRepository {
    Optional<KnowledgeVersionPublication> findPublication(long versionId);

    KnowledgeVersionActionResult activate(KnowledgeVersionPublication verified, int expectedSourceVersion,
            long actorId, String actorRole, String traceId, boolean rollback, LocalDateTime now);

    KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion,
            long actorId, String actorRole, String traceId, LocalDateTime now);
}
