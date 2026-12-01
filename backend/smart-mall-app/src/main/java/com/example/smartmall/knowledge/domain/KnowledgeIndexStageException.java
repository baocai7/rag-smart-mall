// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 索引任务试图越级或逆序推进时使用的领域异常。
public class KnowledgeIndexStageException extends RuntimeException {

    // 异常序列化兼容标识。
    private static final long serialVersionUID = 1L;

    // 构造KnowledgeIndexStageException，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexStageException(String message) {
        // 为当前构造或调用提供错误说明。
        super(message);
    }
}
