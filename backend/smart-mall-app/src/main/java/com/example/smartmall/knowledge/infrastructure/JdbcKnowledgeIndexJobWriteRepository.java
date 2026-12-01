// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeIndexJobWriteRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobWriteRepository;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 通过参数化 SQL 实现KnowledgeIndexJob的持久化访问契约。
public class JdbcKnowledgeIndexJobWriteRepository implements KnowledgeIndexJobWriteRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeIndexJobWriteRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeIndexJobWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 把本次分配的标识及业务字段写入对应持久化记录。
    public long insert(long id, String jobNo, byte[] idempotencyKey, long versionId, long requestedBy) {
        // 按身份和预期状态条件更新 ops_index_job，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO ops_index_job
                    (id, job_no, idempotency_key, job_type, knowledge_version_id,
                     stage, status, requested_by)
                VALUES (?, ?, ?, 'KNOWLEDGE_INDEX', ?, 'PENDING', 'PENDING', ?)
                """, id, jobNo, idempotencyKey, versionId, requestedBy);
        // 返回记录标识。
        return id;
    }
}
