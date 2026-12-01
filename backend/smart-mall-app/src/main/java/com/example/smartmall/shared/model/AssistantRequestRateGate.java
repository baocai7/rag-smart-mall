// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

/** Checks a new model-capable HTTP request, never history, GET replay or a pure confirmation. */
// 使用 FunctionalInterface 元数据，按注解参数配置当前类型、方法或字段。
@FunctionalInterface
// 定义助手请求的小时额度检查；兼容构造器可显式使用空操作实现。
public interface AssistantRequestRateGate {
    // 检查当前请求是否满足入口或额度策略，拒绝时由实现抛出业务异常。
    void check(String peerAddress);
    // 提供显式兼容构造器使用的空操作检查器；调用时不会执行实际限制。
    static AssistantRequestRateGate allowAll() { return ignored -> { }; }
}
