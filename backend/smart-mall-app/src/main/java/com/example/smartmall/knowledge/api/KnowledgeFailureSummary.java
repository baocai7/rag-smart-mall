// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 Map：集合、可选值及数据校验。
import java.util.Map;

/** Public failure vocabulary shared by version and task responses; stored diagnostics are never input. */
// 由已知错误码映射的固定公开诊断，不直接透传历史存储的异常内容。
record KnowledgeFailureSummary(String code, String message) {
    // 使用 Map 的 ofEntries 处理当前参数，结果用于本段业务约束校验。
    private static final Map<String, String> SAFE_ERRORS = Map.ofEntries(
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_PARSE_FAILED", "Knowledge document could not be parsed."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_NEEDS_REVIEW", "Knowledge document requires manual review."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("UNSUPPORTED_DOCUMENT", "Knowledge document format is unsupported."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_SIZE_LIMIT", "Knowledge document exceeds the size limit."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_TYPE_MISMATCH", "Knowledge document type could not be verified."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_PAGE_LIMIT", "Knowledge document exceeds the page limit."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_CHARACTER_LIMIT", "Knowledge document exceeds the character limit."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_INDEX_TIMEOUT", "Knowledge indexing timed out."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("MODEL_DAILY_CALL_LIMIT", "The daily model call limit has been reached."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("MODEL_QUOTA_EXHAUSTED", "The model quota has been exhausted."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("EMBEDDING_DIMENSION_MISMATCH", "Embedding dimensions do not match the index."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("EMBEDDING_UNAVAILABLE", "Embedding service is currently unavailable."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_DEPENDENCY_UNAVAILABLE", "Knowledge indexing dependencies are currently unavailable."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_INDEX_FAILED", "Knowledge indexing could not be completed."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_LEASE_EXPIRED", "Knowledge index worker lease expired and the retry budget is exhausted."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("DOCUMENT_READ_FAILED", "Knowledge document could not be read."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_FILE_UNAVAILABLE", "Knowledge file is currently unavailable."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_FILE_INVALID", "Knowledge file metadata is invalid."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_FILE_MISMATCH", "Knowledge file does not match its metadata."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_INLINE_CONTENT_INVALID", "Inline knowledge content could not be verified."),
            // 使用 Map 的 entry 处理当前参数，结果用于本段业务约束校验。
            Map.entry("KNOWLEDGE_SOURCE_DISABLED", "Knowledge source is disabled."));

    // 只把允许的完整历史错误码映射为固定公开诊断。
    static KnowledgeFailureSummary fromStoredCode(String storedCode) {
        // 条件 storedCode == null) return new KnowledgeFailureSummary(null, null); 决定当前分支；满足时返回由已知错误码映射的固定公开诊断，不直接透传历史存储的异常内容。
        if (storedCode == null) return new KnowledgeFailureSummary(null, null);
        // 计算并保存 code（业务编码或错误码）：SAFE_ERRORS.containsKey(storedCode) ? storedCode : "KNOWLEDGE_INDEX_FAILED"。
        String code = SAFE_ERRORS.containsKey(storedCode) ? storedCode : "KNOWLEDGE_INDEX_FAILED";
        // 返回由已知错误码映射的固定公开诊断，不直接透传历史存储的异常内容。
        return new KnowledgeFailureSummary(code, SAFE_ERRORS.get(code));
    }
}
