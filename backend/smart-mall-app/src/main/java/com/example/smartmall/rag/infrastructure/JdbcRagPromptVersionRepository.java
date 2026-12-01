// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagPromptVersionRepository;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Optional;
// 引入 JDBC 模板，通过参数绑定执行关系数据库读写。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;

// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 按模板编码加载启用模板的激活版本，为问答提示词组装提供正文。
public class JdbcRagPromptVersionRepository implements RagPromptVersionRepository {

    // 执行数据库参数化查询并映射结果。
    private final JdbcTemplate jdbcTemplate;

    // 保存注入的 JDBC 访问依赖，供本适配器执行参数化持久化操作。
    public JdbcRagPromptVersionRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造参数：执行数据库参数化查询并映射结果。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 以 templateCode 为查询参数，只读取已启用模板及 ACTIVE 版本。
    public Optional<RagPromptVersion> findActiveByTemplateCode(String templateCode) {
        // 联查模板与版本，仅选择给定编码且模板启用、版本激活的记录。
        List<RagPromptVersion> versions = jdbcTemplate.query("""
                SELECT v.id, t.template_code, v.version_no, v.content
                  FROM ai_prompt_template t
                  INNER JOIN ai_prompt_version v ON v.template_id = t.id
                 WHERE t.template_code = ?
                   AND t.status = 'ENABLED'
                   AND v.status = 'ACTIVE'
                """, (resultSet, rowNumber) -> new RagPromptVersion(
                // 映射提示词版本 ID 与模板编码。
                resultSet.getLong("id"), resultSet.getString("template_code"),
                // 读取版本号和正文，templateCode 通过问号绑定。
                resultSet.getInt("version_no"), resultSet.getString("content")), templateCode);
        // 返回查询到的首个激活版本，未找到时返回空 Optional。
        return versions.stream().findFirst();
    }
}
