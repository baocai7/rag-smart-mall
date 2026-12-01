// 声明 com.example.smartmall.mcp.infrastructure 包，归属基础设施层，实现数据库等外部适配。
package com.example.smartmall.mcp.infrastructure;

// 引入 McpToolRegistryEntry，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
// 引入 McpToolRegistryRepository，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryRepository;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Repository;

// 将当前数据访问适配器注册为 Spring 组件。
@Repository
// 从数据库检查平台配置管理权限，并查询启用工具的有效版本及关联角色。
public class JdbcMcpToolRegistryRepository implements McpToolRegistryRepository {
    // 保存数据库查询模板（JdbcTemplate）；由构造器或依赖注入提供。
    private final JdbcTemplate jdbc;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public JdbcMcpToolRegistryRepository(JdbcTemplate jdbc) {
        // 保存数据库查询模板，供当前对象后续方法使用。
        this.jdbc = jdbc;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 从当前数据库检查用户是否有效，且拥有有效平台管理员角色和 config:manage 权限。
    public boolean mayManage(long actorId) {
        // 返回 `Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM sys_user u\n JOIN sys_user_role ur ON ur…`，作为当前方法的处理结果。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：sys_user、sys_user_role、sys_role、sys_role_permission、sys_permission。
        // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
        // JOIN：关联相应业务表或最新记录，详细表达式见字符串。
        // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='PLATFORM_ADMIN'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='config:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 读取已启用工具的 ACTIVE 版本，并按可选角色编码筛选关联行。
    public List<McpToolRegistryEntry> findActive(String roleCode) {
        // 返回 `jdbc.query("SELECT t.id, t.tool_code, t.name, t.description, t.readonly_flag, t.status,\n v.version_no, v.inp…`，作为当前方法的处理结果。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：ai_mcp_tool、ai_mcp_tool_version、ai_mcp_tool_role、sys_role。
        // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
        // JOIN：关联相应业务表或最新记录，详细表达式见字符串。
        // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
        // ORDER BY：指定结果顺序，详细表达式见字符串。
        return jdbc.query("""
                SELECT t.id, t.tool_code, t.name, t.description, t.readonly_flag, t.status,
                       v.version_no, v.input_schema, v.output_schema, v.endpoint_code,
                       v.timeout_ms, v.retry_limit, v.concurrency_limit, v.cache_ttl_seconds,
                       v.redaction_rules_json, r.role_code
                FROM ai_mcp_tool t
                JOIN ai_mcp_tool_version v ON v.tool_id = t.id AND v.status = 'ACTIVE'
                LEFT JOIN ai_mcp_tool_role tr ON tr.tool_id = t.id
                LEFT JOIN sys_role r ON r.id = tr.role_id
                WHERE t.status = 'ENABLED'
                  AND (? IS NULL OR r.role_code = ?)
                ORDER BY t.tool_code, v.version_no DESC, r.role_code
                """, (rs, row) -> new McpToolRegistryEntry(
                // 通过 `rs.getLong("id"), rs.getString("tool_code"), rs.getString("name"),` 完成当前依赖调用或数据转换。
                rs.getLong("id"), rs.getString("tool_code"), rs.getString("name"),
                // 通过 `rs.getString("description"), rs.getBoolean("readonly_flag"), rs.getString("status"),` 完成当前依赖调用或数据转换。
                rs.getString("description"), rs.getBoolean("readonly_flag"), rs.getString("status"),
                // 通过 `rs.getInt("version_no"), rs.getString("input_schema"), rs.getString("output_schema"),` 完成当前依赖调用或数据转换。
                rs.getInt("version_no"), rs.getString("input_schema"), rs.getString("output_schema"),
                // 通过 `rs.getString("endpoint_code"), rs.getInt("timeout_ms"), rs.getInt("retry_limit"),` 完成当前依赖调用或数据转换。
                rs.getString("endpoint_code"), rs.getInt("timeout_ms"), rs.getInt("retry_limit"),
                // 通过 `rs.getInt("concurrency_limit"), rs.getInt("cache_ttl_seconds"),` 完成当前依赖调用或数据转换。
                rs.getInt("concurrency_limit"), rs.getInt("cache_ttl_seconds"),
                // 通过 `rs.getString("redaction_rules_json"), rs.getString("role_code")),` 完成当前依赖调用或数据转换。
                rs.getString("redaction_rules_json"), rs.getString("role_code")),
                // 将 `roleCode, roleCode)` 作为当前调用的后续参数传入。
                roleCode, roleCode);
    }
}
