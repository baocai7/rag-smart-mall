// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 决定任务是否可重试的状态与预算快照。
public record KnowledgeIndexJobRetryState(
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 retryCount：已消耗的重试次数。
        int retryCount,
        // 声明或接收 maxRetry：最大重试预算。
        int maxRetry) {
}
