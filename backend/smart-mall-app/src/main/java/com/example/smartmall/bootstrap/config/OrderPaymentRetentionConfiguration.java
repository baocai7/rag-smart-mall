package com.example.smartmall.bootstrap.config;

import com.example.smartmall.shared.model.OrderPaymentRetention;
import com.example.smartmall.trade.infrastructure.OrderTimeoutProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OrderTimeoutProperties.class)
public class OrderPaymentRetentionConfiguration {
    @Bean OrderPaymentRetention orderPaymentRetentionDefault(OrderTimeoutProperties properties) {
        return OrderPaymentRetention.from(properties.pendingPaymentTimeout());
    }
}
