// 声明 com.example.smartmall.shared.indexing 包，归属跨模块索引契约。
package com.example.smartmall.shared.indexing;

// 记录知识分块编号、检索文档标识和内容哈希，用于核对索引来源。
public record KnowledgeChunkProvenance(int chunkNo, String documentId, String contentHash,
        // 定义记录字段 pageFrom（pageFrom），类型为 Integer。
        Integer pageFrom, Integer pageTo) { }
