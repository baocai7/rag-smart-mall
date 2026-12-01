package com.example.smartmall.rag.domain;

// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

/** Persistence port for redacted traces, ranked hits and answer citations. */
// 写入已脱敏的 RAG 追踪、排序命中与回答引用，供问题定位及历史回溯。
public interface RagObservabilityRepository {

    // 使用 tracePk 保存一次请求的安全追踪记录。
    void insertTrace(long tracePk, RagTraceRecord trace);

    // 将候选命中列表关联到同一追踪主键，保留排序和所选标记。
    void insertRetrievalHits(long tracePk, List<RetrievalHitSnapshot> hits);

    // 把回答引用关联到最终助手消息，固定当时引用的来源快照。
    void insertCitations(long messageId, List<CitationSnapshot> citations);
}
