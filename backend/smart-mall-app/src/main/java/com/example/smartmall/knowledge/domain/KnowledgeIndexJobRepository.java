// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 定义KnowledgeIndexJob的持久化访问契约。
public interface KnowledgeIndexJobRepository {

    // 检查当前用户是否具备知识索引任务管理权限。
    boolean mayManage(long actor);

    // 记录人工重试的当前用户、重试次数和下次执行时间。
    void auditRetry(long actor, String trace, long jobId, int retryCount, LocalDateTime nextRetryAt);

    // 根据业务可见性与可选条件查询总数和一页数据。
    KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query);

    // 按业务可见性读取指定索引任务详情。
    KnowledgeIndexJobSummary findDetail(long jobId);

    // 锁定并领取到期任务，对失效执行重领计入共享预算。
    List<KnowledgeIndexJobClaim> claimBatch(String workerId, int limit,
            // 声明或接收 now：当前 UTC 时间；leaseUntil：租约失效时间。
            LocalDateTime now, LocalDateTime leaseUntil);

    // 仅为当前持有且未过期的 worker 租约续期。
    boolean heartbeat(long jobId, String workerId, LocalDateTime now, LocalDateTime leaseUntil);

    // 按任务、worker、有效租约及预期阶段比较更新下一阶段。
    boolean advanceStage(long jobId, String workerId, KnowledgeIndexStage expectedStage,
            // 声明或接收 nextStage：待进入的下一阶段；progressPercent：索引任务完成百分比；now：当前 UTC 时间。
            KnowledgeIndexStage nextStage, int progressPercent, LocalDateTime now);

    // 读取可用于重试判定的任务状态和预算。
    KnowledgeIndexJobRetryState findRetryState(long jobId);

    // 仅在预期计数和可重试状态匹配时安排下次执行。
    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);
}
