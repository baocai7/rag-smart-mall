// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 承载KnowledgeIndexJob经校验的筛选条件与有界分页参数。
public record KnowledgeIndexJobQuery(
        // 声明或接收 versionId：知识版本标识。
        Long versionId,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 stage：索引流水线阶段。
        String stage,
        // 声明或接收 page：页码。
        int page,
        // 声明或接收 size：每页条数。
        int size) {
}
