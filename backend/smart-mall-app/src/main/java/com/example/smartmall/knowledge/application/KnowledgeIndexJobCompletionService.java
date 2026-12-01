// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeChunkWriteRepository：定义含原始页码、正文和摘要的分块结果的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexJobResultRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobResultRepository;
// 引入 KnowledgeIndexedChunk：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
// 引入 KnowledgeIndexRetryPolicy：只允许预算内的失败任务重试，计算从 30 秒起且受上限约束的指数退避。
import com.example.smartmall.knowledge.domain.KnowledgeIndexRetryPolicy;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 在租约保护下登记验证片段、完成索引或安排有预算的依赖故障重试。
public class KnowledgeIndexJobCompletionService {
    // 声明或接收 results：带租约保护的索引任务结果仓储。
    private final KnowledgeIndexJobResultRepository results;
    // 声明或接收 chunks：知识片段来源写入仓储。
    private final KnowledgeChunkWriteRepository chunks;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;

    // 构造KnowledgeIndexJobCompletionService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexJobCompletionService(KnowledgeIndexJobResultRepository results,
            // 声明或接收 chunks：知识片段来源写入仓储；clock：可替换的时间来源。
            KnowledgeChunkWriteRepository chunks, Clock clock) {
        // 保存构造依赖：带租约保护的索引任务结果仓储。
        this.results = results;
        // 保存构造依赖：知识片段来源写入仓储。
        this.chunks = chunks;
        // 保存构造依赖：可替换的时间来源。
        this.clock = clock;
    }

    // 使用事务。
    @Transactional
    // 锁定当前 worker 的验证阶段，再登记已核实的片段来源数据。
    public void registerVerified(KnowledgeIndexJobClaim claim, String workerId, long sourceId,
            // 声明或接收 verifiedChunks：已经通过索引校验的片段集合。
            List<KnowledgeIndexedChunk> verifiedChunks) {
        // 计算并保存 now（当前 UTC 时间）：now()（当前 UTC 时间）。
        var now = now();
        // 根据知识版本标识判断是否进入本分支（!results.lockOwnedVerification(claim.id(), claim.versionId(), sourceId, workerId, now))）。
        if (!results.lockOwnedVerification(claim.id(), claim.versionId(), sourceId, workerId, now)) {
            // 当前状态、身份快照或并发版本不符合预期的冲突错误。
            throw conflict();
        }
        // 幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
        chunks.registerIndexed(sourceId, claim.versionId(), verifiedChunks, now);
    }

    // 使用事务。
    @Transactional
    // 验证索引版本有效后，在租约保护下提交索引任务成功终态。
    public void succeed(KnowledgeIndexJobClaim claim, String workerId, int indexVersion) {
        // 根据可读索引版本判断是否进入本分支（indexVersion < 1 || !results.succeed(claim.id(), claim.versionId(), workerId, indexVersion, now()))）。
        if (indexVersion < 1 || !results.succeed(claim.id(), claim.versionId(), workerId, indexVersion, now())) {
            // 当前状态、身份快照或并发版本不符合预期的冲突错误。
            throw conflict();
        }
    }

    // 使用事务。
    @Transactional
    // 按共享预算安排依赖故障退避重试，预算用尽则进入失败终态。
    public boolean retryAfterDependencyFailure(KnowledgeIndexJobClaim claim, String workerId, String errorCode) {
        // 计算并保存 now（当前 UTC 时间）：now()（当前 UTC 时间）。
        var now = now();
        // 计算并保存 message（错误说明）："Knowledge indexing dependency is temporarily unavailable. Retry is limited by the job budget."。
        String message = "Knowledge indexing dependency is temporarily unavailable. Retry is limited by the job budget.";
        // 核对已用重试次数和剩余预算。
        if (results.scheduleDependencyRetry(claim.id(), claim.versionId(), workerId, claim.retryCount(),
                // 声明或接收 message：错误说明。
                errorCode, message, now, now.plus(KnowledgeIndexRetryPolicy.delayBeforeRetry(claim.retryCount())))) {
            // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
            return true;
        }
        // Exhausted budgets become terminal; lease checks also fence late workers in this fallback.
        // 返回在当前状态和租约约束下登记处理失败。
        return results.fail(claim.id(), claim.versionId(), workerId, errorCode, message, now);
    }

    // 使用事务。
    @Transactional
    // 在当前状态和租约约束下登记处理失败。
    public boolean fail(KnowledgeIndexJobClaim claim, String workerId, String errorCode) {
        // Messages are fixed local text; provider exceptions and content are never persisted.
        // 返回在当前状态和租约约束下登记处理失败。
        return results.fail(claim.id(), claim.versionId(), workerId, errorCode,
                // 为当前构造或调用提供稳定失败分类、业务编码或错误码、操作后快照、异常原始原因、当前 UTC 时间。
                "Knowledge indexing failed. Check the error code and retry after resolving the cause.", now());
    }

    // 读取 UTC 时间用于数据库状态或租约比较。
    private LocalDateTime now() {
        // 返回LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)（可替换的时间来源）。
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict() {
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The knowledge index job lease or verification state is no longer valid.");
    }
}
