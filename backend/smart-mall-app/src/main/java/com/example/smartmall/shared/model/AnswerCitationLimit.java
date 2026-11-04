package com.example.smartmall.shared.model;

/** One answer's evidence/citation ceiling; does not require filling the quota. */
public record AnswerCitationLimit(int maxCitations) {
    public AnswerCitationLimit {
        if(maxCitations<1 || maxCitations>10)throw new IllegalArgumentException("maxCitations must be between 1 and 10.");
    }
}
