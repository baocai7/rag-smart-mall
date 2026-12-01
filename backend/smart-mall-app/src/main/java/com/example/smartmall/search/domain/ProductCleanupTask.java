// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 清理任务持久化快照，记录被授权UUID、代际、请求者/授权者、尝试次数和租约等内部状态。
public record ProductCleanupTask(long id,String taskNo,String namespace,long sourceJobId,long requestedBy,long authorizedBy,String requestHash,
        // 声明或传递generation（索引代际）、dimensions（向量维度）、indexUuid（索引实例UUID）、previewHash（清理预览指纹）、status（当前状态）、deleteAttempts（累计删除尝试次数）、retryAttempts（本轮删除重试次数）、outcome（本次操作结果）、errorCode（固定错误码），保持调用参数与当前业务范围一致。
        int generation,int dimensions,String indexUuid,String previewHash,String status,int deleteAttempts,int retryAttempts,String outcome,String errorCode,
        // 声明或传递owner（租约持有worker标识）、token（随机租约隔离令牌）、leaseUntil（租约到期时间）、createdAt（创建时间）、startedAt（分路开始时间）、finishedAt（终态完成时间），保持调用参数与当前业务范围一致。
        String owner,String token,LocalDateTime leaseUntil,LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt){
    // 传递目标索引契约，用于当前结果组装或下一步核验。
    public ProductSearchIndexContract index(){return new ProductSearchIndexContract(namespace,generation,dimensions);}
}
