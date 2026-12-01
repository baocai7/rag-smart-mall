// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

/** Lease-fenced database writes for verified chunks and job terminal states. */
// 定义KnowledgeIndexJob的持久化访问契约。
public interface KnowledgeIndexJobResultRepository {
    // 锁定知识源并核对任务、版本、worker 和有效租约的验证写入资格。
    boolean lockOwnedVerification(long jobId, long versionId, long sourceId, String workerId, LocalDateTime now);

    // 验证索引版本有效后，在租约保护下提交索引任务成功终态。
    boolean succeed(long jobId, long versionId, String workerId, int indexVersion, LocalDateTime now);

    // 在当前状态和租约约束下登记处理失败。
    boolean fail(long jobId, long versionId, String workerId, String errorCode, String message, LocalDateTime now);

    // 在有效租约和剩余重试预算内持久安排依赖故障重试。
    boolean scheduleDependencyRetry(long jobId, long versionId, String workerId, int expectedRetryCount,
            // 声明或接收 errorCode：稳定业务错误码；message：错误说明；now：当前 UTC 时间；nextRetryAt：允许下次重试的时间。
            String errorCode, String message, LocalDateTime now, LocalDateTime nextRetryAt);
}
