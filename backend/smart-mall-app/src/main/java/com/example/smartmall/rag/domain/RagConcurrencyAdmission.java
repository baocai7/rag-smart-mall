package com.example.smartmall.rag.domain;

/** Reserves owner and model capacity for one RAG generation. */
public interface RagConcurrencyAdmission {

    Permit acquire(ConversationOwner owner);

    interface Permit extends AutoCloseable {
        @Override
        void close();
    }
}
