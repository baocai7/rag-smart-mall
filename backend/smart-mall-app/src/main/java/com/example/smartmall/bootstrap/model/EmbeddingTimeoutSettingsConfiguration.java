// 声明 com.example.smartmall.bootstrap.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.bootstrap.model;

// 引入 EmbeddingProperties，用于项目内模块类型。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 EmbeddingRequestTimeoutDefaults，用于项目内模块类型。
import com.example.smartmall.shared.model.EmbeddingRequestTimeoutDefaults;
// 引入 *，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.*;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods=false)
// 为向量模型客户端提供部署层请求超时默认值。
public class EmbeddingTimeoutSettingsConfiguration {
    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 将向量模型部署配置中的请求超时包装为共享默认值。
    EmbeddingRequestTimeoutDefaults deploymentEmbeddingRequestTimeout(EmbeddingProperties properties) {
        // 创建并返回 EmbeddingRequestTimeoutDefaults 结果，字段值由当前表达式给出。
        return new EmbeddingRequestTimeoutDefaults(properties.requestTimeout());
    }
}
