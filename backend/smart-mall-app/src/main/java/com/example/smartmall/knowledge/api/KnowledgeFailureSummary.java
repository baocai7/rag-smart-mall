package com.example.smartmall.knowledge.api;

import java.util.Map;

/** Public failure vocabulary shared by version and task responses; stored diagnostics are never input. */
record KnowledgeFailureSummary(String code, String message) {
    private static final Map<String, String> SAFE_ERRORS = Map.ofEntries(
            Map.entry("DOCUMENT_PARSE_FAILED", "Knowledge document could not be parsed."),
            Map.entry("DOCUMENT_NEEDS_REVIEW", "Knowledge document requires manual review."),
            Map.entry("UNSUPPORTED_DOCUMENT", "Knowledge document format is unsupported."),
            Map.entry("DOCUMENT_SIZE_LIMIT", "Knowledge document exceeds the size limit."),
            Map.entry("DOCUMENT_TYPE_MISMATCH", "Knowledge document type could not be verified."),
            Map.entry("DOCUMENT_PAGE_LIMIT", "Knowledge document exceeds the page limit."),
            Map.entry("DOCUMENT_CHARACTER_LIMIT", "Knowledge document exceeds the character limit."),
            Map.entry("KNOWLEDGE_INDEX_TIMEOUT", "Knowledge indexing timed out."),
            Map.entry("MODEL_DAILY_CALL_LIMIT", "The daily model call limit has been reached."),
            Map.entry("MODEL_QUOTA_EXHAUSTED", "The model quota has been exhausted."),
            Map.entry("EMBEDDING_DIMENSION_MISMATCH", "Embedding dimensions do not match the index."),
            Map.entry("EMBEDDING_UNAVAILABLE", "Embedding service is currently unavailable."),
            Map.entry("KNOWLEDGE_DEPENDENCY_UNAVAILABLE", "Knowledge indexing dependencies are currently unavailable."),
            Map.entry("KNOWLEDGE_INDEX_FAILED", "Knowledge indexing could not be completed."),
            Map.entry("KNOWLEDGE_LEASE_EXPIRED", "Knowledge index worker lease expired and the retry budget is exhausted."),
            Map.entry("DOCUMENT_READ_FAILED", "Knowledge document could not be read."),
            Map.entry("KNOWLEDGE_FILE_UNAVAILABLE", "Knowledge file is currently unavailable."),
            Map.entry("KNOWLEDGE_FILE_INVALID", "Knowledge file metadata is invalid."),
            Map.entry("KNOWLEDGE_FILE_MISMATCH", "Knowledge file does not match its metadata."),
            Map.entry("KNOWLEDGE_INLINE_CONTENT_INVALID", "Inline knowledge content could not be verified."),
            Map.entry("KNOWLEDGE_SOURCE_DISABLED", "Knowledge source is disabled."));

    static KnowledgeFailureSummary fromStoredCode(String storedCode) {
        if (storedCode == null) return new KnowledgeFailureSummary(null, null);
        String code = SAFE_ERRORS.containsKey(storedCode) ? storedCode : "KNOWLEDGE_INDEX_FAILED";
        return new KnowledgeFailureSummary(code, SAFE_ERRORS.get(code));
    }
}
