// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

/** One answer's evidence/citation ceiling; does not require filling the quota. */
// 保存单次回答的引用上限，并将有效范围限制为 1 至 10。
public record AnswerCitationLimit(int maxCitations) {
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public AnswerCitationLimit {
        // 检查 `maxCitations < 1 || maxCitations > 10`；条件满足时拒绝当前输入或状态。
        if(maxCitations<1 || maxCitations>10)throw new IllegalArgumentException("maxCitations must be between 1 and 10.");
    }
}
