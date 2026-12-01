// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 重试请求受理后的任务状态和下次可执行时间。
public record KnowledgeIndexJobRetryResult(
        // 声明或接收 jobId：索引任务标识。
        long jobId,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 nextRetryAt：允许下次重试的时间。
        LocalDateTime nextRetryAt) {
}
