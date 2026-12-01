// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入ProductIndexFailure，用于增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入ProductOutboxClaim，用于商品增量事件领取凭据，随机租约令牌区分同名worker的不同领取批次，防止过期持有者确认结果。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入ProductOutboxRepository，用于商品增量事件与索引任务的联合存储端口，领取、续租、失败和完成必须受租约保护。
import com.example.smartmall.search.domain.ProductOutboxRepository;
// 引入TraceIdGenerator，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入UUID，提供集合、白名单、标识或基础数据工具。
import java.util.UUID;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

/** Product-only dispatcher. Event and job transitions commit or roll back together. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 要求调用方已经开启事务，使相关队列状态一起提交。
@Transactional(propagation = Propagation.MANDATORY)
// 只分发商品事件，事件与索引任务的领取、续租、失败及完成在同一事务内协同推进。
public class JdbcProductOutboxRepository implements ProductOutboxRepository {
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;
    // 将TraceIdGenerator对象作为jobNumbers。
    private final TraceIdGenerator jobNumbers = new TraceIdGenerator();

    // 注入JdbcProductOutboxRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcProductOutboxRepository(JdbcTemplate jdbc) {
        // 保存参数化SQL执行器，供该对象后续业务步骤使用。
        this.jdbc = jdbc;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 批量锁定并领取可处理商品事件，为当前worker分配独立租约令牌。
    public List<ProductOutboxClaim> claimBatch(String workerId, int limit, int maxRetries,
            // 声明或传递now（当前UTC时间）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
            LocalDateTime now, LocalDateTime leaseUntil) {
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        List<Candidate> candidates = jdbc.query("""
                SELECT id, event_id, aggregate_id, aggregate_version, event_type, status, retry_count
                FROM ops_outbox_event
                WHERE aggregate_type = 'PRODUCT'
                  AND event_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE')
                  AND (status = 'NEW'
                    OR (status = 'RETRY_WAIT' AND next_attempt_at <= ?)
                    OR (status = 'PROCESSING' AND (lease_until IS NULL OR lease_until <= ?)))
                ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new Candidate(rs.getLong("id"), rs.getString("event_id"),
                // 从SQL结果行读取aggregate_id、aggregate_version、event_type，按领域字段类型还原当前记录。
                rs.getLong("aggregate_id"), rs.getLong("aggregate_version"), rs.getString("event_type"),
                // 从SQL结果行读取status、retry_count，按领域字段类型还原当前记录。
                rs.getString("status"), rs.getInt("retry_count")), now, now, limit);
        // 创建可追加的claims，按本步骤处理顺序收集数据。
        List<ProductOutboxClaim> claims = new ArrayList<>();
        // 逐日生成闭区间日期，确保没有日志的日期也能补齐零值统计。
        for (Candidate candidate : candidates) {
            // 取得当前已读取的重建任务快照：为商品事件查找或创建对应索引任务，事件重放时复用既有任务。
            Job job = findOrCreateJob(candidate, maxRetries, now);
            // 将累计重试次数作为累计重试次数。
            int retryCount = candidate.retryCount();
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if ("PROCESSING".equals(candidate.status())) {
                // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
                if (retryCount >= job.maxRetry()) {
                    // 把事件与关联索引任务一起写为终止状态，记录固定失败原因。
                    terminal(candidate.id(), job.id(), retryCount, ProductIndexFailure.LEASE_EXPIRED, now);
                    // 此候选已经按前置分支处理完毕，继续扫描下一个事件。
                    continue;
                }
                // 租约恢复作为一次新的重试计入预算，防止失联任务无限领取。
                retryCount++;
            }
            // 计算并保存随机租约隔离令牌，供当前步骤的后续校验或结果组装使用。
            String token = UUID.randomUUID().toString();
            // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
            requireOne(jdbc.update("""
                    UPDATE ops_outbox_event SET status = 'PROCESSING', retry_count = ?,
                      lease_owner = ?, lease_token = ?, lease_until = ?, heartbeat_at = ?,
                      processed_at = NULL, last_error = NULL, updated_at = ? WHERE id = ?
                    """, retryCount, workerId, token, leaseUntil, now, now, candidate.id()));
            // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
            requireOne(jdbc.update("""
                    UPDATE ops_index_job SET status = 'RUNNING', retry_count = ?,
                      stage = 'PENDING', progress_percent = 0, next_retry_at = NULL,
                      lease_owner = ?, lease_until = ?, heartbeat_at = ?,
                      started_at = COALESCE(started_at, ?), finished_at = NULL,
                      error_code = NULL, error_message = NULL, updated_at = ? WHERE id = ?
                    """, retryCount, workerId, leaseUntil, now, now, now, job.id()));
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            claims.add(new ProductOutboxClaim(candidate.id(), candidate.eventId(), job.id(),
                    // 传递商品标识、商品或索引版本、商品变更事件类型，用于当前结果组装或下一步核验。
                    candidate.productId(), candidate.version(), candidate.eventType(), retryCount, token, leaseUntil));
        }
        // 返回claims的不可变副本，避免调用方修改内部结果。
        return List.copyOf(claims);
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    public boolean heartbeat(ProductOutboxClaim claim, String workerId,
            // 声明或传递now（当前UTC时间）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
            LocalDateTime now, LocalDateTime leaseUntil) {
        // 核验当前任务的租约凭据、当前worker标识、当前UTC时间之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!owns(claim, workerId, now)) { return false; }
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_outbox_event SET lease_until = ?, heartbeat_at = ?, updated_at = ? WHERE id = ?
                """, leaseUntil, now, now, claim.outboxId()));
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_index_job SET lease_until = ?, heartbeat_at = ?, updated_at = ? WHERE id = ?
                """, leaseUntil, now, now, claim.jobId()));
        // 返回肯定结果。
        return true;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 在当前租约仍有效时记录固定失败原因，并按已有策略安排重试或终止任务。
    public boolean fail(ProductOutboxClaim claim, String workerId, ProductIndexFailure failure,
            // 声明或传递now（当前UTC时间）、nextAttemptAt（下次自动尝试时间），保持调用参数与当前业务范围一致。
            LocalDateTime now, LocalDateTime nextAttemptAt) {
        // 核验当前任务的租约凭据、当前worker标识、当前UTC时间之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!owns(claim, workerId, now)) { return false; }
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        int maxRetry = jdbc.queryForObject("SELECT max_retry FROM ops_index_job WHERE id = ?",
                // 传递索引任务标识，用于当前结果组装或下一步核验。
                Integer.class, claim.jobId());
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if (!failure.retryable() || claim.retryCount() >= maxRetry) {
            // 把事件与关联索引任务一起写为终止状态，记录固定失败原因。
            terminal(claim.outboxId(), claim.jobId(), claim.retryCount(), failure, now);
        // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
        } else {
            // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
            requireOne(jdbc.update("""
                    UPDATE ops_outbox_event SET status = 'RETRY_WAIT', retry_count = retry_count + 1,
                      next_attempt_at = ?, last_error = ?, lease_owner = NULL, lease_token = NULL,
                      lease_until = NULL, heartbeat_at = NULL, updated_at = ? WHERE id = ?
                    """, nextAttemptAt, failure.name(), now, claim.outboxId()));
            // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
            requireOne(jdbc.update("""
                    UPDATE ops_index_job SET status = 'RETRY_WAIT', retry_count = retry_count + 1,
                      next_retry_at = ?, error_code = ?, error_message = NULL,
                      lease_owner = NULL, lease_until = NULL, heartbeat_at = NULL, updated_at = ? WHERE id = ?
                    """, nextAttemptAt, failure.name(), now, claim.jobId()));
        }
        // 返回肯定结果。
        return true;
    }

    // 检查事件和任务仍由当前worker及本次令牌持有，且租约未到期。
    private boolean owns(ProductOutboxClaim claim, String workerId, LocalDateTime now) {
        // 返回本步骤结果：检查事件和任务仍由当前worker及本次令牌持有，且租约未到期。
        return !jdbc.query("""
                SELECT e.id FROM ops_outbox_event e
                JOIN ops_index_job j ON j.outbox_event_id = e.id
                WHERE e.id = ? AND e.aggregate_type = 'PRODUCT'
                  AND e.status = 'PROCESSING' AND e.lease_owner = ? AND e.lease_token = ?
                  AND e.lease_until > ? AND e.retry_count = ?
                  AND j.id = ? AND j.status = 'RUNNING' AND j.lease_owner = ? AND j.lease_until > ?
                  AND j.job_type = e.event_type AND j.product_id = e.aggregate_id
                  AND j.target_version = e.aggregate_version AND j.retry_count = e.retry_count
                  AND e.aggregate_id = ? AND e.aggregate_version = ? AND e.event_type = ?
                FOR UPDATE
                """, (rs, row) -> rs.getLong(1), claim.outboxId(), workerId, claim.leaseToken(),
                // 传递累计重试次数、索引任务标识，用于当前结果组装或下一步核验。
                now, claim.retryCount(), claim.jobId(), workerId, now,
                // 传递商品标识、事件产生时商品版本、商品变更事件类型，用于当前结果组装或下一步核验。
                claim.productId(), claim.aggregateVersion(), claim.eventType()).isEmpty();
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 锁定并确认当前事件和任务租约仍归此worker持有。
    public boolean lockOwnedClaim(ProductOutboxClaim claim, String workerId, LocalDateTime now) {
        // 返回本步骤结果：锁定并确认当前事件和任务租约仍归此worker持有。
        return owns(claim, workerId, now);
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 只在租约仍有效时确认任务结果并清除租约状态。
    public boolean complete(ProductOutboxClaim claim, String workerId, LocalDateTime now) {
        // 核验当前任务的租约凭据、当前worker标识、当前UTC时间之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!owns(claim, workerId, now)) { return false; }
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_outbox_event SET status = 'PUBLISHED', processed_at = ?, last_error = NULL,
                  lease_owner = NULL, lease_token = NULL, lease_until = NULL, heartbeat_at = NULL,
                  updated_at = ? WHERE id = ?
                """, now, now, claim.outboxId()));
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_index_job SET status = 'SUCCEEDED', stage = 'DONE', progress_percent = 100,
                  finished_at = ?, next_retry_at = NULL, error_code = NULL, error_message = NULL,
                  lease_owner = NULL, lease_until = NULL, heartbeat_at = NULL, updated_at = ? WHERE id = ?
                """, now, now, claim.jobId()));
        // 返回肯定结果。
        return true;
    }

    // 为商品事件查找或创建对应索引任务，事件重放时复用既有任务。
    private Job findOrCreateJob(Candidate candidate, int maxRetries, LocalDateTime now) {
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        List<Job> jobs = jdbc.query("""
                SELECT id, max_retry FROM ops_index_job
                WHERE idempotency_key = UNHEX(SHA2(CONCAT('product-outbox:', ?), 256))
                  AND outbox_event_id = ? AND job_type = ? AND product_id = ? AND target_version = ?
                FOR UPDATE
                """, (rs, row) -> new Job(rs.getLong("id"), rs.getInt("max_retry")),
                // 传递事件业务标识、业务标识、商品变更事件类型、商品标识、商品或索引版本，用于当前结果组装或下一步核验。
                candidate.eventId(), candidate.id(), candidate.eventType(), candidate.productId(), candidate.version());
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (!jobs.isEmpty()) { return jobs.getFirst(); }
        // 生成任务或审计记录主键；标识分配不依赖外部请求传入的任意ID。
        long jobId = IdWorker.getId();
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                INSERT INTO ops_index_job
                  (id, job_no, idempotency_key, job_type, product_id, outbox_event_id,
                   target_version, retry_count, max_retry, created_at, updated_at)
                VALUES (?, ?, UNHEX(SHA2(CONCAT('product-outbox:', ?), 256)), ?, ?, ?, ?, ?, ?, ?, ?)
                """, jobId, "PI-" + jobNumbers.next(), candidate.eventId(), candidate.eventType(),
                // 传递商品标识、业务标识、商品或索引版本、累计重试次数，用于当前结果组装或下一步核验。
                candidate.productId(), candidate.id(), candidate.version(), candidate.retryCount(),
                maxRetries, now, now));
        // 返回Job对象。
        return new Job(jobId, maxRetries);
    }

    // 把事件与关联索引任务一起写为终止状态，记录固定失败原因。
    private void terminal(long outboxId, long jobId, int retryCount,
            // 声明或传递failure（固定任务失败原因）、now（当前UTC时间），保持调用参数与当前业务范围一致。
            ProductIndexFailure failure, LocalDateTime now) {
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_outbox_event SET status = 'DEAD', last_error = ?, retry_count = ?,
                  processed_at = ?, lease_owner = NULL, lease_token = NULL, lease_until = NULL,
                  heartbeat_at = NULL, updated_at = ? WHERE id = ?
                """, failure.name(), retryCount, now, now, outboxId));
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_index_job SET status = 'FAILED', error_code = ?, error_message = NULL,
                  retry_count = ?, finished_at = ?, lease_owner = NULL, lease_until = NULL,
                  heartbeat_at = NULL, updated_at = ? WHERE id = ?
                """, failure.name(), retryCount, now, now, jobId));
    }

    // 要求条件更新恰好命中一行，否则以状态冲突中断当前事务。
    private void requireOne(int count) {
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if (count != 1) { throw new IllegalStateException("Product outbox and index job transition failed."); }
    }

    // 待领取商品事件的业务标识、版本和状态快照。
    private record Candidate(long id, String eventId, long productId, long version,
            // 声明或传递eventType（商品变更事件类型）、status（当前状态）、retryCount（累计重试次数），保持调用参数与当前业务范围一致。
            String eventType, String status, int retryCount) { }

    // 增量索引任务的标识及最大重试次数。
    private record Job(long id, int maxRetry) { }
}
