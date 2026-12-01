// 声明 com.example.smartmall.shared.indexing 包，归属跨模块索引契约。
package com.example.smartmall.shared.indexing;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

/** Cross-module search write payload; it intentionally contains no Elasticsearch types. */
// 承载写入知识索引的文档元数据、文本和向量，并防御性复制向量列表。
public record KnowledgeIndexWriteRequest(
        // 定义记录字段 sourceId（sourceId），类型为 String。
        String sourceId,
        // 定义记录字段 versionId（versionId），类型为 String。
        String versionId,
        // 定义记录字段 productId（productId），类型为 String。
        String productId,
        // 定义记录字段 chunkNo（chunkNo），类型为 int。
        int chunkNo,
        // 定义记录字段 pageFrom（pageFrom），类型为 Integer。
        Integer pageFrom,
        // 定义记录字段 pageTo（pageTo），类型为 Integer。
        Integer pageTo,
        // 定义记录字段 contentHash（contentHash），类型为 String。
        String contentHash,
        // 定义记录字段 content（内容），类型为 String。
        String content,
        // 定义记录字段 embedding（向量），类型为 List<Double>。
        List<Double> embedding) {

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public KnowledgeIndexWriteRequest {
        // 把 `List.copyOf(embedding)` 保存到向量。
        embedding = List.copyOf(embedding);
    }
}
