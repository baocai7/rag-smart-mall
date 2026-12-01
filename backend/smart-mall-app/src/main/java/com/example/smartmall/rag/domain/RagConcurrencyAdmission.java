package com.example.smartmall.rag.domain;

/** Reserves owner and model capacity for one RAG generation. */
// 为单次 RAG 生成预留所有者和模型并发容量，许可证释放与执行生命周期配对。
public interface RagConcurrencyAdmission {

    // 按会话所有者申请生成容量，额度不足由实现拒绝。
    Permit acquire(ConversationOwner owner);

    // 许可证可用于 try-with-resources，确保异常路径也释放并发占位。
    interface Permit extends AutoCloseable {
        // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
        @Override
        // 归还本次申请的并发容量；具体实现负责释放语义。
        void close();
    }
}
