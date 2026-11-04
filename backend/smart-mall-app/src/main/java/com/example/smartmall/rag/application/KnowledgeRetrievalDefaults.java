package com.example.smartmall.rag.application;

import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("smart-mall.rag.knowledge-retrieval")
public record KnowledgeRetrievalDefaults(@DefaultValue("0.72") BigDecimal similarityThreshold,
        @DefaultValue("10") int bm25TopK,@DefaultValue("10") int knnTopK) {
    public KnowledgeRetrievalDefaults { new KnowledgeRetrievalSettings(similarityThreshold,bm25TopK,knnTopK); }
    public KnowledgeRetrievalSettings settings() { return new KnowledgeRetrievalSettings(similarityThreshold,bm25TopK,knnTopK); }
}
