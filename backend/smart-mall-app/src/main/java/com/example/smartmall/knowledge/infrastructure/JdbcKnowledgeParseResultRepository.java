// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeParseResultRepository：定义KnowledgeParse的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeParseResultRepository;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 在 worker 租约仍有效时联动更新解析任务与知识版本的成功、失败或待人工复核状态。
public class JdbcKnowledgeParseResultRepository implements KnowledgeParseResultRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeParseResultRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeParseResultRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析。
    public boolean markParsing(long jobId, long versionId, String workerId, LocalDateTime now) {
        // 按身份和预期状态条件更新 ai_knowledge_version、ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'PARSING', v.error_code = NULL, v.error_message = NULL,
                       v.updated_at = ?, j.stage = 'PARSE', j.progress_percent = 15,
                       j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage IN ('PENDING', 'PARSE')
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status IN ('UPLOADED', 'PARSING', 'FAILED')
                """, now, now, jobId, versionId, workerId, now) > 0;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 保存解析器版本及页数字符数，任务推进到分块阶段。
    public boolean recordSuccess(long jobId, long versionId, String workerId, String parserVersion,
            // 声明或接收 pageCount：文档页数；charCount：文档字符数；now：当前 UTC 时间。
            int pageCount, int charCount, LocalDateTime now) {
        // 按身份和预期状态条件更新 ai_knowledge_version、ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'INDEXING', v.parser_version = ?, v.page_count = ?,
                       v.char_count = ?, v.error_code = NULL, v.error_message = NULL,
                       v.updated_at = ?, j.stage = 'SPLIT', j.progress_percent = 30,
                       j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage = 'PARSE'
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status = 'PARSING'
                """, parserVersion, pageCount, charCount, now, now,
                // 声明或接收 versionId：知识版本标识；now：当前 UTC 时间；0：0。
                jobId, versionId, workerId, now) > 0;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 保存解析统计并把无法自动提取正文的文档标记为需人工复核。
    public boolean recordNeedsReview(long jobId, long versionId, String workerId, String errorCode,
            // 声明或接收 errorMessage：可对外展示的错误说明；parserVersion：文档解析器版本标识；pageCount：文档页数；charCount：文档字符数。
            String errorMessage, String parserVersion, int pageCount, int charCount,
            // 声明或接收 now：当前 UTC 时间。
            LocalDateTime now) {
        // 按身份和预期状态条件更新 ai_knowledge_version、ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'NEEDS_REVIEW', v.parser_version = ?, v.page_count = ?,
                       v.char_count = ?, v.error_code = ?, v.error_message = ?,
                       v.updated_at = ?, j.status = 'CANCELLED',
                       j.error_code = ?, j.error_message = ?,
                       j.lease_owner = NULL, j.lease_until = NULL,
                       j.finished_at = ?, j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage = 'PARSE'
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status = 'PARSING'
                """, parserVersion, pageCount, charCount, errorCode, errorMessage, now,
                // 声明或接收 errorMessage：可对外展示的错误说明；now：当前 UTC 时间。
                errorCode, errorMessage, now, now,
                // 声明或接收 versionId：知识版本标识；now：当前 UTC 时间；0：0。
                jobId, versionId, workerId, now) > 0;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 在有效 worker 租约保护下保存固定解析失败码和说明。
    public boolean recordFailure(long jobId, long versionId, String workerId, String errorCode,
            // 声明或接收 errorMessage：可对外展示的错误说明；now：当前 UTC 时间。
            String errorMessage, LocalDateTime now) {
        // 按身份和预期状态条件更新 ai_knowledge_version、ops_index_job，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_version v
                INNER JOIN ops_index_job j ON j.knowledge_version_id = v.id
                   SET v.status = 'FAILED', v.error_code = ?, v.error_message = ?,
                       v.updated_at = ?, j.status = 'FAILED',
                       j.error_code = ?, j.error_message = ?,
                       j.lease_owner = NULL, j.lease_until = NULL,
                       j.finished_at = ?, j.updated_at = ?
                 WHERE j.id = ? AND v.id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                   AND j.status = 'RUNNING' AND j.stage = 'PARSE'
                   AND j.lease_owner = ? AND j.lease_until > ?
                   AND v.status = 'PARSING'
                """, errorCode, errorMessage, now, errorCode, errorMessage, now, now,
                // 声明或接收 versionId：知识版本标识；now：当前 UTC 时间；0：0。
                jobId, versionId, workerId, now) > 0;
    }
}
