package com.example.smartmall.rag.application;

import java.util.List;

/** Application-facing retrieval port; search index types do not cross into the RAG module. */
public interface RagKnowledgeRetrievalPort {

    RetrievalResult retrieve(String text, String productId);

    record RetrievalResult(int candidateCount, long durationMs, Decision decision) {
        public RetrievalResult {
            if (candidateCount < 0 || durationMs < 0 || decision == null) {
                throw new IllegalArgumentException("RAG retrieval result is invalid.");
            }
        }
    }

    record Decision(DecisionType type, List<Candidate> selected, String reason) {
        public Decision {
            if (type == null || selected == null) {
                throw new IllegalArgumentException("RAG retrieval decision is invalid.");
            }
            selected = List.copyOf(selected);
        }
    }

    enum DecisionType { ALLOW, CLARIFY, REFUSED }

    record Candidate(String sourceId, String versionId, String chunkId, Integer pageFrom,
            Integer pageTo, String contentHash, String quote, double score, boolean activeAndVerified,
            String productId, String content, String sourceTitle, Integer sourceVersion) {

        public Candidate(String sourceId, String versionId, String chunkId, Integer pageFrom,
                Integer pageTo, String contentHash, String quote, double score, boolean activeAndVerified) {
            this(sourceId, versionId, chunkId, pageFrom, pageTo, contentHash, quote, score,
                    activeAndVerified, null, quote, null, null);
        }
    }
}
