// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入UUID，提供集合、白名单、标识或基础数据工具。
import java.util.UUID;
// 全量重建的明确确认输入，绑定预期活跃代际、模型契约指纹和商品/模型调用预算。
public record ProductRebuildCommand(UUID requestId,int expectedActiveGeneration,String expectedContractFingerprint,
        // 声明或传递maxProducts（确认的商品数量上限）、maxEmbeddingCalls（确认的模型调用上限）、confirmation（显式操作确认词），保持调用参数与当前业务范围一致。
        int maxProducts,int maxEmbeddingCalls,String confirmation) {
    // 全量重建输入必须明确幂等键、预期代际、模型契约及两项成本上限。
    public ProductRebuildCommand {
        // 要求正预期代际及64位小写契约指纹，避免把旧预览误用于新模型。
        if(requestId==null || expectedActiveGeneration<1 || expectedContractFingerprint==null || !expectedContractFingerprint.matches("[0-9a-f]{64}")
                // 商品预算为1到10000、模型调用预算为1到40000，并要求REBUILD确认词。
                || maxProducts<1 || maxProducts>10000 || maxEmbeddingCalls<1 || maxEmbeddingCalls>40000 || !"REBUILD".equals(confirmation))throw new IllegalArgumentException("Invalid confirmed rebuild request.");
    }
}
