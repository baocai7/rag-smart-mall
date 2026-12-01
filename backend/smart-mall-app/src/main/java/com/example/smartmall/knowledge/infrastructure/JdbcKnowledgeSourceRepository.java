// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeSourcePage：封装KnowledgeSource查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
// 引入 KnowledgeSourceQuery：承载KnowledgeSource经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
// 引入 KnowledgeSourceRepository：定义KnowledgeSource的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
// 引入 KnowledgeSourceSummary：知识源基础信息、乐观锁版本和内容版本统计。
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
// 引入 KnowledgeSourceWriteRepository：定义KnowledgeSource的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
// 引入 Timestamp：Timestamp 提供的类型或方法支持。
import java.sql.Timestamp;
// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 Arrays：集合、可选值及数据校验。
import java.util.Arrays;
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
// 读取知识源及版本摘要，使用乐观锁更新源数据，并把业务变更前后值写入审计。
public class JdbcKnowledgeSourceRepository implements KnowledgeSourceRepository, KnowledgeSourceWriteRepository {

    // 从 当前业务表 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
    private static final String SELECT = """
            SELECT s.id, s.source_code, s.product_id, s.source_type, s.title,
                   s.description, s.status, s.version,
                   COUNT(v.id) AS version_count,
                   MAX(CASE WHEN v.status = 'ACTIVE' THEN v.version_no END) AS active_version_no,
                   s.updated_at
            """;
    // 从 ai_knowledge_source、ai_knowledge_version 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
    private static final String FROM = """
            FROM ai_knowledge_source s
            LEFT JOIN ai_knowledge_version v ON v.source_id = s.id
            WHERE s.deleted_at IS NULL
            """;

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeSourceRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeSourceRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 把知识源变更前后的完整业务快照与实际操作身份写审计。
    public void auditSource(long actorId,String actorRole,String traceId,String action,
            // 声明或接收 before：操作前快照；after：操作后快照。
            KnowledgeSourceSummary before,KnowledgeSourceSummary after) {
        // 建立 args（SQL 占位符绑定参数）：可变结果列表。
        List<Object> args=new ArrayList<>(List.of(IdWorker.getId(),traceId,actorId,actorRole,action,Long.toString(after.id())));
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        args.add(before==null ? null : before.id());
        // 按既定顺序合并业务快照或 SQL 绑定参数。
        args.addAll(auditSnapshot(before));
        // 按既定顺序合并业务快照或 SQL 绑定参数。
        args.addAll(auditSnapshot(after));
        // 按身份和预期状态条件更新 sys_audit_log，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,
                    result_code,before_json,after_json)
                VALUES (?,?,?,?,?,'AI_KNOWLEDGE_SOURCE',?,'SUCCESS',
                  CASE WHEN ? IS NULL THEN NULL ELSE JSON_OBJECT('sourceId',?,'sourceCode',?,'productId',?,
                    'sourceType',?,'status',?,'version',?,'titleSha256',SHA2(?,256),'descriptionSha256',SHA2(?,256)) END,
                  JSON_OBJECT('sourceId',?,'sourceCode',?,'productId',?,'sourceType',?,'status',?,'version',?,
                    'titleSha256',SHA2(?,256),'descriptionSha256',SHA2(?,256)))
                """,args.toArray());
    }

    // 按审计 SQL 固定字段顺序生成知识源快照参数。
    private List<Object> auditSnapshot(KnowledgeSourceSummary source) {
        // 根据来源数据判断是否进入本分支（source==null)return Arrays.asList(null,null,null,null,null,null,null,null);）；满足时返回Arrays.asList(null,null,null,null,null,null,null,null)。
        if(source==null)return Arrays.asList(null,null,null,null,null,null,null,null);
        // 返回将标识转换为十进制文本。
        return Arrays.asList(Long.toString(source.id()),source.sourceCode(),
                // 传入来源数据的关联商品标识，供当前对象映射或边界校验使用。
                source.productId()==null ? null : Long.toString(source.productId()),source.sourceType(),
                // 传入来源数据的业务状态，供当前对象映射或边界校验使用。
                source.status(),source.version(),source.title(),source.description());
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 根据业务可见性与可选条件查询总数和一页数据。
    public KnowledgeSourcePage findPage(KnowledgeSourceQuery query) {
        // 计算并保存 filter（数据库查询过滤器）：filter(query)（数据库查询过滤器、查询条件）。
        Filter filter = filter(query);
        // 计算并保存 total（总量）：参数化 SQL 查询所得业务记录。
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_source s WHERE s.deleted_at IS NULL"
                        // 传入数据库查询过滤器的SQL 查询约束，供当前对象映射或边界校验使用。
                        + filter.where(),
                // 将 SQL 标量结果映射为 long 计数或标识，并绑定当前业务样本条件。
                Long.class,
                // 传入数据库查询过滤器的SQL 占位符绑定参数，供当前对象映射或边界校验使用。
                filter.arguments().toArray());

        // 从 当前业务表 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        String sql = SELECT + FROM + filter.where() + " " + """
                GROUP BY s.id, s.source_code, s.product_id, s.source_type, s.title,
                         s.description, s.status, s.version, s.updated_at
                ORDER BY s.updated_at DESC, s.id DESC
                LIMIT ? OFFSET ?
                """;
        // 建立 arguments（SQL 占位符绑定参数）：可变结果列表。
        List<Object> arguments = new ArrayList<>(filter.arguments());
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add(query.size());
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add((long) (query.page() - 1) * query.size());
        // 计算并保存 items（知识源基础信息、乐观锁版本和内容版本统计查询结果集合）：参数化 SQL 查询所得业务记录。
        List<KnowledgeSourceSummary> items = jdbcTemplate.query(
                // 传入或输出参数化 SQL 语句。
                sql,
                // 将每一行知识源及内容版本统计映射为 KnowledgeSourceSummary。
                (resultSet, rowNumber) -> mapSource(resultSet),
                // 使用 SQL 占位符绑定参数 的 toArray 处理当前参数，结果用于本段根据业务可见性与可选条件查询总数和一页数据。
                arguments.toArray());
        // 返回KnowledgeSourcePage 数据。
        return new KnowledgeSourcePage(items, total == null ? 0 : total, query.page(), query.size());
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取未删除知识源及历史版本数量和生效版本摘要。
    public KnowledgeSourceSummary findById(long id) {
        // 计算并保存 results（知识源基础信息、乐观锁版本和内容版本统计查询结果集合）：参数化 SQL 查询所得业务记录。
        List<KnowledgeSourceSummary> results = jdbcTemplate.query(
                // 复用知识源列和关联查询，按源标识过滤并分组统计版本。
                SELECT + FROM + " AND s.id = ? GROUP BY s.id",
                // 将每一行知识源及内容版本统计映射为 KnowledgeSourceSummary。
                (resultSet, rowNumber) -> mapSource(resultSet), id);
        // 返回空内容检查（results.isEmpty() ? null : results.getFirst()）。
        return results.isEmpty() ? null : results.getFirst();
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 检查商品存在且未被逻辑删除。
    public boolean productAvailable(long productId) {
        // 返回参数化 SQL 查询所得业务记录。
        return !jdbcTemplate.query(
                "SELECT id FROM mall_product WHERE id = ? AND deleted_at IS NULL FOR SHARE",
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                (resultSet, rowNumber) -> resultSet.getLong("id"), productId).isEmpty();
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 把本次分配的标识及业务字段写入对应持久化记录。
    public void insert(long id, String sourceCode, Long productId, String sourceType,
            // 声明或接收 title：知识标题；description：知识源说明；createdBy：创建用户标识。
            String title, String description, long createdBy) {
        // 按身份和预期状态条件更新 ai_knowledge_source，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source
                    (id, source_code, product_id, source_type, title, description, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, sourceCode, productId, sourceType, title, description, createdBy);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
    public boolean updateProduct(long id, Long productId, int expectedVersion) {
        // 按身份和预期状态条件更新 ai_knowledge_source、ai_knowledge_version，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_source
                SET product_id = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                  AND NOT EXISTS (
                    SELECT 1 FROM ai_knowledge_version WHERE source_id = ?)
                """, productId, id, expectedVersion, id) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 判断知识源是否已接收任何内容版本，已接收后禁止改绑基础信息。
    public boolean hasVersion(long id) {
        // 计算并保存 count（匹配记录数）：参数化 SQL 查询所得业务记录。
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = ?",
                // 声明或接收 id：记录标识。
                Integer.class, id);
        // 返回count != null && count > 0（匹配记录数）。
        return count != null && count > 0;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
    public boolean updateMetadata(long id, String sourceType, String title, String description,
            // 声明或接收 expectedVersion：请求携带的预期乐观锁版本。
            int expectedVersion) {
        // 按身份和预期状态条件更新 ai_knowledge_source、ai_knowledge_version，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_source
                SET source_type = ?, title = ?, description = ?, version = version + 1
                WHERE id = ? AND deleted_at IS NULL AND version = ?
                  AND NOT EXISTS (
                    SELECT 1 FROM ai_knowledge_version WHERE source_id = ?)
                """, sourceType, title, description, id, expectedVersion, id) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
    public boolean updateStatus(long id, String status, int expectedVersion) {
        // 按身份和预期状态条件更新 ai_knowledge_source，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE ai_knowledge_source
                   SET status = ?, version = version + 1
                 WHERE id = ? AND deleted_at IS NULL AND version = ?
                """, status, id, expectedVersion) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 停用源时同步终结未完成索引任务并清除租约。
    public void failUnfinishedIndexJobs(long sourceId, java.time.LocalDateTime now) {
        // 按身份和预期状态条件更新 ops_index_job、ai_knowledge_version，使用影响行数判断并发是否命中；租约时限隔离迟到 worker。SQL 文本块保持原样。
        jdbcTemplate.update("""
                UPDATE ops_index_job j JOIN ai_knowledge_version v ON v.id = j.knowledge_version_id
                SET j.status = 'FAILED', j.error_code = 'KNOWLEDGE_SOURCE_DISABLED',
                    j.error_message = 'Knowledge source is disabled.', j.finished_at = ?, j.updated_at = ?,
                    j.lease_owner = NULL, j.lease_until = NULL, j.heartbeat_at = NULL, j.next_retry_at = NULL,
                    v.status = 'FAILED', v.error_code = 'KNOWLEDGE_SOURCE_DISABLED',
                    v.error_message = 'Knowledge source is disabled.', v.updated_at = ?
                WHERE v.source_id = ? AND j.job_type = 'KNOWLEDGE_INDEX'
                  AND j.status IN ('PENDING', 'RUNNING', 'RETRY_WAIT')
                  AND v.status IN ('UPLOADED', 'PARSING', 'INDEXING', 'FAILED')
                """, now, now, now, sourceId);
    }

    // 把知识源及版本统计查询结果映射为领域摘要。
    private KnowledgeSourceSummary mapSource(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        // 读取数据库 product_id 列（关联商品标识），保存为 productId 供后续校验或映射。
        long productId = resultSet.getLong("product_id");
        // 计算并保存 productIdWasNull（关联商品标识是否为 SQL NULL）：resultSet.wasNull()（数据库结果集）。
        boolean productIdWasNull = resultSet.wasNull();
        // 计算并保存 updatedAt（最近更新时间）：数据库 updated_at 列（最近更新时间）。
        Timestamp updatedAt = resultSet.getTimestamp("updated_at");
        // 计算并保存 activeVersionValue（activeVersion原始请求值）：数据库 active_version_no 列（当前生效内容版本号）。
        Number activeVersionValue = (Number) resultSet.getObject("active_version_no");
        // 返回知识源基础信息、乐观锁版本和内容版本统计。
        return new KnowledgeSourceSummary(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"), resultSet.getString("source_code"),
                // JDBC 商品列为 SQL NULL 时保留空值，不把全局知识源误映射为商品零号。
                productIdWasNull ? null : productId, resultSet.getString("source_type"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("title"), resultSet.getString("description"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("status"), resultSet.getInt("version"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("version_count"),
                // 使用 activeVersion原始请求值 的 intValue 处理当前参数，结果用于本段把知识源及版本统计查询结果映射为领域摘要。
                activeVersionValue == null ? null : activeVersionValue.intValue(),
                // 把可空 SQL 时间戳转换为本地日期时间表示。
                updatedAt == null ? null : updatedAt.toLocalDateTime());
    }

    // 拼装参数化筛选条件并保存按占位符顺序的绑定参数。
    private Filter filter(KnowledgeSourceQuery query) {
        // 建立 where（SQL 查询约束）：参数化查询构造器。
        StringBuilder where = new StringBuilder();
        // 建立 arguments（SQL 占位符绑定参数）：可变结果列表。
        List<Object> arguments = new ArrayList<>();
        // 根据关联商品标识判断是否进入本分支（query.productId() != null)）。
        if (query.productId() != null) {
            // 追加参数化 SQL 条件或排序分页约束。
            where.append(" AND s.product_id = ?");
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            arguments.add(query.productId());
        }
        // 根据业务状态判断是否进入本分支（query.status() != null)）。
        if (query.status() != null) {
            // 追加参数化 SQL 条件或排序分页约束。
            where.append(" AND s.status = ?");
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            arguments.add(query.status());
        }
        // 返回Filter 数据。
        return new Filter(where.toString(), arguments);
    }

    // 参数化 SQL 条件和按顺序绑定的参数。
    private record Filter(String where, List<Object> arguments) {
    }
}
