// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 OrderPaymentRetention，用于项目内模块类型。
import com.example.smartmall.shared.model.OrderPaymentRetention;
// 引入 OrderTimeoutProperties，用于项目内模块类型。
import com.example.smartmall.trade.infrastructure.OrderTimeoutProperties;
// 引入 EnableConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 使用 EnableConfigurationProperties 元数据，按注解参数配置当前类型、方法或字段。
@EnableConfigurationProperties(OrderTimeoutProperties.class)
// 将待付款超时配置转换为统一的订单保留时间值对象。
public class OrderPaymentRetentionConfiguration {
    // 把方法返回的对象注册为 Spring 组件。
    @Bean OrderPaymentRetention orderPaymentRetentionDefault(OrderTimeoutProperties properties) {
        // 返回 `OrderPaymentRetention.from(properties.pendingPaymentTimeout())`，作为当前方法的处理结果。
        return OrderPaymentRetention.from(properties.pendingPaymentTimeout());
    }
}
