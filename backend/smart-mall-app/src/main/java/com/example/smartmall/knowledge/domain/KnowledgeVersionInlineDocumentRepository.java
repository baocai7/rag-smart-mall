package com.example.smartmall.knowledge.domain;

import java.util.Optional;

public interface KnowledgeVersionInlineDocumentRepository {

    Optional<KnowledgeVersionInlineDocument> findInlineDocument(long versionId);
}
