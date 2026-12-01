// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeVersionInlineDocument：数据库内联保存的版本原文、标题及内容摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionInlineDocument;
// 引入 KnowledgeVersionInlineDocumentRepository：定义数据库内联保存的版本原文、标题及内容摘要的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionInlineDocumentRepository;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 通过参数化 SQL 实现数据库内联保存的版本原文、标题及内容摘要的持久化访问契约。
public class JdbcKnowledgeVersionInlineDocumentRepository
        // 实现该模块定义的持久化端口，隔离调用方与 JDBC 细节。
        implements KnowledgeVersionInlineDocumentRepository {

    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;

    // 构造JdbcKnowledgeVersionInlineDocumentRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionInlineDocumentRepository(JdbcTemplate jdbc) {
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc = jdbc;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取指定版本内联原文及其摘要，用于免对象存储解析。
    public Optional<KnowledgeVersionInlineDocument> findInlineDocument(long versionId) {
        // 从 ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.query("""
                SELECT v.id, s.title, v.inline_content, v.content_hash
                FROM ai_knowledge_version v
                JOIN ai_knowledge_source s ON s.id = v.source_id
                WHERE v.id = ? AND v.file_id IS NULL AND v.inline_content IS NOT NULL
                  AND s.deleted_at IS NULL
                """, (rs, row) -> new KnowledgeVersionInlineDocument(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                rs.getLong("id"), rs.getString("title"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                rs.getString("inline_content"), rs.getBytes("content_hash")), versionId)
                // 将当前转换后的条目收集为业务结果列表。
                .stream().findFirst();
    }
}
