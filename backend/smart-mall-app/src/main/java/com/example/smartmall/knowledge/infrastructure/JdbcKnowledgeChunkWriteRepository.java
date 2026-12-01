// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeChunkWriteRepository：定义含原始页码、正文和摘要的分块结果的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
// 引入 KnowledgeIndexedChunk：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
// 引入 Timestamp：Timestamp 提供的类型或方法支持。
import java.sql.Timestamp;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 HashMap：集合、可选值及数据校验。
import java.util.HashMap;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Map：集合、可选值及数据校验。
import java.util.Map;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 Collectors：集合、可选值及数据校验。
import java.util.stream.Collectors;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 RowCallbackHandler：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.RowCallbackHandler;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** Idempotent provenance registration after the ES read-back gate. */
// 注册数据库适配器并应用持久化异常转换。
@Repository
// 在 ES 回读通过后幂等登记 MySQL 片段来源；已有记录必须和已验证内容完全一致。
public class JdbcKnowledgeChunkWriteRepository implements KnowledgeChunkWriteRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeChunkWriteRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeChunkWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 使用事务。
    @Transactional
    // 幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
    public void registerIndexed(long sourceId, long versionId, List<KnowledgeIndexedChunk> chunks,
            // 声明或接收 indexedAt：索引登记时间。
            LocalDateTime indexedAt) {
        // 根据知识版本标识判断是否进入本分支（sourceId <= 0 || versionId <= 0 || chunks == null || chunks.isEmpty()）。
        if (sourceId <= 0 || versionId <= 0 || chunks == null || chunks.isEmpty()
                // 根据索引登记时间判断是否进入本分支（indexedAt == null)）；此项与上方条件共同决定是否允许继续。
                || indexedAt == null) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Verified chunk registration input is invalid.");
        }
        // 计算并保存 chunkNumbers（全部片段序号集合）：chunks.stream().map(KnowledgeIndexedChunk::chunkNo)（知识片段集合、从 1 起的片段序号）。
        Set<Integer> chunkNumbers = chunks.stream().map(KnowledgeIndexedChunk::chunkNo)
                // 按当前映射规则建立索引集合，供后续唯一性与完整性检查。
                .collect(Collectors.toSet());
        // 根据全部片段序号集合判断是否进入本分支（chunkNumbers.size() != chunks.size()）。
        if (chunkNumbers.size() != chunks.size()
                // 根据全部片段序号集合判断是否进入本分支（chunkNumbers.stream().anyMatch(number -> number < 1 || number > chunks.size()))）；此项与上方条件共同决定是否允许继续。
                || chunkNumbers.stream().anyMatch(number -> number < 1 || number > chunks.size())) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Verified chunks must be unique and contiguous.");
        }
        // 建立片段序号到已有 MySQL 来源快照的映射，验证重复登记的一致性。
        Map<Integer, ExistingChunk> existing = new HashMap<>();
        // 从 ai_knowledge_chunk 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        jdbcTemplate.query("""
                SELECT source_id, chunk_no, page_from, page_to, token_count, content_hash, es_doc_id
                  FROM ai_knowledge_chunk
                 WHERE knowledge_version_id = ?
                """, (RowCallbackHandler) rs -> existing.put(rs.getInt("chunk_no"), new ExistingChunk(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                rs.getLong("source_id"), rs.getInt("chunk_no"), nullableInt(rs.getObject("page_from")),
                // 保留 SQL NULL 语义，将非空数字转换为整数。
                nullableInt(rs.getObject("page_to")), rs.getInt("token_count"),
                // 使用 HexFormat 的 of 处理当前参数，结果用于本段幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
                HexFormat.of().formatHex(rs.getBytes("content_hash")), rs.getString("es_doc_id"))),
                // 传入或输出知识版本标识。
                versionId);
        // 根据已登记的片段来源数据判断是否进入本分支（existing.size() > chunks.size())）。
        if (existing.size() > chunks.size()) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Existing chunk rows exceed the verified ES snapshot.");
        }
        // 逐项处理知识片段集合，当前项为 chunk（当前知识片段）。
        for (KnowledgeIndexedChunk chunk : chunks) {
            // 计算并保存 row（数据库行）：打开私有对象输入流，调用者负责关闭。
            ExistingChunk row = existing.get(chunk.chunkNo());
            // 根据知识源标识判断是否进入本分支（row != null && !row.matches(sourceId, chunk))）。
            if (row != null && !row.matches(sourceId, chunk)) {
                // 中止无法保证状态一致的处理。
                throw new IllegalStateException("Existing chunk provenance does not match verified ES data.");
            }
        }
        // 逐项处理知识片段集合，当前项为 chunk（当前知识片段）。
        for (KnowledgeIndexedChunk chunk : chunks) {
            // 片段序号必须连续且和全量向量结果匹配。
            if (existing.containsKey(chunk.chunkNo())) {
                // 跳过当前不需要处理的条目，继续检查后续候选。
                continue;
            }
            // 按身份和预期状态条件更新 ai_knowledge_chunk，使用影响行数判断并发是否命中。SQL 文本块保持原样。
            jdbcTemplate.update("""
                    INSERT INTO ai_knowledge_chunk
                        (id, source_id, knowledge_version_id, chunk_no, es_doc_id,
                         page_from, page_to, token_count, content_hash, status, indexed_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'INDEXED', ?)
                    """, IdWorker.getId(), sourceId, versionId, chunk.chunkNo(), chunk.esDocumentId(),
                    // 传入当前知识片段的片段起始页码，供当前对象映射或边界校验使用。
                    chunk.pageFrom(), chunk.pageTo(), chunk.tokenCount(),
                    // 使用 HexFormat 的 of 处理当前参数，结果用于本段幂等登记已回读验证的 ES 片段来源，拒绝与旧数据不一致的重放。
                    HexFormat.of().parseHex(chunk.contentHash()), Timestamp.valueOf(indexedAt));
        }
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        if (jdbcTemplate.update("""
                UPDATE ai_knowledge_version
                   SET chunk_count = ?, updated_at = ?
                 WHERE id = ? AND source_id = ?
                """, chunks.size(), Timestamp.valueOf(indexedAt), versionId, sourceId) != 1) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Knowledge version disappeared during chunk registration.");
        }
    }

    // 保留 SQL NULL 语义，将非空数字转换为整数。
    private static Integer nullableInt(Object value) {
        // 返回value == null ? null : ((Number) value).intValue()（待校验值）。
        return value == null ? null : ((Number) value).intValue();
    }

    // 已持久登记的片段来源快照，用于幂等一致性比较。
    private record ExistingChunk(long sourceId, int chunkNo, Integer pageFrom, Integer pageTo, int tokenCount,
            // 声明或接收 contentHash：内容摘要；esDocumentId：esDocumentId。
            String contentHash, String esDocumentId) {
        // 逐项比较文件或片段身份及内容元数据，防止不一致的重放。
        boolean matches(long expectedSourceId, KnowledgeIndexedChunk expected) {
            // 返回预期校验值中的从 1 起的片段序号。
            return sourceId == expectedSourceId && chunkNo == expected.chunkNo()
                    // 根据片段起始页码判断是否进入本分支（java.util.Objects.equals(pageFrom, expected.pageFrom())）；此项与上方条件共同决定是否允许继续。
                    && java.util.Objects.equals(pageFrom, expected.pageFrom())
                    // 根据预期校验值判断是否进入本分支（java.util.Objects.equals(pageTo, expected.pageTo())）；此项与上方条件共同决定是否允许继续。
                    && java.util.Objects.equals(pageTo, expected.pageTo())
                    // 根据内容摘要判断是否进入本分支（tokenCount == expected.tokenCount() && contentHash.equalsIgnoreCase(expected.contentHash())）；此项与上方条件共同决定是否允许继续。
                    && tokenCount == expected.tokenCount() && contentHash.equalsIgnoreCase(expected.contentHash())
                    // 根据预期校验值判断是否进入本分支（esDocumentId.equals(expected.esDocumentId());）；此项与上方条件共同决定是否允许继续。
                    && esDocumentId.equals(expected.esDocumentId());
        }
    }
}
