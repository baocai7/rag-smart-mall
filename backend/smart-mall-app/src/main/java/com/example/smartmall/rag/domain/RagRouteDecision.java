package com.example.smartmall.rag.domain;

/** Pure routing output; it authorizes no tool call and performs no external I/O. */
public record RagRouteDecision(
        RagIntent intent,
        RagRiskLevel risk,
        String productId,
        boolean requiresAuthentication,
        boolean requiresRealtimeTool,
        boolean allowed) {
}
