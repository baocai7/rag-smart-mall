// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入UUID，提供集合、白名单、标识或基础数据工具。
import java.util.UUID;
/** The model budget covers the selected product; maxProducts bounds the generation copy/scan. */
// 定点修复确认：模型预算只覆盖指定商品，商品总数上限约束整代扫描和其他商品的向量复制。
public record ProductRepairCommand(UUID requestId,long productId,int expectedActiveGeneration,String expectedContractFingerprint,
        // 声明或传递maxProducts（确认的商品数量上限）、maxEmbeddingCalls（确认的模型调用上限）、confirmation（显式操作确认词），保持调用参数与当前业务范围一致。
        int maxProducts,int maxEmbeddingCalls,String confirmation) {
    // 定点修复必须同时确认目标商品、来源代际、模型契约和扫描/调用预算。
    public ProductRepairCommand {
        // 幂等键必须存在，商品和预期活跃代际必须为正，契约指纹必填。
        if(requestId==null||productId<=0||expectedActiveGeneration<1||expectedContractFingerprint==null
                // 契约指纹为64位小写十六进制，整个代际复制最多处理10000个商品。
                ||!expectedContractFingerprint.matches("[0-9a-f]{64}")||maxProducts<1||maxProducts>10000
                // 目标商品模型调用预算限定1到4次，必须显式提供REPAIR确认词。
                ||maxEmbeddingCalls<1||maxEmbeddingCalls>4||!"REPAIR".equals(confirmation))throw new IllegalArgumentException("Invalid confirmed product repair.");
    }
}
