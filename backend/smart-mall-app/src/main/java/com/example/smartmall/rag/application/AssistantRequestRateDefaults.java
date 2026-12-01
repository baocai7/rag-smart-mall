// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入统一策略配置，在检索、引用或限流边界复用参数校验。
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 声明配置缺省时采用的受限默认值。
import org.springframework.boot.context.properties.bind.DefaultValue;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.request-rate")
// 绑定游客与登录用户每小时请求配额，转换为统一限流配置。
public record AssistantRequestRateDefaults(@DefaultValue("20") int guestRequestsPerHour,
        @DefaultValue("100") int userRequestsPerHour) {
    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public AssistantRequestRateDefaults { new AssistantRequestRateLimits(guestRequestsPerHour, userRequestsPerHour); }
    // 把游客与用户请求速率转换为统一领域配置。
    public AssistantRequestRateLimits limits() { return new AssistantRequestRateLimits(guestRequestsPerHour, userRequestsPerHour); }
}
