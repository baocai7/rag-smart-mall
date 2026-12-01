// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

/** Reserves one external HTTP attempt. Failed attempts and retries are never refunded. */
// 使用 FunctionalInterface 元数据，按注解参数配置当前类型、方法或字段。
@FunctionalInterface
// 定义聊天或向量模型日调用额度的扣减契约。
public interface ModelCallBudget {
    // 尝试扣减指定模型的日额度；额度不足或依赖故障时由实现方拒绝调用。
    void consume(Kind kind);

    // 区分聊天模型和向量模型，两类调用分别使用各自额度。
    enum Kind { CHAT, EMBEDDING }
}
