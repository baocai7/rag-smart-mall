// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeVersionFile：知识版本绑定的私有文件位置、文件大小与内容摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionFile;
// 引入 KnowledgeVersionFileRepository：定义知识版本绑定的私有文件位置、文件大小与内容摘要的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionFileRepository;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 通过参数化 SQL 实现知识版本绑定的私有文件位置、文件大小与内容摘要的持久化访问契约。
public class JdbcKnowledgeVersionFileRepository implements KnowledgeVersionFileRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeVersionFileRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionFileRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取知识版本关联的有效私有文件及校验元数据。
    public Optional<KnowledgeVersionFile> findActiveFile(long versionId) {
        // 从 ai_knowledge_version、ai_knowledge_source、sys_file_object 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        List<KnowledgeVersionFile> rows = jdbcTemplate.query("""
                SELECT v.id, f.bucket, f.object_key, f.original_name, f.size_bytes, f.sha256
                FROM ai_knowledge_version v
                JOIN ai_knowledge_source s ON s.id = v.source_id
                JOIN sys_file_object f ON f.id = v.file_id
                WHERE v.id = ?
                  AND s.deleted_at IS NULL
                  AND f.biz_type = 'KNOWLEDGE'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                  AND v.content_hash = f.sha256
                """, (resultSet, rowNumber) -> new KnowledgeVersionFile(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("bucket"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("object_key"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("original_name"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("size_bytes"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getBytes("sha256")), versionId);
        // 返回rows.stream().findFirst()（知识版本绑定的私有文件位置、文件大小与内容摘要可选查询结果）。
        return rows.stream().findFirst();
    }
}
