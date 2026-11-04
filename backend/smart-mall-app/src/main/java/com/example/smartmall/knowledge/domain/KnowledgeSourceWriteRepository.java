package com.example.smartmall.knowledge.domain;

public interface KnowledgeSourceWriteRepository extends KnowledgeSourceDetailRepository {

    void auditSource(long actorId, String actorRole, String traceId, String action,
            KnowledgeSourceSummary before, KnowledgeSourceSummary after);

    boolean productAvailable(long productId);

    void insert(long id, String sourceCode, Long productId, String sourceType,
            String title, String description, long createdBy);

    boolean updateProduct(long id, Long productId, int expectedVersion);

    boolean hasVersion(long id);

    boolean updateMetadata(long id, String sourceType, String title, String description,
            int expectedVersion);

    boolean updateStatus(long id, String status, int expectedVersion);

    void failUnfinishedIndexJobs(long sourceId, java.time.LocalDateTime now);
}
