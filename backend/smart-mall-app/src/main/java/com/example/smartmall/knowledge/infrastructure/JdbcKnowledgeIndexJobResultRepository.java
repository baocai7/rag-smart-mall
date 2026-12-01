// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeIndexJobResultRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobResultRepository;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 使用事务。
@Transactional
// 锁定知识源并以任务、版本和 worker 租约条件保护结果写入，防止迟到 worker 覆盖新状态。
public class JdbcKnowledgeIndexJobResultRepository implements KnowledgeIndexJobResultRepository {
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;

    // 构造JdbcKnowledgeIndexJobResultRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeIndexJobResultRepository(JdbcTemplate jdbc) {
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc = jdbc;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 锁定知识源并核对任务、版本、worker 和有效租约的验证写入资格。
    public boolean lockOwnedVerification(long jobId, long versionId, long sourceId,
            // 声明或接收 workerId：本次领取任务的唯一 worker 标识；now：当前 UTC 时间。
            String workerId, LocalDateTime now) {
        // 根据知识版本标识判断是否进入本分支（!lockSourceForVersion(versionId, sourceId, true)) return false;）；满足时返回不成立。
        if (!lockSourceForVersion(versionId, sourceId, true)) return false;
        // 从 ops_index_job、ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；此次 SELECT 仅读取并加行锁，不修改数据，锁保护后续状态变更，租约时限隔离迟到 worker，结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return !jdbc.query("""
                SELECT j.id FROM ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                JOIN ai_knowledge_source s ON s.id = v.source_id
                WHERE j.id = ? AND v.id = ? AND s.id = ?
                  AND j.job_type = 'KNOWLEDGE_INDEX' AND j.status = 'RUNNING'
                  AND j.stage IN ('VERIFY', 'SWITCH_ALIAS') AND j.finished_at IS NULL
                  AND j.lease_owner = ? AND j.lease_until > ?
                  AND v.status = 'INDEXING' AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                FOR UPDATE
                """, (rs, row) -> rs.getLong(1), jobId, versionId, sourceId, workerId, now).isEmpty();
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 验证索引版本有效后，在租约保护下提交索引任务成功终态。
    public boolean succeed(long jobId, long versionId, String workerId, int indexVersion, LocalDateTime now) {
        // 根据知识版本标识判断是否进入本分支（!lockSourceForVersion(versionId, null, true)) return false;）；满足时返回不成立。
        if (!lockSourceForVersion(versionId, null, true)) return false;
        // 按身份和预期状态条件更新 ops_index_job、ai_knowledge_version、ai_knowledge_source、ai_knowledge_chunk，使用影响行数判断并发是否命中；租约时限隔离迟到 worker，结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                JOIN ai_knowledge_source s ON s.id = v.source_id
                SET j.status = 'SUCCEEDED', j.stage = 'DONE', j.progress_percent = 100,
                    j.target_version = ?, j.error_code = NULL, j.error_message = NULL,
                    j.lease_owner = NULL, j.lease_until = NULL, j.next_retry_at = NULL,
                    j.finished_at = ?, j.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND j.stage = 'SWITCH_ALIAS'
                  AND j.lease_owner = ? AND j.lease_until > ? AND j.finished_at IS NULL
                  AND v.status = 'INDEXING' AND v.chunk_count > 0
                  AND s.status = 'ENABLED' AND s.deleted_at IS NULL
                  AND (SELECT COUNT(*) FROM ai_knowledge_chunk c
                       WHERE c.knowledge_version_id = v.id AND c.source_id = v.source_id
                         AND c.status = 'INDEXED') = v.chunk_count
                """, indexVersion, now, now, jobId, versionId, workerId, now) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 在当前状态和租约约束下登记处理失败。
    public boolean fail(long jobId, long versionId, String workerId, String errorCode,
            // 声明或接收 message：错误说明；now：当前 UTC 时间。
            String message, LocalDateTime now) {
        // 根据知识版本标识判断是否进入本分支（!lockSourceForVersion(versionId, null, false)) return false;）；满足时返回不成立。
        if (!lockSourceForVersion(versionId, null, false)) return false;
        // 按身份和预期状态条件更新 ops_index_job、ai_knowledge_version，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbc.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'FAILED', j.error_code = ?, j.error_message = ?,
                    j.finished_at = ?, j.updated_at = ?, j.lease_owner = NULL, j.lease_until = NULL,
                    j.next_retry_at = NULL,
                    v.status = 'FAILED', v.error_code = ?, v.error_message = ?, v.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND j.lease_owner = ? AND j.lease_until > ?
                  AND j.finished_at IS NULL AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, errorCode, message, now, now, errorCode, message, now,
                // 声明或接收 versionId：知识版本标识；now：当前 UTC 时间；0：0。
                jobId, versionId, workerId, now) > 0;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 在有效租约和剩余重试预算内持久安排依赖故障重试。
    public boolean scheduleDependencyRetry(long jobId, long versionId, String workerId, int expectedRetryCount,
            // 声明或接收 errorCode：稳定业务错误码；message：错误说明；now：当前 UTC 时间；nextRetryAt：允许下次重试的时间。
            String errorCode, String message, LocalDateTime now, LocalDateTime nextRetryAt) {
        // 根据知识版本标识判断是否进入本分支（!lockSourceForVersion(versionId, null, true)) return false;）；满足时返回不成立。
        if (!lockSourceForVersion(versionId, null, true)) return false;
        // 按身份和预期状态条件更新 ops_index_job、ai_knowledge_version，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbc.update("""
                UPDATE ops_index_job j
                JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'RETRY_WAIT', j.retry_count = ?, j.next_retry_at = ?,
                    j.error_code = ?, j.error_message = ?, j.finished_at = NULL,
                    j.updated_at = ?, j.lease_owner = NULL, j.lease_until = NULL,
                    v.status = 'FAILED', v.error_code = ?, v.error_message = ?, v.updated_at = ?
                WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status = 'RUNNING' AND j.lease_owner = ? AND j.lease_until > ?
                  AND j.finished_at IS NULL AND j.retry_count = ? AND j.retry_count < j.max_retry
                  AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, expectedRetryCount + 1, nextRetryAt, errorCode, message, now,
                // 声明或接收 message：错误说明；jobId：索引任务标识；workerId：本次领取任务的唯一 worker 标识；expectedRetryCount：预期重试计数；0：0。
                errorCode, message, now, jobId, versionId, workerId, now, expectedRetryCount) > 0;
    }

    // 查明版本所属知识源并锁定，按操作要求确认源仍启用。
    private boolean lockSourceForVersion(long versionId, Long expectedSourceId, boolean requireEnabled) {
        // 计算并保存 sources（知识源查询结果）：参数化 SQL 查询所得业务记录。
        var sources = jdbc.query("SELECT source_id FROM ai_knowledge_version WHERE id = ?",
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                (rs, row) -> rs.getLong(1), versionId);
        // 根据预期知识源标识判断是否进入本分支（sources.isEmpty() || (expectedSourceId != null && !expectedSourceId.equals(sources.getFirst()))) return false;）；满足时返回不成立。
        if (sources.isEmpty() || (expectedSourceId != null && !expectedSourceId.equals(sources.getFirst()))) return false;
        // 计算并保存 enabled（是否启用当前组件）：requireEnabled ? " AND status = 'ENABLED'" : ""（业务状态）。
        String enabled = requireEnabled ? " AND status = 'ENABLED'" : "";
        // 返回参数化 SQL 查询所得业务记录。
        return !jdbc.query("SELECT id FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL"
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                + enabled + " FOR UPDATE", (rs, row) -> rs.getLong(1), sources.getFirst()).isEmpty();
    }
}
