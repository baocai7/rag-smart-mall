// 声明 com.example.smartmall.mcp.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.mcp.domain;

// 表示工具、当前有效版本及一个关联角色的数据库查询行。
public record McpToolRegistryEntry(
        // 定义记录字段 id（id），类型为 long。
        long id,
        // 定义记录字段 toolCode（工具编码），类型为 String。
        String toolCode,
        // 定义记录字段 name（名称），类型为 String。
        String name,
        // 定义记录字段 description（description），类型为 String。
        String description,
        // 定义记录字段 readonly（只读标记），类型为 boolean。
        boolean readonly,
        // 定义记录字段 toolStatus（工具状态），类型为 String。
        String toolStatus,
        // 定义记录字段 versionNo（版本号），类型为 int。
        int versionNo,
        // 定义记录字段 inputSchema（输入约束），类型为 String。
        String inputSchema,
        // 定义记录字段 outputSchema（输出约束），类型为 String。
        String outputSchema,
        // 定义记录字段 endpointCode（端点编码），类型为 String。
        String endpointCode,
        // 定义记录字段 timeoutMs（超时毫秒数），类型为 int。
        int timeoutMs,
        // 定义记录字段 retryLimit（重试次数上限），类型为 int。
        int retryLimit,
        // 定义记录字段 concurrencyLimit（并发上限），类型为 int。
        int concurrencyLimit,
        // 定义记录字段 cacheTtlSeconds（缓存保留秒数），类型为 int。
        int cacheTtlSeconds,
        // 定义记录字段 redactionRulesJson（脱敏规则），类型为 String。
        String redactionRulesJson,
        // 定义记录字段 roleCode（角色编码），类型为 String。
        String roleCode) {
}
