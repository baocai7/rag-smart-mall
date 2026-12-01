package com.example.smartmall.rag.domain;

/** A redacted ranked candidate returned by one retriever in the current trace. */
// 单次检索的脱敏命中快照，记录排序、相关性与是否进入提示词。
public record RetrievalHitSnapshot(
        // 检索器类型，用于区分不同召回来源。
        String retrieverType,
        // 该检索器内的命中排序。
        int rankNo,
        // 知识片段 ID，可回溯检索命中位置。
        Long chunkId,
        // 知识来源标识。
        Long sourceId,
        // 当时使用的知识版本 ID。
        Long knowledgeVersionId,
        // 关联商品标识，未限定商品时允许为空。
        Long productId,
        // 命中相关性评分。
        double score,
        // 是否最终被选入模型提示词。
        boolean selectedForPrompt,
        // 来源页码，非分页来源可为空。
        Integer pageNo,
        // 内容摘要，用于追踪正文版本。
        String contentHash,
        // 结构化业务元数据，不能视作公开原文直接输出。
        String metadataJson) {
}
