// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeIndexJobPage：封装KnowledgeIndexJob查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexJobQuery：承载KnowledgeIndexJob经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 KnowledgeIndexJobSummary：索引任务阶段、进度、重试预算、故障和时间信息。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
// 引入 KnowledgeIndexJobRetryState：决定任务是否可重试的状态与预算快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryState;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 Timestamp：Timestamp 提供的类型或方法支持。
import java.sql.Timestamp;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ArrayList：集合、可选值及数据校验。
import java.util.ArrayList;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 用 SQL 完成任务查询、带租约领取、续租、阶段比较更新和预算内重试，失效重领消耗共享重试预算。
public class JdbcKnowledgeIndexJobRepository implements KnowledgeIndexJobRepository {

    // 从 ops_index_job、ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
    private static final String SOURCE_GUARD = """
            FROM ops_index_job j
            INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
            INNER JOIN ai_knowledge_source s ON s.id = v.source_id
            WHERE j.job_type = 'KNOWLEDGE_INDEX' AND s.deleted_at IS NULL
            """;

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeIndexJobRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeIndexJobRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 检查当前用户是否具备知识索引任务管理权限。
    public boolean mayManage(long actor) {
        // 从 sys_user、sys_user_role、sys_role、sys_role_permission 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                    AND r.role_code IN ('CUSTOMER_SERVICE','PRODUCT_OPERATOR','PLATFORM_ADMIN'))
                AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user_role ur
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                  WHERE ur.user_id=? AND p.permission_code IN ('knowledge:manage'))=1
                """,Boolean.class,actor,actor));
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 记录人工重试的当前用户、重试次数和下次执行时间。
    public void auditRetry(long actor,String trace,long jobId,int retryCount,LocalDateTime nextRetryAt) {
        // 按身份和预期状态条件更新 sys_audit_log、sys_user_role、sys_role，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,(SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id
                  WHERE ur.user_id=? AND r.status='ACTIVE' AND r.role_code IN ('PLATFORM_ADMIN','PRODUCT_OPERATOR','CUSTOMER_SERVICE')
                  ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 WHEN 'PRODUCT_OPERATOR' THEN 1 ELSE 2 END LIMIT 1),
                  'KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED','KNOWLEDGE_INDEX_JOB',?,'SUCCESS',
                  JSON_OBJECT('status','RETRY_WAIT','retryCount',?,'nextRetryAt',?))
                """,IdWorker.getId(),trace,actor,actor,Long.toString(jobId),retryCount,nextRetryAt.toString());
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 根据业务可见性与可选条件查询总数和一页数据。
    public KnowledgeIndexJobPage findPage(KnowledgeIndexJobQuery query) {
        // 建立 filters（SQL 过滤绑定参数）：可变结果列表。
        List<Object> filters = new ArrayList<>();
        // 计算并保存 where（SQL 查询约束）：查询共享的知识源可见性约束，防止已删除或不合资格来源混入结果。
        String where = SOURCE_GUARD;
        // 根据知识版本标识判断是否进入本分支（query.versionId() != null)）。
        if (query.versionId() != null) {
            // 更新 where（SQL 查询约束）为" AND j.knowledge_version_id = ?"。
            where += " AND j.knowledge_version_id = ?";
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            filters.add(query.versionId());
        }
        // 根据业务状态判断是否进入本分支（query.status() != null)）。
        if (query.status() != null) {
            // 更新 where（SQL 查询约束）为" AND j.status = ?"。
            where += " AND j.status = ?";
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            filters.add(query.status());
        }
        // 根据查询条件判断是否进入本分支（query.stage() != null)）。
        if (query.stage() != null) {
            // 更新 where（SQL 查询约束）为" AND j.stage = ?"。
            where += " AND j.stage = ?";
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            filters.add(query.stage());
        }
        // 计算并保存 total（总量）：参数化 SQL 查询所得业务记录。
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) " + where,
                // 使用 SQL 过滤绑定参数 的 toArray 处理当前参数，结果用于本段根据业务可见性与可选条件查询总数和一页数据。
                filters.toArray(), Long.class);

        // 建立 arguments（SQL 占位符绑定参数）：可变结果列表。
        List<Object> arguments = new ArrayList<>(filters);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add(query.size());
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add((long) (query.page() - 1) * query.size());
        // 从 当前业务表 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        String sql = """
                SELECT j.id, j.job_no, j.knowledge_version_id, j.stage, j.status,
                       j.progress_percent, j.retry_count, j.max_retry,
                       j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                """ + where + " ORDER BY j.created_at DESC, j.id DESC LIMIT ? OFFSET ?";
        // 计算并保存 items（索引任务阶段、进度、重试预算、故障和时间信息查询结果集合）：参数化 SQL 查询所得业务记录。
        List<KnowledgeIndexJobSummary> items = jdbcTemplate.query(sql,
                // 使用 SQL 占位符绑定参数 的 toArray 处理当前参数，结果用于本段根据业务可见性与可选条件查询总数和一页数据。
                arguments.toArray(), (resultSet, rowNumber) -> mapSummary(resultSet));
        // 返回KnowledgeIndexJobPage 数据。
        return new KnowledgeIndexJobPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 按业务可见性读取指定索引任务详情。
    public KnowledgeIndexJobSummary findDetail(long jobId) {
        // 从 ops_index_job、ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.query("""
                SELECT j.id, j.job_no, j.knowledge_version_id, j.stage, j.status,
                       j.progress_percent, j.retry_count, j.max_retry,
                       j.error_code, j.error_message, j.started_at, j.finished_at,
                       j.created_at, j.updated_at
                  FROM ops_index_job j
                  INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE j.id = ?
                   AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND s.deleted_at IS NULL
                """, resultSet -> resultSet.next() ? mapSummary(resultSet) : null, jobId);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 锁定并领取到期任务，对失效执行重领计入共享预算。
    public List<KnowledgeIndexJobClaim> claimBatch(String workerId, int limit,
            // 声明或接收 now：当前 UTC 时间；leaseUntil：租约失效时间。
            LocalDateTime now, LocalDateTime leaseUntil) {
        // 从 ops_index_job、ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；此次 SELECT 仅读取并加行锁，不修改数据，锁保护后续状态变更，跳过其他执行者已锁定的任务，租约时限隔离迟到 worker，结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        List<ClaimCandidate> candidates = jdbcTemplate.query("""
                SELECT j.id, j.job_no, j.knowledge_version_id, j.stage, j.status,
                       j.retry_count, j.max_retry
                  FROM ops_index_job j
                  INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE j.job_type = 'KNOWLEDGE_INDEX'
                   AND s.deleted_at IS NULL
                   AND s.status = 'ENABLED'
                   AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                   AND j.stage <> 'DONE'
                   AND (
                         j.status = 'PENDING'
                         OR (j.status = 'RETRY_WAIT'
                             AND (j.next_retry_at IS NULL OR j.next_retry_at <= ?))
                         OR (j.status = 'RUNNING'
                             AND (j.lease_until IS NULL OR j.lease_until <= ?))
                   )
                 ORDER BY j.id
                 LIMIT ?
                 FOR UPDATE SKIP LOCKED
                """, (resultSet, rowNumber) -> new ClaimCandidate(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("job_no"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("knowledge_version_id"),
                // 使用 KnowledgeIndexStage（定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段） 的 valueOf 处理当前参数，结果用于本段锁定并领取到期任务，对失效执行重领计入共享预算。
                KnowledgeIndexStage.valueOf(resultSet.getString("stage")),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("status"), resultSet.getInt("retry_count"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getInt("max_retry")), now, now, limit);

        // 建立 claims（一个 worker 领取索引任务后持有的阶段、重试次数和租约快照查询结果集合）：可变结果列表。
        List<KnowledgeIndexJobClaim> claims = new ArrayList<>(candidates.size());
        // 逐项处理一个 worker 领取索引任务后持有的阶段、重试次数和租约快照查询结果集合，当前项为 candidate（待处理候选快照）。
        for (ClaimCandidate candidate : candidates) {
            // 计算并保存 retryCount（已消耗的重试次数）：待处理候选快照的已消耗的重试次数。
            int retryCount = candidate.retryCount();
            // RETRY_WAIT already consumed its retry when it was scheduled. An expired
            // RUNNING attempt did not report a failure, so reclaim must consume it here.
            // 根据待处理候选快照判断是否进入本分支（"RUNNING".equals(candidate.status()))）。
            if ("RUNNING".equals(candidate.status())) {
                // 核对已用重试次数和剩余预算。
                if (retryCount >= candidate.maxRetry()) {
                    // 对耗尽重试预算的失效任务同步登记任务和知识版本失败终态。
                    terminateExpiredLease(candidate, now);
                    // 跳过当前不需要处理的条目，继续检查后续候选。
                    continue;
                }
                // 推进已消耗的重试次数，用于后续边界、序号或预算判断。
                retryCount++;
            }
            // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
            int updated = jdbcTemplate.update("""
                    UPDATE ops_index_job
                       SET status = 'RUNNING', retry_count = ?, next_retry_at = NULL,
                           lease_owner = ?,
                           lease_until = ?,
                           heartbeat_at = ?,
                           started_at = COALESCE(started_at, ?),
                           finished_at = NULL,
                           error_code = NULL,
                           error_message = NULL,
                           updated_at = ?
                     WHERE id = ?
                       AND job_type = 'KNOWLEDGE_INDEX'
                    """, retryCount, workerId, leaseUntil, now, now, now, candidate.id());
            // 根据数据库实际更新行数判断是否进入本分支（updated == 1)）。
            if (updated == 1) {
                // 根据待处理候选快照判断是否进入本分支（candidate.stage() != KnowledgeIndexStage.PENDING）。
                if (candidate.stage() != KnowledgeIndexStage.PENDING
                        // 根据待处理候选快照判断是否进入本分支（candidate.stage() != KnowledgeIndexStage.PARSE)）；此项与上方条件共同决定是否允许继续。
                        && candidate.stage() != KnowledgeIndexStage.PARSE) {
                    // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
                    jdbcTemplate.update("""
                            UPDATE ai_knowledge_version
                               SET status = 'INDEXING', error_code = NULL, error_message = NULL, updated_at = ?
                             WHERE id = ? AND status IN ('INDEXING', 'FAILED')
                            """, now, candidate.versionId());
                }
                // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
                claims.add(new KnowledgeIndexJobClaim(candidate.id(), candidate.jobNo(),
                        // 传入待处理候选快照的知识版本标识，供当前对象映射或边界校验使用。
                        candidate.versionId(), candidate.stage(), retryCount, leaseUntil));
            }
        }
        // 返回集合的不可变副本。
        return List.copyOf(claims);
    }

    // 对耗尽重试预算的失效任务同步登记任务和知识版本失败终态。
    private void terminateExpiredLease(ClaimCandidate candidate, LocalDateTime now) {
        // 计算并保存 code（业务编码或错误码）："KNOWLEDGE_LEASE_EXPIRED"。
        String code = "KNOWLEDGE_LEASE_EXPIRED";
        // 计算并保存 message（错误说明）："Knowledge index worker lease expired and the retry budget is exhausted."。
        String message = "Knowledge index worker lease expired and the retry budget is exhausted.";
        // The candidate is locked by claimBatch's caller transaction. One joined write
        // also keeps the terminal job/version consistent if either row rejects a write.
        // 按身份和预期状态条件更新 ops_index_job、ai_knowledge_version，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        int updated = jdbcTemplate.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'FAILED', j.error_code = ?, j.error_message = ?,
                    j.finished_at = ?, j.updated_at = ?, j.next_retry_at = NULL,
                    j.lease_owner = NULL, j.lease_until = NULL, j.heartbeat_at = NULL,
                    v.status = 'FAILED', v.error_code = ?, v.error_message = ?, v.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND (j.lease_until IS NULL OR j.lease_until <= ?)
                  AND j.retry_count >= j.max_retry
                  AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, code, message, now, now, code, message, now,
                // 传入待处理候选快照的记录标识，供当前对象映射或边界校验使用。
                candidate.id(), candidate.versionId(), now);
        // 根据数据库实际更新行数判断是否进入本分支（updated == 0)）。
        if (updated == 0) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Expired knowledge index lease could not be terminated.");
        }
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 仅为当前持有且未过期的 worker 租约续期。
    public boolean heartbeat(long jobId, String workerId, LocalDateTime now, LocalDateTime leaseUntil) {
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ops_index_job
                   SET lease_until = ?, heartbeat_at = ?, updated_at = ?
                 WHERE id = ?
                   AND job_type = 'KNOWLEDGE_INDEX'
                   AND status = 'RUNNING'
                   AND lease_owner = ?
                   AND lease_until > ?
                """, leaseUntil, now, now, jobId, workerId, now) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 按任务、worker、有效租约及预期阶段比较更新下一阶段。
    public boolean advanceStage(long jobId, String workerId,
            // 声明或接收 expectedStage：比较并更新时的预期阶段。
            com.example.smartmall.knowledge.domain.KnowledgeIndexStage expectedStage,
            // 声明或接收 nextStage：待进入的下一阶段。
            com.example.smartmall.knowledge.domain.KnowledgeIndexStage nextStage,
            // 声明或接收 progressPercent：索引任务完成百分比；now：当前 UTC 时间。
            int progressPercent, LocalDateTime now) {
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ops_index_job
                   SET stage = ?, progress_percent = ?, updated_at = CURRENT_TIMESTAMP(3)
                 WHERE id = ?
                   AND job_type = 'KNOWLEDGE_INDEX'
                   AND status = 'RUNNING'
                   AND lease_owner = ?
                   AND lease_until > ?
                   AND stage = ?
                   AND finished_at IS NULL
                """, nextStage.name(), progressPercent, jobId, workerId, now,
                // 传入比较并更新时的预期阶段的待校验名称，供当前对象映射或边界校验使用。
                expectedStage.name()) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取可用于重试判定的任务状态和预算。
    public KnowledgeIndexJobRetryState findRetryState(long jobId) {
        // 从 ops_index_job、ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.query("""
                SELECT j.status, j.retry_count, j.max_retry
                  FROM ops_index_job j
                  INNER JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE j.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND s.deleted_at IS NULL
                """, resultSet -> resultSet.next()
                // 构造KnowledgeIndexJobRetryState，保存依赖或校验数据快照，供后续业务处理使用。
                ? new KnowledgeIndexJobRetryState(
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getString("status"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getInt("retry_count"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getInt("max_retry"))
                // 为当前构造或调用提供索引任务标识。
                : null, jobId);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 仅在预期计数和可重试状态匹配时安排下次执行。
    public boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt) {
        // 按身份和预期状态条件更新 ops_index_job、ai_knowledge_version、ai_knowledge_source，使用影响行数判断并发是否命中；租约时限隔离迟到 worker，结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ops_index_job j
                  JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                  JOIN ai_knowledge_source s ON s.id = v.source_id
                   SET j.status = 'RETRY_WAIT', j.retry_count = j.retry_count + 1,
                       j.next_retry_at = ?, j.error_code = NULL, j.error_message = NULL,
                       j.finished_at = NULL, j.lease_owner = NULL,
                       j.lease_until = NULL, j.heartbeat_at = NULL,
                       j.updated_at = CURRENT_TIMESTAMP(3)
                 WHERE j.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'FAILED' AND j.retry_count = ?
                   AND j.retry_count < j.max_retry AND j.stage <> 'DONE'
                   AND s.deleted_at IS NULL AND s.status = 'ENABLED'
                   AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, nextRetryAt, jobId, expectedRetryCount) == 1;
    }

    // 把数据库任务列映射为状态、进度、重试和时间摘要。
    private static KnowledgeIndexJobSummary mapSummary(java.sql.ResultSet resultSet)
            // 声明底层 SQL 或文档解析异常，由当前调用边界统一转换。
            throws java.sql.SQLException {
        // 返回索引任务阶段、进度、重试预算、故障和时间信息。
        return new KnowledgeIndexJobSummary(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("job_no"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("knowledge_version_id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("stage"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("status"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getInt("progress_percent"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getInt("retry_count"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getInt("max_retry"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("error_code"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("error_message"),
                // 把可空 SQL 时间戳转换为本地日期时间表示。
                toLocalDateTime(resultSet.getTimestamp("started_at")),
                // 把可空 SQL 时间戳转换为本地日期时间表示。
                toLocalDateTime(resultSet.getTimestamp("finished_at")),
                // 把可空 SQL 时间戳转换为本地日期时间表示。
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                // 把可空 SQL 时间戳转换为本地日期时间表示。
                toLocalDateTime(resultSet.getTimestamp("updated_at")));
    }

    // 把可空 SQL 时间戳转换为本地日期时间表示。
    private static java.time.LocalDateTime toLocalDateTime(Timestamp value) {
        // 返回把可空 SQL 时间戳转换为本地日期时间表示。
        return value == null ? null : value.toLocalDateTime();
    }

    // 加锁取得的任务候选、处理阶段及预算快照。
    private record ClaimCandidate(long id, String jobNo, long versionId,
            // 声明或接收 stage：索引流水线阶段；status：业务状态；retryCount：已消耗的重试次数；maxRetry：最大重试预算。
            KnowledgeIndexStage stage, String status, int retryCount, int maxRetry) {
    }
}
