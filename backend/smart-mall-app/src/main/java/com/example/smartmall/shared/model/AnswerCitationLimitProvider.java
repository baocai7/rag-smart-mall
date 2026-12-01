// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 提供当前生效的回答引用上限，隔离配置的存储来源。
public interface AnswerCitationLimitProvider {
    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    AnswerCitationLimit current();
}
