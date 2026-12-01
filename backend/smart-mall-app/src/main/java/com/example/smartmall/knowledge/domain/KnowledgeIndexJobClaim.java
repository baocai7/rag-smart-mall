// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

/** A worker-owned lease over one knowledge indexing job. */
// 一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
public record KnowledgeIndexJobClaim(
        // 声明或接收 id：记录标识。
        long id,
        // 声明或接收 jobNo：索引任务业务编号。
        String jobNo,
        // 声明或接收 versionId：知识版本标识。
        long versionId,
        // 声明或接收 stage：索引流水线阶段。
        KnowledgeIndexStage stage,
        // 声明或接收 retryCount：已消耗的重试次数。
        int retryCount,
        // 声明或接收 leaseUntil：租约失效时间。
        LocalDateTime leaseUntil) {
}
