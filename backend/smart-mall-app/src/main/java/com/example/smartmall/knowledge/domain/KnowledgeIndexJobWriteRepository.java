// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义KnowledgeIndexJob的持久化访问契约。
public interface KnowledgeIndexJobWriteRepository {

    // 把本次分配的标识及业务字段写入对应持久化记录。
    long insert(long id, String jobNo, byte[] idempotencyKey, long versionId, long requestedBy);
}
