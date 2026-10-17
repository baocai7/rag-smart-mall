package com.example.smartmall.rag.domain;

import java.util.List;

/** Persistence port for redacted traces, ranked hits and answer citations. */
public interface RagObservabilityRepository {

    void insertTrace(long tracePk, RagTraceRecord trace);

    void insertRetrievalHits(long tracePk, List<RetrievalHitSnapshot> hits);

    void insertCitations(long messageId, List<CitationSnapshot> citations);
}
