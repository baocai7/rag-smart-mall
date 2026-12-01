// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

// 商品增量事件与索引任务的联合存储端口，领取、续租、失败和完成必须受租约保护。
public interface ProductOutboxRepository {
    // 批量锁定并领取可处理商品事件，为当前worker分配独立租约令牌。
    List<ProductOutboxClaim> claimBatch(String workerId, int limit, int maxRetries,
            // 声明或传递now（当前UTC时间）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
            LocalDateTime now, LocalDateTime leaseUntil);

    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    boolean heartbeat(ProductOutboxClaim claim, String workerId,
            // 声明或传递now（当前UTC时间）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
            LocalDateTime now, LocalDateTime leaseUntil);

    // 在当前租约仍有效时记录固定失败原因，并按已有策略安排重试或终止任务。
    boolean fail(ProductOutboxClaim claim, String workerId, ProductIndexFailure failure,
            // 声明或传递now（当前UTC时间）、nextAttemptAt（下次自动尝试时间），保持调用参数与当前业务范围一致。
            LocalDateTime now, LocalDateTime nextAttemptAt);

    // 锁定并确认当前事件和任务租约仍归此worker持有。
    boolean lockOwnedClaim(ProductOutboxClaim claim, String workerId, LocalDateTime now);

    // 只在租约仍有效时确认任务结果并清除租约状态。
    boolean complete(ProductOutboxClaim claim, String workerId, LocalDateTime now);
}
