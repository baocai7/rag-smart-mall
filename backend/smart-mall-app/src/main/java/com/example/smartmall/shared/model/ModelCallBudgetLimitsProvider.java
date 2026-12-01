// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 提供当前生效的模型日调用上限。
public interface ModelCallBudgetLimitsProvider {
    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    ModelCallBudgetLimits current();
}
