// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

/** MySQL provenance row written only after the corresponding ES document was verified. */
// ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
public record KnowledgeIndexedChunk(
        // 声明或接收 chunkNo：从 1 起的片段序号。
        int chunkNo,
        // 声明或接收 pageFrom：片段起始页码。
        Integer pageFrom,
        // 声明或接收 pageTo：片段结束页码。
        Integer pageTo,
        // 声明或接收 tokenCount：估算 token 数。
        int tokenCount,
        // 声明或接收 contentHash：内容摘要。
        String contentHash,
        // 声明 esDocumentId，承载当前方法或结果结构的对应业务数据。
        String esDocumentId) {

    // 构造KnowledgeIndexedChunk，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexedChunk {
        // 根据内容摘要判断是否进入本分支（chunkNo < 1 || tokenCount < 0 || contentHash == null）。
        if (chunkNo < 1 || tokenCount < 0 || contentHash == null
                // 根据内容摘要判断是否进入本分支（!contentHash.matches("[0-9a-fA-F]）；此项与上方条件共同决定是否允许继续。
                || !contentHash.matches("[0-9a-fA-F]{64}")
                // 条件 esDocumentId == null || esDocumentId.isBlank()) 决定当前分支；此项与上方条件共同决定是否允许继续。
                || esDocumentId == null || esDocumentId.isBlank()) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Indexed chunk metadata is invalid.");
        }
        // 根据片段起始页码判断是否进入本分支（(pageFrom == null) != (pageTo == null)）。
        if ((pageFrom == null) != (pageTo == null)
                // 根据片段起始页码判断是否进入本分支（(pageFrom != null && (pageFrom < 1 || pageTo < pageFrom)))）；此项与上方条件共同决定是否允许继续。
                || (pageFrom != null && (pageFrom < 1 || pageTo < pageFrom))) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Indexed chunk page range is invalid.");
        }
        // 更新 contentHash（内容摘要）为contentHash.toLowerCase(java.util.Locale.ROOT)（内容摘要）。
        contentHash = contentHash.toLowerCase(java.util.Locale.ROOT);
        // 更新 esDocumentId（esDocumentId）为esDocumentId.trim()。
        esDocumentId = esDocumentId.trim();
    }
}
