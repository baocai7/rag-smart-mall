package com.example.smartmall.shared.model;

import java.math.BigDecimal;

/** Supported knowledge routes remain bounded to ten candidates each. */
public record KnowledgeRetrievalSettings(BigDecimal similarityThreshold, int bm25TopK, int knnTopK) {
    public KnowledgeRetrievalSettings {
        if (similarityThreshold == null || similarityThreshold.signum() < 0
                || similarityThreshold.compareTo(BigDecimal.ONE) > 0
                || similarityThreshold.stripTrailingZeros().scale() > 6
                || bm25TopK < 1 || bm25TopK > 10 || knnTopK < 1 || knnTopK > 10) {
            throw new IllegalArgumentException("Threshold must be 0..1 with at most six decimal places; route topK must be 1..10.");
        }
        similarityThreshold = similarityThreshold.stripTrailingZeros();
    }
    public double minimumScore() { return similarityThreshold.doubleValue(); }
    public static KnowledgeRetrievalSettings defaults() { return new KnowledgeRetrievalSettings(new BigDecimal("0.72"),10,10); }
}
