// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
/** Internal persistence snapshot; HTTP responses must not serialize lease tokens or request hash. */
// 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
public record ProductRebuildJob(long id,String jobNo,String namespace,long requestedBy,String requestHash,
        // 声明或传递sourceGeneration（来源代际）、targetGeneration（目标代际）、embeddingDimensions（索引向量维度）、contractFingerprint（模型契约指纹），保持调用参数与当前业务范围一致。
        int sourceGeneration,int targetGeneration,int embeddingDimensions,String contractFingerprint,
        // 声明或传递maxProducts（确认的商品数量上限）、maxEmbeddingCalls（确认的模型调用上限）、processedCount（已处理商品数）、reservedEmbeddingCalls（已预留模型调用次数）、scanAfterId（已处理的商品扫描游标），保持调用参数与当前业务范围一致。
        int maxProducts,int maxEmbeddingCalls,int processedCount,int reservedEmbeddingCalls,long scanAfterId,
        // 声明或传递status（当前状态）、errorCode（固定错误码）、leaseOwner（租约持有worker标识）、leaseToken（本次领取的随机隔离令牌）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
        String status,String errorCode,String leaseOwner,String leaseToken,LocalDateTime leaseUntil,
        // 声明或传递createdAt（创建时间）、startedAt（分路开始时间）、finishedAt（终态完成时间）、repairProductId（定点修复商品标识）、repairSourceJobId（已发布修复源任务标识），保持调用参数与当前业务范围一致。
        LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt,Long repairProductId,Long repairSourceJobId) {
    // 内部持久化快照中，修复商品与修复源任务必须成对且有效。
    public ProductRebuildJob {
        // 修复商品/来源任务必须同时为空或同时为正，来源任务不能引用当前重建任务自身。
        if((repairProductId==null)!=(repairSourceJobId==null)||repairProductId!=null&&(repairProductId<=0||repairSourceJobId<=0||repairSourceJobId==id))throw new IllegalArgumentException("Invalid repair provenance.");
    }
    // 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
    public ProductRebuildJob(long id,String jobNo,String namespace,long requestedBy,String requestHash,
            // 声明或传递sourceGeneration（来源代际）、targetGeneration（目标代际）、embeddingDimensions（索引向量维度）、contractFingerprint（模型契约指纹），保持调用参数与当前业务范围一致。
            int sourceGeneration,int targetGeneration,int embeddingDimensions,String contractFingerprint,
            // 声明或传递maxProducts（确认的商品数量上限）、maxEmbeddingCalls（确认的模型调用上限）、processedCount（已处理商品数）、reservedEmbeddingCalls（已预留模型调用次数）、scanAfterId（已处理的商品扫描游标），保持调用参数与当前业务范围一致。
            int maxProducts,int maxEmbeddingCalls,int processedCount,int reservedEmbeddingCalls,long scanAfterId,
            // 声明或传递status（当前状态）、errorCode（固定错误码）、leaseOwner（租约持有worker标识）、leaseToken（本次领取的随机隔离令牌）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
            String status,String errorCode,String leaseOwner,String leaseToken,LocalDateTime leaseUntil,
            // 声明或传递createdAt（创建时间）、startedAt（分路开始时间）、finishedAt（终态完成时间），保持调用参数与当前业务范围一致。
            LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt){
        // 兼容普通全量重建快照，复用完整构造器并把修复来源字段留空。
        this(id,jobNo,namespace,requestedBy,requestHash,sourceGeneration,targetGeneration,embeddingDimensions,contractFingerprint,
                // 保留原任务预算、进度、租约和时间，仅将两个修复字段置为null。
                maxProducts,maxEmbeddingCalls,processedCount,reservedEmbeddingCalls,scanAfterId,status,errorCode,leaseOwner,leaseToken,leaseUntil,createdAt,startedAt,finishedAt,null,null);
    }
    // 根据持久化修复商品标识判断任务是否为定点修复。
    public boolean isRepair(){return repairProductId!=null;}
}
