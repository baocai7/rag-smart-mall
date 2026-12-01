// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 知识检索渠道：BM25表示词项相关度召回，KNN表示向量近邻召回。
public enum KnowledgeSearchRetriever {
    // BM25表示倒排词项相关度召回。
    BM25,
    // KNN表示向量近邻召回。
    KNN
}
