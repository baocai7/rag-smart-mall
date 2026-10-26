package com.example.smartmall.mcp.domain;

public record McpToolRegistryEntry(
        long id,
        String toolCode,
        String name,
        String description,
        boolean readonly,
        String toolStatus,
        int versionNo,
        String inputSchema,
        String outputSchema,
        String endpointCode,
        int timeoutMs,
        int retryLimit,
        int concurrencyLimit,
        int cacheTtlSeconds,
        String redactionRulesJson,
        String roleCode) {
}
