package com.example.smartmall.embedding.domain;

// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

/** Provider-neutral boundary for batch text embeddings. */
// 批量文本向量化端口：业务侧依赖此接口，不依赖供应商 HTTP 协议。
public interface EmbeddingClient {

    // 按输入文本的索引返回向量，供商品或知识检索构建向量表示。
    List<EmbeddingVector> embed(List<String> texts);

    /** Maximum input count accepted by one provider request. */
    // 给调用方暴露单批容量；实现可按具体模型下调。
    default int maxBatchSize() {
        // 默认一批最多十条，避免调用方发送过大的向量化请求。
        return 10;
    }
}
