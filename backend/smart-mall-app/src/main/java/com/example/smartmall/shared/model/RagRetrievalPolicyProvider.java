// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 提供当前生效的组合式 RAG 检索策略。
public interface RagRetrievalPolicyProvider {
    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    RagRetrievalPolicy current();
}
