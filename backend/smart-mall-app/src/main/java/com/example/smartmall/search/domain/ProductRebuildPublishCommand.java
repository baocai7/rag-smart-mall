// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Explicit publication of the reviewed job, never an arbitrary index name. */
// 对已审阅重建任务发起发布的明确确认，绑定源代际、目标代际和契约指纹。
public record ProductRebuildPublishCommand(int sourceGeneration,int targetGeneration,String contractFingerprint,String confirmation) {
    // 发布输入绑定明确的源代际、目标代际、模型契约和确认词。
    public ProductRebuildPublishCommand {
        // 源代际必须为正，目标代际必须更新，契约指纹必须存在。
        if(sourceGeneration<1||targetGeneration<=sourceGeneration||contractFingerprint==null
                // 契约指纹为64位小写摘要，并且确认词必须是PUBLISH。
                ||!contractFingerprint.matches("[0-9a-f]{64}")||!"PUBLISH".equals(confirmation))
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Invalid product rebuild publication confirmation.");
    }
}
