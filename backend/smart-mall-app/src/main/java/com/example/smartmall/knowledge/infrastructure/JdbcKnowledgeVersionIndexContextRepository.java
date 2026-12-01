// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeVersionIndexContext：构建一个知识版本 ES 文档所需的版本、源和可选商品标识。
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
// 引入 KnowledgeVersionIndexContextRepository：定义构建一个知识版本 ES 文档所需的版本、源和可选商品标识的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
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
// 通过参数化 SQL 实现构建一个知识版本 ES 文档所需的版本、源和可选商品标识的持久化访问契约。
public class JdbcKnowledgeVersionIndexContextRepository
        // 实现该模块定义的持久化端口，隔离调用方与 JDBC 细节。
        implements KnowledgeVersionIndexContextRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcKnowledgeVersionIndexContextRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeVersionIndexContextRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 查询构建索引所需的版本、源和可选商品标识。
    public Optional<KnowledgeVersionIndexContext> findByVersionId(long versionId) {
        // 从 ai_knowledge_version、ai_knowledge_source 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        List<KnowledgeVersionIndexContext> result = jdbcTemplate.query("""
                SELECT v.id, v.source_id, s.product_id
                  FROM ai_knowledge_version v
                  INNER JOIN ai_knowledge_source s ON s.id = v.source_id
                 WHERE v.id = ? AND s.deleted_at IS NULL
        """, (rs, rowNum) -> {
            // 读取数据库 product_id 列（关联商品标识），保存为 productId 供后续校验或映射。
            long productId = rs.getLong("product_id");
            // 计算并保存 productIdWasNull（关联商品标识是否为 SQL NULL）：rs.wasNull()（数据库结果集）。
            boolean productIdWasNull = rs.wasNull();
            // 返回构建一个知识版本 ES 文档所需的版本、源和可选商品标识。
            return new KnowledgeVersionIndexContext(rs.getLong("id"), rs.getLong("source_id"),
                    // JDBC 商品列为 SQL NULL 时保留空值，不把全局知识源误映射为商品零号。
                    productIdWasNull ? null : productId);
        }
        // 声明或接收 versionId：知识版本标识。
        , versionId);
        // 返回result.stream().findFirst()（构建一个知识版本 ES 文档所需的版本、源和可选商品标识可选查询结果）。
        return result.stream().findFirst();
    }
}
