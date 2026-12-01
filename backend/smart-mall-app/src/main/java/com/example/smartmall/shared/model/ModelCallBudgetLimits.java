// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

/** Limits count HTTP attempts, including retries; zero blocks new attempts. */
// 保存聊天及向量模型日调用上限，并校验额度范围。
public record ModelCallBudgetLimits(int chatCalls, int embeddingCalls) {
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public ModelCallBudgetLimits {
        // 检查 `chatCalls < 0 || chatCalls > 1000000 || embeddingCalls < 0 || embeddingCalls > 1000000`；条件满足时拒绝当前输入或状态。
        if (chatCalls < 0 || chatCalls > 1_000_000 || embeddingCalls < 0 || embeddingCalls > 1_000_000) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Daily model call limits must be between 0 and 1000000.");
        }
    }
}
