// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 引入 Duration，用于时间表示与可替换时钟。
import java.time.Duration;

/** Current scan policy for all pending orders; not a per-order frozen payment deadline. */
// 保存订单待付款保留分钟数，要求范围为 5 至 120 分钟且时间精确到整分钟。
public record OrderPaymentRetention(int orderRetentionMinutes) {
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public OrderPaymentRetention {
        // 检查 `orderRetentionMinutes < 5 || orderRetentionMinutes > 120`；条件满足时拒绝当前输入或状态。
        if (orderRetentionMinutes < 5 || orderRetentionMinutes > 120) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Order payment retention must be 5 to 120 whole minutes.");
        }
    }

    // 将传入对象转换为当前层使用的结果结构，逐项映射所需字段。
    public static OrderPaymentRetention from(Duration duration) {
        // 根据 `duration == null || duration.getNano() != 0 || duration.getSeconds() % 60 != 0 || duration.getSeconds() < 300…` 决定是否执行此分支。
        if (duration == null || duration.getNano() != 0 || duration.getSeconds() % 60 != 0
                // 将当前条件作为另一种可接受情况：duration.getSeconds() < 300 || duration.getSeconds() > 7200) {。
                || duration.getSeconds() < 300 || duration.getSeconds() > 7200) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Order payment retention must be 5 to 120 whole minutes.");
        }
        // 创建并返回 OrderPaymentRetention 结果，字段值由当前表达式给出。
        return new OrderPaymentRetention((int) duration.toMinutes());
    }

    // 将订单保留分钟数转换为 Duration。
    public Duration duration() { return Duration.ofMinutes(orderRetentionMinutes); }
}
