// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 使用 FunctionalInterface 元数据，按注解参数配置当前类型、方法或字段。
@FunctionalInterface
// 提供当前生效的游客和用户小时请求额度。
public interface AssistantRequestRateLimitsProvider {
    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    AssistantRequestRateLimits current();
}
