// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 引入 ConfigurationProperties，供本文件的业务数据访问或测试协作使用。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 把声明前缀下的配置绑定到该记录。
@ConfigurationProperties(prefix = "smart-mall.trade.checkout-preview")
// 绑定结算预览的有效期配置并拒绝超出支持范围的时长。
public record CheckoutPreviewProperties(Duration ttl) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public CheckoutPreviewProperties {
        // 预览有效期必须提供且严格大于零，否则在配置绑定阶段拒绝启动。
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Checkout preview TTL must be positive");
        }
        // 当按精确十进制金额比较得到的大小关系大于0 这一固定数值时处理此分支。
        if (ttl.compareTo(Duration.ofMinutes(15)) > 0) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Checkout preview TTL must not exceed 15 minutes");
        }
    }
}
