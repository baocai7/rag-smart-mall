package com.example.smartmall.shared.model;

import java.util.Objects;

/** One coherent configuration observation, captured before an answer's knowledge retrieval stage. */
public record RagRetrievalPolicy(AnswerCitationLimit citations, KnowledgeRetrievalSettings retrieval) {
    public RagRetrievalPolicy { Objects.requireNonNull(citations); Objects.requireNonNull(retrieval); }
    public static RagRetrievalPolicy defaults() { return new RagRetrievalPolicy(new AnswerCitationLimit(5),KnowledgeRetrievalSettings.defaults()); }
}
