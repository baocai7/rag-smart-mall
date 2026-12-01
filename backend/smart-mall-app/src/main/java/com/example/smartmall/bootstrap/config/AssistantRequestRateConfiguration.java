// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 AssistantRequestRateDefaults，用于项目内模块类型。
import com.example.smartmall.rag.application.AssistantRequestRateDefaults;
// 引入 AssistantRequestRateLimits，用于项目内模块类型。
import com.example.smartmall.shared.model.AssistantRequestRateLimits;
// 引入 EnableConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 *，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.*;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 使用 EnableConfigurationProperties 元数据，按注解参数配置当前类型、方法或字段。
@EnableConfigurationProperties(AssistantRequestRateDefaults.class)
// 把部署时配置的游客和用户小时请求上限暴露给限流组件。
public class AssistantRequestRateConfiguration {
    // 把方法返回的对象注册为 Spring 组件。
    @Bean AssistantRequestRateLimits assistantRequestRateDefaults(AssistantRequestRateDefaults defaults) { return defaults.limits(); }
}
