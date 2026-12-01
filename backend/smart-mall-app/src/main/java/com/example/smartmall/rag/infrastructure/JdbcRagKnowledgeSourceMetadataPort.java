// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Collection;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.LinkedHashMap;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Map;
// 引入 JDBC 模板，通过参数绑定执行关系数据库读写。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;

/** Loads citation labels from the active MySQL knowledge records in one bounded query. */
// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 批量核实有效知识来源和分块元数据，为引用校验提供 MySQL 中的当前事实。
public class JdbcRagKnowledgeSourceMetadataPort implements RagKnowledgeSourceMetadataPort {

    // JDBC 访问入口；SQL 参数均通过绑定传入。
    private final JdbcTemplate jdbc;

    // 保存注入的 JDBC 访问依赖，供本适配器执行参数化持久化操作。
    public JdbcRagKnowledgeSourceMetadataPort(JdbcTemplate jdbc) {
        // 保存构造参数：JDBC 访问入口；SQL 参数均通过绑定传入。
        this.jdbc = jdbc;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 按去重后的知识版本 ID 一次查询有效来源，并以版本 ID 建立只读映射。
    public Map<String, SourceMetadata> findActiveByVersionIds(Collection<String> versionIds) {
        // 没有版本 ID 时直接返回空映射，不执行无意义的 SQL。
        if (versionIds == null || versionIds.isEmpty()) {
            // 无需来源元数据时返回不可变空映射。
            return Map.of();
        }
        // 先去重再验证为无符号 ID，确保占位符数量与绑定参数一致。
        List<Long> ids = versionIds.stream().distinct().map(this::parseId).toList();
        // 只按 ID 数量生成问号占位符，实际 ID 通过参数绑定传入。
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        // 选择知识版本和来源展示字段，包含可选关联商品。
        String sql = "SELECT v.id AS version_id, v.version_no, s.id AS source_id, s.title, s.product_id "
                // 要求版本与其来源主键关联一致。
                + "FROM ai_knowledge_version v INNER JOIN ai_knowledge_source s ON s.id = v.source_id "
                // 版本必须在绑定的 ID 集合中且仍为 ACTIVE。
                + "WHERE v.id IN (" + placeholders + ") AND v.status = 'ACTIVE' "
                // 来源必须启用且未软删除，避免引用失效知识。
                + "AND s.status = 'ENABLED' AND s.deleted_at IS NULL";
        // 将有效来源行映射为引用展示所需元数据。
        List<SourceMetadata> rows = jdbc.query(sql, (rs, rowNum) -> new SourceMetadata(
                // 来源主键按无符号十进制编码，避免大 ID 变为负文本。
                Long.toUnsignedString(rs.getLong("source_id")),
                // 版本主键同样按无符号十进制返回。
                Long.toUnsignedString(rs.getLong("version_id")),
                // 读取标题、版本号及可选商品 ID，并绑定全部版本主键。
                rs.getString("title"), rs.getInt("version_no"), rs.getObject("product_id")==null?null:rs.getString("product_id")), ids.toArray());
        // 用有序映射按版本 ID 汇集来源元数据。
        Map<String, SourceMetadata> result = new LinkedHashMap<>();
        // 同一版本只保留一份来源信息，便于按检索结果版本查找。
        rows.forEach(row -> result.put(row.versionId(), row));
        // 返回不可修改的索引，避免调用方改变已核验的元数据。
        return Map.copyOf(result);
    }

    // 将外部版本 ID 转换为非零无符号 long，格式或范围错误直接拒绝。
    private long parseId(String value) {
        try {
            // 按无符号十进制解析版本 ID，空值转空串以统一报格式错误。
            long id = Long.parseUnsignedLong(value == null ? "" : value);
            // 业务主键必须非零，拒绝零版本 ID。
            if (id == 0) {
                // 零 ID 不属于合法知识版本主键。
                throw new IllegalArgumentException("Knowledge version ID must be positive.");
            }
            // 返回已验证的数据库版本主键。
            return id;
        // 脚本等待时长不是合法数字时按存储依赖故障处理。
        } catch (NumberFormatException exception) {
            // 非法十进制或超出无符号 long 范围时报告格式错误。
            throw new IllegalArgumentException("Knowledge version ID must be an unsigned decimal ID.", exception);
        }
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 限制文档 ID 数量和长度，只查询已索引且来源及版本仍有效的分块。
    public Map<String, ChunkMetadata> findActiveChunksByDocumentIds(Collection<String> documentIds) {
        // 没有待核验文档时直接返回空映射。
        if (documentIds == null || documentIds.isEmpty()) return Map.of();
        // 最多允许 100 个文档 ID，并继续校验每个 ID 的长度和空值。
        if (documentIds.size() > 100 || documentIds.stream()
                // 空白、空值或超过 128 字符的文档 ID 都超出有界核验约束。
                .anyMatch(id -> id == null || id.isBlank() || id.length() > 128)) {
            // 拒绝过量或不合法文档 ID，限制数据库核验开销。
            throw new IllegalArgumentException("Knowledge document IDs exceed the bounded lookup.");
        }
        // 文档 ID 去重后再构造查询参数，避免重复加载。
        List<String> ids = documentIds.stream().distinct().toList();
        // 只按 ID 数量生成问号占位符，实际 ID 通过参数绑定传入。
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        // 联查分块、有效版本和启用来源，确保 ES 命中对应当前可引用的数据库记录。
        String sql = """
                SELECT c.id, c.es_doc_id, c.source_id, c.knowledge_version_id,
                       LOWER(HEX(c.content_hash)) AS content_hash, c.page_from, c.page_to
                FROM ai_knowledge_chunk c
                JOIN ai_knowledge_version v ON v.id=c.knowledge_version_id AND v.source_id=c.source_id
                JOIN ai_knowledge_source s ON s.id=c.source_id
                WHERE c.status='INDEXED' AND v.status='ACTIVE' AND s.status='ENABLED' AND s.deleted_at IS NULL
                  AND c.es_doc_id IN (
                """ + placeholders + ")";
        // 读取分块内部 ID 并构造分块元数据。
        List<ChunkMetadata> rows = jdbc.query(sql, (rs, row) -> new ChunkMetadata(rs.getLong("id"),
                // 保留 ES 文档 ID，来源主键按无符号十进制输出。
                rs.getString("es_doc_id"), Long.toUnsignedString(rs.getLong("source_id")),
                // 读取知识版本 ID 与十六进制内容摘要。
                Long.toUnsignedString(rs.getLong("knowledge_version_id")), rs.getString("content_hash"),
                // 页码范围允许为空，全部文档 ID 通过绑定传入。
                rs.getObject("page_from", Integer.class), rs.getObject("page_to", Integer.class)), ids.toArray());
        // 按 ES 文档 ID 建立分块元数据索引。
        Map<String, ChunkMetadata> result = new LinkedHashMap<>();
        // 把数据库验证通过的分块登记到对应文档 ID。
        rows.forEach(row -> result.put(row.documentId(), row));
        // 返回不可修改的索引，避免调用方改变已核验的元数据。
        return Map.copyOf(result);
    }
}
