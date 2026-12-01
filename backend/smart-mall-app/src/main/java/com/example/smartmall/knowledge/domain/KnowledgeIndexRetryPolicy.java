// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;

// 只允许预算内的失败任务重试，计算从 30 秒起且受上限约束的指数退避。
public final class KnowledgeIndexRetryPolicy {

    // 重试退避从三十秒开始。
    private static final long BASE_DELAY_SECONDS = 30;
    // 重试退避最长不超过十五分钟。
    private static final long MAX_DELAY_SECONDS = 15 * 60;

    // 构造KnowledgeIndexRetryPolicy，保存依赖或校验数据快照，供后续业务处理使用。
    private KnowledgeIndexRetryPolicy() {
    }

    // 仅失败态且未耗尽重试预算的任务允许再次调度。
    public static boolean canRetry(String status, int retryCount, int maxRetry) {
        // 返回"FAILED".equals(status) && retryCount >= 0 && maxRetry > 0 && retryCount < maxRetry（业务状态、已消耗的重试次数、最大重试预算）。
        return "FAILED".equals(status) && retryCount >= 0 && maxRetry > 0 && retryCount < maxRetry;
    }

    // 计算有上限的指数退避时长，限制重复依赖调用。
    public static Duration delayBeforeRetry(int retryCount) {
        // 核对已用重试次数和剩余预算。
        if (retryCount < 0) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("retryCount must not be negative");
        }
        // 计算并保存 multiplier（multiplier）：1L << Math.min(retryCount, 5)（已消耗的重试次数）。
        long multiplier = 1L << Math.min(retryCount, 5);
        // 返回Duration.ofSeconds(Math.min(MAX_DELAY_SECONDS, BASE_DELAY_SECONDS * multiplier))。
        return Duration.ofSeconds(Math.min(MAX_DELAY_SECONDS, BASE_DELAY_SECONDS * multiplier));
    }
}
