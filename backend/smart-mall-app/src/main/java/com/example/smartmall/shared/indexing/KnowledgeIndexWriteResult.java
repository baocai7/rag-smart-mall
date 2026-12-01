// 声明 com.example.smartmall.shared.indexing 包，归属跨模块索引契约。
package com.example.smartmall.shared.indexing;

// 携带知识索引实际写入位置、版本和分块数量。
public record KnowledgeIndexWriteResult(String physicalIndex, String versionId, int chunkCount) {
}
