// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入统一策略配置，在检索、引用或限流边界复用参数校验。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 用精确十进制表示相似度阈值，避免配置阈值在十进制比较时失真。
import java.math.BigDecimal;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 声明配置缺省时采用的受限默认值。
import org.springframework.boot.context.properties.bind.DefaultValue;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.knowledge-retrieval")
// 绑定知识混合检索默认相似度阈值及 BM25、KNN 候选数量。
public record KnowledgeRetrievalDefaults(@DefaultValue("0.72") BigDecimal similarityThreshold,
        @DefaultValue("10") int bm25TopK,@DefaultValue("10") int knnTopK) {
    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public KnowledgeRetrievalDefaults { new KnowledgeRetrievalSettings(similarityThreshold,bm25TopK,knnTopK); }
    // 把检索阈值和候选窗口配置转换为领域设置。
    public KnowledgeRetrievalSettings settings() { return new KnowledgeRetrievalSettings(similarityThreshold,bm25TopK,knnTopK); }
}
