// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeVersionPage：封装KnowledgeVersion查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeVersionPage;
// 引入 KnowledgeVersionQuery：承载KnowledgeVersion经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeVersionQuery;
// 引入 KnowledgeVersionRepository：定义KnowledgeVersion的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionRepository;
// 引入 KnowledgeVersionSummary：内容版本状态、解析分块统计、故障和发布时间。
import com.example.smartmall.knowledge.domain.KnowledgeVersionSummary;
// 引入 Timestamp：Timestamp 提供的类型或方法支持。
import java.sql.Timestamp;
// 引入 ArrayList：集合、可选值及数据校验。
import java.util.ArrayList;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 通过参数化 SQL 实现KnowledgeVersion的持久化访问契约。
public class JdbcKnowledgeVersionRepository implements KnowledgeVersionRepository {

    // 从 ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
    private static final String SOURCE_GUARD = """
            FROM ai_knowledge_version v
            INNER JOIN ai_knowledge_source s ON s.id = v.source_id
            WHERE v.source_id = ? AND s.deleted_at IS NULL
            """;

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeVersionRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 根据业务可见性与可选条件查询总数和一页数据。
    public KnowledgeVersionPage findPage(KnowledgeVersionQuery query) {
        // 建立 filterArguments（SQL 过滤绑定参数）：可变结果列表。
        List<Object> filterArguments = new ArrayList<>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        filterArguments.add(query.sourceId());
        // 计算并保存 statusClause（可选状态过滤子句）：""。
        String statusClause = "";
        // 根据业务状态判断是否进入本分支（query.status() != null)）。
        if (query.status() != null) {
            // 更新 statusClause（可选状态过滤子句）为" AND v.status = ?"。
            statusClause = " AND v.status = ?";
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            filterArguments.add(query.status());
        }
        // 计算并保存 total（总量）：参数化 SQL 查询所得业务记录。
        Long total = jdbcTemplate.queryForObject(
                // 为当前构造或调用提供可选状态过滤子句。
                "SELECT COUNT(*) " + SOURCE_GUARD + statusClause,
                // 将 SQL 标量结果映射为 long 计数或标识，并绑定当前业务样本条件。
                Long.class,
                // 使用 SQL 过滤绑定参数 的 toArray 处理当前参数，结果用于本段根据业务可见性与可选条件查询总数和一页数据。
                filterArguments.toArray());

        // 从 当前业务表 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        String sql = """
                SELECT v.id, v.source_id, v.version_no, v.content_hash, v.status,
                       v.parser_version, v.page_count, v.char_count, v.chunk_count,
                       v.error_code, v.error_message, v.published_at, v.created_at,
                       v.updated_at
                """ + SOURCE_GUARD + statusClause + " " + """
                ORDER BY v.version_no DESC, v.id DESC
                LIMIT ? OFFSET ?
                """;
        // 建立 arguments（SQL 占位符绑定参数）：可变结果列表。
        List<Object> arguments = new ArrayList<>(filterArguments);
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add(query.size());
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        arguments.add((long) (query.page() - 1) * query.size());
        // 计算并保存 items（内容版本状态、解析分块统计、故障和发布时间查询结果集合）：参数化 SQL 查询所得业务记录。
        List<KnowledgeVersionSummary> items = jdbcTemplate.query(
                // 传入或输出参数化 SQL 语句。
                sql,
                // 按查询列构造内容版本状态、解析统计及时间摘要。
                (resultSet, rowNumber) -> new KnowledgeVersionSummary(
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getLong("id"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getLong("source_id"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getInt("version_no"),
                        // 使用 HexFormat 的 of 处理当前参数，结果用于本段根据业务可见性与可选条件查询总数和一页数据。
                        HexFormat.of().formatHex(resultSet.getBytes("content_hash")),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getString("status"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getString("parser_version"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getInt("page_count"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getInt("char_count"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getInt("chunk_count"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getString("error_code"),
                        // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                        resultSet.getString("error_message"),
                        // 把可空 SQL 时间戳转换为本地日期时间表示。
                        toLocalDateTime(resultSet.getTimestamp("published_at")),
                        // 把可空 SQL 时间戳转换为本地日期时间表示。
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        // 把可空 SQL 时间戳转换为本地日期时间表示。
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))),
                // 使用 SQL 占位符绑定参数 的 toArray 处理当前参数，结果用于本段根据业务可见性与可选条件查询总数和一页数据。
                arguments.toArray());
        // 返回KnowledgeVersionPage 数据。
        return new KnowledgeVersionPage(items, total == null ? 0 : total, query.page(), query.size());
    }

    // 把可空 SQL 时间戳转换为本地日期时间表示。
    private static java.time.LocalDateTime toLocalDateTime(Timestamp value) {
        // 返回把可空 SQL 时间戳转换为本地日期时间表示。
        return value == null ? null : value.toLocalDateTime();
    }
}
