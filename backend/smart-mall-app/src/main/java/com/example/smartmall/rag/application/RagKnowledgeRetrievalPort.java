package com.example.smartmall.rag.application;

import java.util.List;

/** Application-facing retrieval port; search index types do not cross into the RAG module. */
public interface RagKnowledgeRetrievalPort {

    RetrievalResult retrieve(String text, String productId);

    /** Explicit per-answer snapshot for composed retrievals; adapters may expand their bounded RRF window. */
    default RetrievalResult retrieve(String text,String productId,com.example.smartmall.shared.model.AnswerCitationLimit limit) {
        java.util.Objects.requireNonNull(limit,"limit");
        var result=retrieve(text,productId);
        return new RetrievalResult(result.candidateCount(),result.durationMs(),new Decision(result.decision().type(),
                result.decision().selected().stream().limit(limit.maxCitations()).toList(),result.decision().reason()));
    }

    default RetrievalResult retrieve(String text,String productId,com.example.smartmall.shared.model.RagRetrievalPolicy policy) {
        java.util.Objects.requireNonNull(policy,"policy");
        var result=retrieve(text,productId,policy.citations());
        if(result.decision().type()!=DecisionType.ALLOW)return result;
        var selected=result.decision().selected().stream()
                .filter(c->Double.isFinite(c.score()) && c.score()>=policy.retrieval().minimumScore()).toList();
        return new RetrievalResult(result.candidateCount(),result.durationMs(),new Decision(
                selected.isEmpty()?DecisionType.CLARIFY:DecisionType.ALLOW,selected,
                selected.isEmpty()?"Evidence does not meet the captured threshold.":result.decision().reason()));
    }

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
