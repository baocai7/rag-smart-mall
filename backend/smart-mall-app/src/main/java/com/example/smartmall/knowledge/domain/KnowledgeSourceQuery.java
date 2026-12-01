// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 承载KnowledgeSource经校验的筛选条件与有界分页参数。
public record KnowledgeSourceQuery(
        // 声明或接收 productId：关联商品标识。
        Long productId,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 page：页码。
        int page,
        // 声明或接收 size：每页条数。
        int size) {
}
