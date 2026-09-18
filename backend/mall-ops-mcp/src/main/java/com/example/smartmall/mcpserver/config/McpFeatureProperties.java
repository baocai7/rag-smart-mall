package com.example.smartmall.mcpserver.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mall-ops-mcp")
public record McpFeatureProperties(boolean toolsEnabled) {
}
