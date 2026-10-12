package com.example.smartmall.knowledge.domain;

import java.util.Optional;

public interface KnowledgeVersionIndexContextRepository {

    Optional<KnowledgeVersionIndexContext> findByVersionId(long versionId);
}
