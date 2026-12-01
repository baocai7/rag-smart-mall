// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入Duration，表达UTC业务时间、日期范围或持续时间。
import java.time.Duration;

// 人工重试规则：只允许失败任务和死亡事件在预算内重试；等待时间按30秒指数增长，最高15分钟。
public final class ProductIndexJobRetryPolicy {

    // 失败后初始等待30秒。
    private static final long BASE_DELAY_SECONDS = 30;
    // 指数退避最长等待15分钟。
    private static final long MAX_DELAY_SECONDS = 15 * 60;

    // 注入ProductIndexJobRetryPolicy所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    private ProductIndexJobRetryPolicy() {
    }

    // 只有失败任务且关联事件已死亡、剩余重试预算足够时才允许人工重试。
    public static boolean canRetry(String status, String outboxStatus, int retryCount, int maxRetry) {
        // 返回本步骤结果：只有失败任务且关联事件已死亡、剩余重试预算足够时才允许人工重试。
        return "FAILED".equals(status) && "DEAD".equals(outboxStatus)
                // 重试次数必须非负且尚小于正数上限，才能重新安排任务。
                && retryCount >= 0 && maxRetry > 0 && retryCount < maxRetry;
    }

    // 计算30秒起步、指数增长且最高15分钟的重试等待时间。
    public static Duration delayBeforeRetry(int retryCount) {
        // 负重试次数属于状态异常，不能参与指数退避。
        if (retryCount < 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("retryCount must not be negative");
        }
        // 指数倍率为2的retryCount次方，指数最多取5，避免移位溢出；最终等待仍受15分钟上限限制。
        long multiplier = 1L << Math.min(retryCount, 5);
        // 返回本步骤结果：计算30秒起步、指数增长且最高15分钟的重试等待时间。
        return Duration.ofSeconds(Math.min(MAX_DELAY_SECONDS, BASE_DELAY_SECONDS * multiplier));
    }
}
