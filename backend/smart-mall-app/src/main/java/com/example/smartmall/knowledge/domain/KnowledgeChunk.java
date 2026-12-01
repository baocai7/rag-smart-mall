// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 含原始页码、正文和摘要的分块结果。
public record KnowledgeChunk(int chunkNo, Integer pageNumber, String content, String contentHash) {
}
