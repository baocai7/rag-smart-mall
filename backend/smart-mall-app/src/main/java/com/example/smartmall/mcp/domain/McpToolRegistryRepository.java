package com.example.smartmall.mcp.domain;

import java.util.List;

public interface McpToolRegistryRepository {
    boolean mayManage(long actorId);
    List<McpToolRegistryEntry> findActive(String roleCode);
}
