// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeIndexStagePolicy：用明确的相邻阶段表约束索引状态推进，并要求 DONE 且验证通过才具备激活资格。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStagePolicy;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** Persists one guarded pipeline transition for a worker-owned knowledge index job. */
// 注册由 Spring 注入的业务服务。
@Service
// 校验流水线只能前进一步，通过 worker、当前阶段和租约条件原子推进进度。
public class KnowledgeIndexJobStageService {

    // 声明或接收 repository：索引任务查询、领取与租约仓储。
    private final KnowledgeIndexJobRepository repository;

    // 构造KnowledgeIndexJobStageService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexJobStageService(KnowledgeIndexJobRepository repository) {
        // 保存构造依赖：索引任务查询、领取与租约仓储。
        this.repository = repository;
    }

    // 使用事务。
    @Transactional
    // 校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
    public KnowledgeIndexStage advance(long jobId, String workerId, KnowledgeIndexStage current,
            // 声明 next，承载当前方法或结果结构的对应业务数据。
            KnowledgeIndexStage next, int progressPercent) {
        // 计算并保存 normalizedWorkerId（校验后的 worker 标识）：workerId == null ? "" : workerId.trim()（本次领取任务的唯一 worker 标识）。
        String normalizedWorkerId = workerId == null ? "" : workerId.trim();
        // 根据校验后的 worker 标识判断是否进入本分支（normalizedWorkerId.isEmpty() || normalizedWorkerId.length() > 128)）。
        if (normalizedWorkerId.isEmpty() || normalizedWorkerId.length() > 128) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "workerId must contain 1 to 128 characters.");
        }
        // 校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        KnowledgeIndexStagePolicy.advance(current, next);
        // 根据索引任务完成百分比判断是否进入本分支（progressPercent < 0 || progressPercent > 100)）。
        if (progressPercent < 0 || progressPercent > 100) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "progressPercent must be between 0 and 100.");
        }
        // 根据校验后的 worker 标识判断是否进入本分支（!repository.advanceStage(jobId, normalizedWorkerId, current, next,）。
        if (!repository.advanceStage(jobId, normalizedWorkerId, current, next,
                // 传入LocalDateTime的当前 UTC 时间，供当前对象映射或边界校验使用。
                progressPercent, java.time.LocalDateTime.now(java.time.ZoneOffset.UTC))) {
            // 当前状态或并发版本与预期不符。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The knowledge index job stage changed before this transition was committed.");
        }
        // 返回next。
        return next;
    }
}
