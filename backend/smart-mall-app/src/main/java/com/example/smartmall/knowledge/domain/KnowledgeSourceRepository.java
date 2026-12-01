// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义KnowledgeSource的持久化访问契约。
public interface KnowledgeSourceRepository {

    // 根据业务可见性与可选条件查询总数和一页数据。
    KnowledgeSourcePage findPage(KnowledgeSourceQuery query);
}
