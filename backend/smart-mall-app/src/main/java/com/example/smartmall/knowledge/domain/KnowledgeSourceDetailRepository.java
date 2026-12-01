// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义KnowledgeSourceDetail的持久化访问契约。
public interface KnowledgeSourceDetailRepository {

    // 读取未删除知识源及历史版本数量和生效版本摘要。
    KnowledgeSourceSummary findById(long id);
}
