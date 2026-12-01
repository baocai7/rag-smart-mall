// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 引入 OrderPaymentRetention，用于订单支付保留时长策略，供超时任务按本批固定截止时间扫描。
import com.example.smartmall.shared.model.OrderPaymentRetention;
// 引入 ConfigurationProperties，供本文件的业务数据访问或测试协作使用。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 把声明前缀下的配置绑定到该记录。
@ConfigurationProperties(prefix = "smart-mall.trade.order-timeout")
// 绑定订单超时扫描开关保留时长和批量大小，并在构造时校验配置边界。
public record OrderTimeoutProperties(
        // 声明是否启用该定时任务。
        boolean enabled,
        // 声明待支付订单保留时长。
        Duration pendingPaymentTimeout,
        // 声明单次扫描最多处理的订单数。
        int batchSize) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public OrderTimeoutProperties {
        // 将业务对象映射为接口传输结构。
        OrderPaymentRetention.from(pendingPaymentTimeout);
        // 当单次扫描最多处理的订单数小于1 这一固定数值，或单次扫描最多处理的订单数大于1000 这一固定数值时处理此分支。
        if (batchSize < 1 || batchSize > 1000) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Order timeout batch size must be between 1 and 1000");
        }
    }
}
