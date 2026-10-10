package com.example.smartmall.knowledge.domain;

import java.util.Optional;

public interface KnowledgeVersionFileRepository {

    Optional<KnowledgeVersionFile> findActiveFile(long versionId);
}
