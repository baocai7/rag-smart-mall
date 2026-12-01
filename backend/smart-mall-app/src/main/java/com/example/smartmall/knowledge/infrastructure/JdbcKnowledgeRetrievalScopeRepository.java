// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeRetrievalScopePort：定义知识检索前从 MySQL 读取已启用、已生效且片段登记完整的版本范围。
import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

/** MySQL guard excludes drafts, disabled sources and incomplete chunk registrations. */
// 注册数据库适配器并应用持久化异常转换。
@Repository
// 以 MySQL 事实限定可检索版本，排除草稿、停用知识源和未完整登记的片段。
public class JdbcKnowledgeRetrievalScopeRepository implements KnowledgeRetrievalScopePort {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeRetrievalScopeRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeRetrievalScopeRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 只返回源已启用、版本已生效且索引片段登记完整的版本标识。
    public List<String> findVerifiedActiveVersionIds(String sourceId, String productId, int limit) {
        // 根据本轮最多返回或领取的条数判断是否进入本分支（limit < 1 || limit > 10_000)）。
        if (limit < 1 || limit > 10_000) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Knowledge retrieval scope limit must be between 1 and 10000.");
        }
        // 从 ai_knowledge_version、ai_knowledge_source、ai_knowledge_chunk 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        StringBuilder sql = new StringBuilder("""
                SELECT v.id
                  FROM ai_knowledge_version v
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE v.status = 'ACTIVE'
                   AND s.status = 'ENABLED'
                   AND s.deleted_at IS NULL
                   AND v.chunk_count > 0
                   AND (SELECT COUNT(*)
                          FROM ai_knowledge_chunk c
                         WHERE c.knowledge_version_id = v.id
                           AND c.source_id = v.source_id
                           AND c.status = 'INDEXED') = v.chunk_count
                """);
        // 建立 arguments（SQL 占位符绑定参数）：可变结果列表。
        java.util.ArrayList<Object> arguments = new java.util.ArrayList<>();
        // 根据知识源标识判断是否进入本分支（sourceId != null)）。
        if (sourceId != null) {
            // 追加参数化 SQL 条件或排序分页约束。
            sql.append(" AND v.source_id = ?");
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            arguments.add(sourceId);
        }
        // 根据关联商品标识判断是否进入本分支（productId != null)）。
        if (productId != null) {
            // 追加参数化 SQL 条件或排序分页约束。
            sql.append(" AND (s.product_id IS NULL OR s.product_id = ?)");
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            arguments.add(productId);
        }
        // 追加参数化 SQL 条件或排序分页约束。
        sql.append(" ORDER BY v.id LIMIT ?");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add(limit + 1);
        // 计算并保存 versionIds（通过可检索性校验的版本标识集合）：参数化 SQL 查询所得业务记录。
        List<String> versionIds = jdbcTemplate.query(sql.toString(),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段只返回源已启用、版本已生效且索引片段登记完整的版本标识。
                (resultSet, rowNumber) -> Long.toUnsignedString(resultSet.getLong("id")),
                // 使用 SQL 占位符绑定参数 的 toArray 处理当前参数，结果用于本段只返回源已启用、版本已生效且索引片段登记完整的版本标识。
                arguments.toArray());
        // 根据通过可检索性校验的版本标识集合判断是否进入本分支（versionIds.size() > limit)）。
        if (versionIds.size() > limit) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Knowledge retrieval scope exceeds the configured safety limit.");
        }
        // 返回集合的不可变副本。
        return List.copyOf(versionIds);
    }
}
