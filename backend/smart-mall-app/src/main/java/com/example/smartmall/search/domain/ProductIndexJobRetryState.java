// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 判断能否人工重试所需的任务状态、已重试次数、上限及outbox状态。
public record ProductIndexJobRetryState(
        // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
        String status,
        // 声明或传递retryCount（累计重试次数），保持调用参数与当前业务范围一致。
        int retryCount,
        // 声明或传递maxRetry（最大重试次数），保持调用参数与当前业务范围一致。
        int maxRetry,
        // 声明或传递outboxStatus（关联事件状态），保持调用参数与当前业务范围一致。
        String outboxStatus) {
}
