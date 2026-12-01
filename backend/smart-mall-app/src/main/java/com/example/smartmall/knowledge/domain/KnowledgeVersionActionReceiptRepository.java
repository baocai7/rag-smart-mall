// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义KnowledgeVersionActionReceipt的持久化访问契约。
public interface KnowledgeVersionActionReceiptRepository {
    // 读取匹配原始确认内容的历史结果或探测私有对象当前事实。
    KnowledgeVersionActionObservation observe(long actorId, KnowledgeVersionActionConsent consent);
}
