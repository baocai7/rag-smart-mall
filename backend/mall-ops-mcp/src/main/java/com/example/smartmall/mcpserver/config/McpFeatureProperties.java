// 声明 com.example.smartmall.mcpserver.config 包，归属部署与组件配置。
package com.example.smartmall.mcpserver.config;

// 引入 ConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 将指定前缀下的配置绑定到当前类型。
@ConfigurationProperties(prefix = "mall-ops-mcp")
// 绑定独立 MCP 服务的工具开关；此配置本身不代表传输端点已开放。
public record McpFeatureProperties(boolean toolsEnabled) {
}
