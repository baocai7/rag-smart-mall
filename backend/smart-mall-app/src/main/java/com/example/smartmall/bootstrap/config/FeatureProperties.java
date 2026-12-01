// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 ConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 将指定前缀下的配置绑定到当前类型。
@ConfigurationProperties(prefix = "smart-mall.features")
// 承载部署时的业务功能开关；开关值由 Spring 配置绑定。
public record FeatureProperties(
        // 定义记录字段 exchangeEnabled（exchangeEnabled），类型为 boolean。
        boolean exchangeEnabled,
        // 定义记录字段 mcpEnabled（mcpEnabled），类型为 boolean。
        boolean mcpEnabled,
        // 定义记录字段 p2Enabled（p2Enabled），类型为 boolean。
        boolean p2Enabled) {
}
