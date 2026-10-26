package com.example.smartmall.mcp.domain;

import java.util.List;

public interface McpToolRegistryRepository {
    List<McpToolRegistryEntry> findActive(String roleCode);
}
