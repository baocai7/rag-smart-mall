// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 声明读取模型调用额度快照的共享接口。
public interface ModelCallBudgetStatusPort {
    // 读取当前测试或适配器关注的计数与状态，构造可比较的快照。
    ModelCallBudgetSnapshot snapshot();
}
