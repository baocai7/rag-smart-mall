package com.example.smartmall.rag.domain;

/** Stable route codes used by the RAG orchestrator and trace records. */
public enum RagIntent {
    KNOWLEDGE,
    SEARCH,
    REALTIME_PRODUCT,
    ORDER,
    DELIVERY,
    MIXED,
    HUMAN
}
