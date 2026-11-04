package com.example.smartmall.knowledge.domain;

import java.time.LocalDateTime;

/** A historical commit receipt and a separately observed current state. */
public record KnowledgeVersionActionObservation(String observation, Receipt receipt,
        String observedVersionStatus, int observedSourceVersion) {
    public record Receipt(long auditId, LocalDateTime recordedAt, KnowledgeVersionActionResult result) { }
}
