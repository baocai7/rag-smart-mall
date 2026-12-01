// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Autowired：Autowired 提供的类型或方法支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** Internal worker boundary for claiming and renewing knowledge index jobs. */
// 注册由 Spring 注入的业务服务。
@Service
// 校验 worker 身份和领取批量，在事务内领取任务或续租，租约失效时拒绝继续。
public class KnowledgeIndexJobWorkerService {

    // 任务默认租约有效期为六十秒。
    static final int DEFAULT_LEASE_SECONDS = 60;
    // 单次最多领取一百个索引任务。
    static final int MAX_BATCH_SIZE = 100;

    // 声明或接收 repository：索引任务查询、领取与租约仓储。
    private final KnowledgeIndexJobRepository repository;
    // 声明或接收 leaseDuration：领取租约的有效时长。
    private final Duration leaseDuration;

    // 由 Spring 选择并注入构造依赖。
    @Autowired
    // 构造KnowledgeIndexJobWorkerService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexJobWorkerService(KnowledgeIndexJobRepository repository) {
        // 复用本类型主构造器，补上默认解析器版本或超时配置。
        this(repository, Duration.ofSeconds(DEFAULT_LEASE_SECONDS));
    }

    // 构造KnowledgeIndexJobWorkerService，保存依赖或校验数据快照，供后续业务处理使用。
    KnowledgeIndexJobWorkerService(KnowledgeIndexJobRepository repository, Duration leaseDuration) {
        // 根据领取租约的有效时长判断是否进入本分支（leaseDuration == null || leaseDuration.isZero() || leaseDuration.isNegative())）。
        if (leaseDuration == null || leaseDuration.isZero() || leaseDuration.isNegative()) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("leaseDuration must be positive");
        }
        // 保存构造依赖：索引任务查询、领取与租约仓储。
        this.repository = repository;
        // 保存构造依赖：领取租约的有效时长。
        this.leaseDuration = leaseDuration;
    }

    // 使用事务。
    @Transactional
    // 校验领取条件后取得唯一、有限有效期的处理租约。
    public List<KnowledgeIndexJobClaim> claim(String workerId, int limit) {
        // 计算并保存 normalizedWorkerId（校验后的 worker 标识）：normalizeWorkerId(workerId)（本次领取任务的唯一 worker 标识）。
        String normalizedWorkerId = normalizeWorkerId(workerId);
        // 根据本轮最多返回或领取的条数判断是否进入本分支（limit < 1 || limit > MAX_BATCH_SIZE)）。
        if (limit < 1 || limit > MAX_BATCH_SIZE) {
            // 请求参数校验失败的错误。
            throw validation("limit must be between 1 and " + MAX_BATCH_SIZE + ".");
        }
        // 计算并保存 now（当前 UTC 时间）：now()（当前 UTC 时间）。
        LocalDateTime now = now();
        // 返回锁定并领取到期任务，对失效执行重领计入共享预算。
        return repository.claimBatch(normalizedWorkerId, limit, now, now.plus(leaseDuration));
    }

    // 使用事务。
    @Transactional
    // 仅为当前持有且未过期的 worker 租约续期。
    public void heartbeat(long jobId, String workerId) {
        // 计算并保存 normalizedWorkerId（校验后的 worker 标识）：normalizeWorkerId(workerId)（本次领取任务的唯一 worker 标识）。
        String normalizedWorkerId = normalizeWorkerId(workerId);
        // 计算并保存 now（当前 UTC 时间）：now()（当前 UTC 时间）。
        LocalDateTime now = now();
        // 根据校验后的 worker 标识判断是否进入本分支（!repository.heartbeat(jobId, normalizedWorkerId, now, now.plus(leaseDuration)))）。
        if (!repository.heartbeat(jobId, normalizedWorkerId, now, now.plus(leaseDuration))) {
            // 当前状态或并发版本与预期不符。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The knowledge index job lease is no longer owned by this worker.");
        }
    }

    // 规范化 worker 标识并要求长度为 1 到 128 字符。
    private String normalizeWorkerId(String workerId) {
        // 计算并保存 normalized（规范化后的值）：workerId == null ? "" : workerId.trim()（本次领取任务的唯一 worker 标识）。
        String normalized = workerId == null ? "" : workerId.trim();
        // 根据规范化后的值判断是否进入本分支（normalized.isEmpty() || normalized.length() > 128)）。
        if (normalized.isEmpty() || normalized.length() > 128) {
            // 请求参数校验失败的错误。
            throw validation("workerId must contain 1 to 128 characters.");
        }
        // 返回规范化后的值。
        return normalized;
    }

    // 读取 UTC 时间用于数据库状态或租约比较。
    private LocalDateTime now() {
        // 返回LocalDateTime中的当前 UTC 时间。
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    // 构造请求参数校验失败的错误。
    private ApiException validation(String message) {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
