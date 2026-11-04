package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;
import java.util.Optional;

public interface KnowledgeVersionLifecycleRepository {
    String currentPublisherRole(long actorId);

    Optional<KnowledgeVersionPublication> findPublication(long versionId);

    KnowledgeVersionActionResult activate(KnowledgeVersionPublication verified, int expectedSourceVersion,
            long actorId, String traceId, boolean rollback, LocalDateTime now, KnowledgeVersionActionConsent consent);

    KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion,
            long actorId, String traceId, LocalDateTime now, KnowledgeVersionActionConsent consent);
}
