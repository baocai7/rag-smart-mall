// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 定义助手入口开关检查；兼容构造器使用的 allowAll 不执行实际拦截。
public interface AssistantEntryGate {
    // 检查当前请求是否满足入口或额度策略，拒绝时由实现抛出业务异常。
    void check(boolean guide);

    /** For legacy explicit constructors only; production wiring injects the persisted gate. */
    // 提供显式兼容构造器使用的空操作检查器；调用时不会执行实际限制。
    static AssistantEntryGate allowAll(){return guide->{};}
}
