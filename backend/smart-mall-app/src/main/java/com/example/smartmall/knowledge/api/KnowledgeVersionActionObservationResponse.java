package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeVersionActionObservation;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record KnowledgeVersionActionObservationResponse(String observation, Receipt receipt,
        String observedVersionStatus, int observedSourceVersion) {
    public record Receipt(String auditId, OffsetDateTime recordedAt, KnowledgeVersionActionResponse result) { }
    public static KnowledgeVersionActionObservationResponse from(KnowledgeVersionActionObservation value) {
        var receipt = value.receipt();
        return new KnowledgeVersionActionObservationResponse(value.observation(), receipt == null ? null : new Receipt(
                Long.toString(receipt.auditId()), receipt.recordedAt().atOffset(ZoneOffset.UTC),
                KnowledgeVersionActionResponse.from(receipt.result())), value.observedVersionStatus(), value.observedSourceVersion());
    }
}
