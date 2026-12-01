// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 知识源基础信息、乐观锁版本和内容版本统计。
public record KnowledgeSourceSummary(
        // 声明或接收 id：记录标识。
        long id,
        // 声明或接收 sourceCode：知识源业务编码。
        String sourceCode,
        // 声明或接收 productId：关联商品标识。
        Long productId,
        // 声明或接收 sourceType：知识源类型。
        String sourceType,
        // 声明或接收 title：知识标题。
        String title,
        // 声明或接收 description：知识源说明。
        String description,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 version：版本信息。
        int version,
        // 声明或接收 versionCount：知识源历史版本数量。
        long versionCount,
        // 声明或接收 activeVersionNo：当前生效内容版本号。
        Integer activeVersionNo,
        // 声明或接收 updatedAt：最近更新时间。
        LocalDateTime updatedAt) {
}
