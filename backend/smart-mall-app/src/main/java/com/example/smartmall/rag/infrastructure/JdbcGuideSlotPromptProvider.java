// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入 RAG 应用层端口或配置，基础设施据此实现持久化及外部调用。
import com.example.smartmall.rag.application.GuideSlotPromptProvider;
// 引入明确的字符/字节编码工具，稳定生成摘要或解码响应。
import java.nio.charset.StandardCharsets;
// 引入摘要能力，校验提示词完整性或生成隔离的归属指纹。
import java.security.MessageDigest;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Optional;
// 引入 JDBC 模板，通过参数绑定执行关系数据库读写。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;
// 引入事务边界，保证关联数据库操作在同一事务内完成。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 从数据库读取槽位抽取提示词，校验摘要与激活版本唯一性后交给导购抽取流程。
public class JdbcGuideSlotPromptProvider implements GuideSlotPromptProvider {
    // JDBC 访问入口；SQL 参数均通过绑定传入。
    private final JdbcTemplate jdbc;
    // 保存注入的 JDBC 访问依赖，供本适配器执行参数化持久化操作。
    public JdbcGuideSlotPromptProvider(JdbcTemplate jdbc){this.jdbc=jdbc;}
    // 在 Spring 事务中执行；readOnly 为只读提示，写操作由事务保持一致。
    @Override @Transactional(readOnly=true)
    // 查询本提供器对应模板的激活提示词，核验完整性并返回可选结果。
    public Optional<Prompt> active(){
        // 按槽位抽取模板编码读取启用模板的激活版本。
        var found=jdbc.query("""
                SELECT v.id,v.version_no,v.content,v.content_hash
                FROM ai_prompt_template t JOIN ai_prompt_version v ON v.template_id=t.id
                WHERE t.template_code=? AND t.status='ENABLED' AND v.status='ACTIVE'
                """,(rs,row)->{
                    // 读取数据库中的提示词正文，用实际正文重新计算摘要。
                    String content=rs.getString("content");
                    try {
                        // 正文缺失或内容摘要不匹配时拒绝加载槽位抽取模板。
                        if (content==null || !MessageDigest.isEqual(rs.getBytes("content_hash"),
                                // 按 UTF-8 计算正文摘要，与 content_hash 做恒定时间比较。
                                MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)))) {
                            // 正文摘要不匹配时立即报错，避免使用被改动的抽取模板。
                            throw new IllegalStateException("Guide extraction prompt hash is invalid.");
                        }
                    // SHA-256 是必需校验能力，环境缺失时拒绝加载。
                    }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 is required.");}
                    // 把已核验提示词 ID、版本号和正文封装为应用层对象。
                    return new Prompt(rs.getLong("id"),rs.getInt("version_no"),content);
                // 以槽位抽取模板编码绑定查询参数。
                },TEMPLATE_CODE);
        // 拒绝同一模板多个激活版本，避免提取行为不确定。
        if (found.size()>1) throw new IllegalStateException("Guide extraction prompt is ambiguous.");
        // 无激活版本返回 Optional.empty，有一条则返回该版本。
        return found.stream().findFirst();
    }
}
